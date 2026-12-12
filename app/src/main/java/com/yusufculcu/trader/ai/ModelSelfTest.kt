package com.yusufculcu.trader.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.yusufculcu.trader.agent.AgentActionParser
import com.yusufculcu.trader.agent.AgentToolCatalogue

/**
 * On-device self test. Measures this phone, this model, this runtime.
 * Checks: structured JSON action validity, tool choice, extraction, TR/PL/EN handling.
 * Results are stored by TraderModelStore and used for badges and routing advice.
 */
object ModelSelfTest {
    const val RUNTIME_VERSION = "LiteRT-LM 0.18.0 (litertlm-android)"

    suspend fun run(context: Context, store: TraderModelStore, spec: TraderModelSpec): ModelBenchmark {
        val started = System.currentTimeMillis()
        val ramBefore = availableRam(context)
        var firstMs = 0L
        var jsonValid = false
        var toolValid = false
        var extractionValid = false
        var tr = false
        var pl = false
        var en = false
        var failure = ""
        try {
            val file = store.installedFile(spec) ?: throw IllegalStateException("Model is not installed and verified.")
            val inference = TraderLocalInference()
            val allowed = AgentToolCatalogue.allowedFor(
                com.yusufculcu.trader.agent.AgentSurface.NONE, readOnly = true,
            )
            val actionPrompt = """
                Reply with one JSON object only, no other text.
                Schema: {"tool":"web.search","args":{"query":"..."}}
                Task: search the web for plastic granulate buyers in Poland.
            """.trimIndent()
            val actionStart = System.currentTimeMillis()
            val actionReply = inference.generate(spec, file, "You output only JSON.", actionPrompt, 160)
            firstMs = System.currentTimeMillis() - actionStart
            val parsed = AgentActionParser.parse(actionReply, allowed)
            jsonValid = parsed is AgentActionParser.Result.Valid
            toolValid = (parsed as? AgentActionParser.Result.Valid)?.action?.toolId == "web.search"

            val extractionReply = inference.generate(
                spec, file, "You extract fields exactly.",
                "From this text extract company and city as JSON {\"company\":\"...\",\"city\":\"...\"} only: " +
                    "Merhaba, biz Anadolu Plastik olarak Gaziantep'te üretim yapıyoruz.",
                160,
            )
            extractionValid = extractionReply.contains("Anadolu", ignoreCase = true) &&
                extractionReply.contains("Gaziantep", ignoreCase = true)
            tr = extractionValid

            val polishReply = inference.generate(
                spec, file, "Odpowiadaj krótko po polsku.",
                "Napisz jedno krótkie zdanie po polsku o sprzedaży granulatu.",
                128,
            )
            pl = polishReply.isNotBlank() && polishReply.any { it in "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ" || it.isLetter() } &&
                polishReply.length in 5..600

            val englishReply = inference.generate(
                spec, file, "Answer briefly in English.",
                "Write one short English sentence about selling plastic granulate.",
                128,
            )
            en = englishReply.isNotBlank() && englishReply.length in 5..600
        } catch (error: Exception) {
            failure = error.message ?: error.javaClass.simpleName
        }
        val benchmark = ModelBenchmark(
            modelId = spec.id,
            ranAtEpochMs = started,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidSdk = Build.VERSION.SDK_INT,
            runtimeVersion = RUNTIME_VERSION,
            loadAndFirstAnswerMs = firstMs,
            totalMs = System.currentTimeMillis() - started,
            jsonActionValid = jsonValid,
            toolChoiceValid = toolValid,
            extractionValid = extractionValid,
            turkishHandled = tr,
            polishHandled = pl,
            englishHandled = en,
            availableRamBeforeBytes = ramBefore,
            availableRamAfterBytes = availableRam(context),
            failure = failure,
        )
        store.recordBenchmark(benchmark)
        return benchmark
    }

    private fun availableRam(context: Context): Long {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return info.availMem
    }
}
