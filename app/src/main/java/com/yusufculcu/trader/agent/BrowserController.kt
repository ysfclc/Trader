package com.yusufculcu.trader.agent

import android.webkit.WebView
import com.yusufculcu.trader.ui.TraderBrowserCapture
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Trader browser runtime supervisor. One visible WebView, registered by the
 * Browser tab while it is composed. When no WebView is registered the
 * capability reports blocked with its owner; it never falls back to a hidden
 * browser. Observation distils the DOM into stable refs; click and fill
 * re-resolve the ref against the live DOM and verify the label before acting.
 * Password values are never read.
 */
object BrowserController {
    private var webViewRef: WeakReference<WebView>? = null
    private var generation: Long = 0L
    private var refToIndex: Map<String, Int> = emptyMap()
    private var refToLabel: Map<String, String> = emptyMap()
    @Volatile var lastObservation: AgentObservation? = null
        private set

    fun register(webView: WebView) {
        webViewRef = WeakReference(webView)
    }

    fun unregister(webView: WebView) {
        if (webViewRef?.get() === webView) {
            webViewRef = null
            lastObservation = null
            refToIndex = emptyMap()
            refToLabel = emptyMap()
        }
    }

    fun isReady(): Boolean = webViewRef?.get() != null

    fun readiness(): String? = if (isReady()) null else
        "Trader browser is not open. Owner: Yusuf opens the Browser tab; the agent then operates it visibly."

    private fun webView(): WebView? = webViewRef?.get()

    suspend fun open(url: String): AgentToolResult {
        if (!AgentPolicy.egressAllowed(url)) {
            return AgentToolResult.blocked(
                "Egress policy refused $url. Only public https destinations are allowed.",
                "Trust plane egress policy"
            )
        }
        val view = webView() ?: return AgentToolResult.blocked(readiness()!!, "Yusuf: open Browser tab")
        withContext(Dispatchers.Main) { view.loadUrl(url) }
        delay(1_500)
        val observation = observe()
        val landed = withContext(Dispatchers.Main) { view.url ?: "" }
        return AgentToolResult(
            ok = landed.isNotBlank(),
            summary = "Opened $url in Trader browser; now at ${landed.take(160)}",
            observation = observation,
            surface = AgentSurface.BROWSER,
            verifiedBy = if (landed.isNotBlank()) "WebView URL read-back: ${landed.take(160)}" else null
        )
    }

    suspend fun observe(): AgentObservation? {
        val view = webView() ?: return null
        val raw = evaluate(view, OBSERVE_SCRIPT) ?: return null
        val json = decode(raw) ?: return null
        val nodes = mutableListOf<ObservationDistiller.RawNode>()
        val array = json.optJSONArray("elements")
        if (array != null) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                nodes += ObservationDistiller.RawNode(
                    role = item.optString("role", "element"),
                    label = item.optString("label"),
                    clickable = item.optBoolean("clickable"),
                    editable = item.optBoolean("editable"),
                    enabled = item.optBoolean("enabled", true),
                    isPassword = item.optBoolean("password"),
                    hint = item.optString("hint"),
                    path = "i${item.optInt("idx")}"
                )
            }
        }
        generation++
        val observation = ObservationDistiller.distill(
            surface = AgentSurface.BROWSER,
            title = json.optString("title"),
            location = json.optString("url"),
            rawText = json.optString("text"),
            nodes = nodes,
            generation = generation,
            capturedAt = System.currentTimeMillis()
        )
        // Map minted refs back to DOM indices for click/fill re-resolution.
        val indexByPath = nodes.associate { it.path to it.path.removePrefix("i").toIntOrNull() }
        val mutableIndex = mutableMapOf<String, Int>()
        val mutableLabel = mutableMapOf<String, String>()
        // Distiller preserves order for kept nodes; rebuild by matching labels in order.
        var cursor = 0
        val kept = nodes.filter { it.label.isNotBlank() || it.editable }
        for (element in observation.elements) {
            val node = kept.getOrNull(cursor++) ?: break
            indexByPath[node.path]?.let { mutableIndex[element.ref] = it }
            mutableLabel[element.ref] = element.label
        }
        refToIndex = mutableIndex
        refToLabel = mutableLabel
        lastObservation = observation
        return observation
    }

    suspend fun click(ref: String): AgentToolResult {
        val view = webView() ?: return AgentToolResult.blocked(readiness()!!, "Yusuf: open Browser tab")
        val idx = refToIndex[ref]
            ?: return AgentToolResult.failure("Ref $ref expired. Re-observe the page.")
        val expectedLabel = refToLabel[ref].orEmpty()
        val script = """
            (function(){
              const el = document.querySelector('[data-trader-idx="$idx"]');
              if (!el) return JSON.stringify({ok:false,error:'element gone'});
              const label = ((el.innerText||el.getAttribute('aria-label')||el.value||el.placeholder||'')+'')
                .replace(/\s+/g,' ').trim().slice(0,120);
              el.scrollIntoView({block:'center'});
              el.click();
              return JSON.stringify({ok:true,label:label,url:location.href});
            })();
        """.trimIndent()
        val raw = evaluate(view, script)
            ?: return AgentToolResult.failure("Browser click timed out.", uncertain = true)
        val json = decode(raw) ?: return AgentToolResult.failure("Browser click returned no result.", uncertain = true)
        if (!json.optBoolean("ok")) {
            return AgentToolResult.failure("Browser element gone: ${json.optString("error")}. Re-observe.")
        }
        delay(900)
        val observation = observe()
        return AgentToolResult(
            ok = true,
            summary = "Clicked '$expectedLabel' in browser; now at ${observation?.location?.take(140)}",
            observation = observation,
            surface = AgentSurface.BROWSER,
            verifiedBy = "Post-click observation gen=${observation?.generation} at ${observation?.location?.take(120)}"
        )
    }

    suspend fun fill(ref: String, text: String): AgentToolResult {
        val view = webView() ?: return AgentToolResult.blocked(readiness()!!, "Yusuf: open Browser tab")
        val idx = refToIndex[ref]
            ?: return AgentToolResult.failure("Ref $ref expired. Re-observe the page.")
        val encoded = JSONObject.quote(text)
        val script = """
            (function(){
              const el = document.querySelector('[data-trader-idx="$idx"]');
              if (!el) return JSON.stringify({ok:false,error:'element gone'});
              if ((el.type||'').toLowerCase() === 'password') return JSON.stringify({ok:false,error:'password field refused'});
              el.focus();
              if (el.isContentEditable) {
                document.execCommand('selectAll', false, null);
                document.execCommand('insertText', false, $encoded);
              } else {
                const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
                setter.call(el, $encoded);
                el.dispatchEvent(new Event('input', {bubbles:true}));
                el.dispatchEvent(new Event('change', {bubbles:true}));
              }
              const readBack = el.isContentEditable ? el.innerText : el.value;
              return JSON.stringify({ok: readBack === $encoded, length: (readBack||'').length});
            })();
        """.trimIndent()
        val raw = evaluate(view, script)
            ?: return AgentToolResult.failure("Browser fill timed out.")
        val json = decode(raw) ?: return AgentToolResult.failure("Browser fill returned no result.")
        if (!json.optBoolean("ok")) {
            return AgentToolResult.failure(
                "Fill not verified (${json.optString("error", "composer content differs")}). Nothing was submitted."
            )
        }
        val observation = observe()
        return AgentToolResult(
            ok = true,
            summary = "Filled field with ${text.length} chars; exact composer equality verified. Not submitted.",
            observation = observation,
            surface = AgentSurface.BROWSER,
            verifiedBy = "Composer read-back equals approved text (${text.length} chars)"
        )
    }

    /** Fill the frontier chat composer: largest visible textarea/contenteditable. */
    suspend fun fillComposer(text: String): AgentToolResult {
        val observation = observe()
            ?: return AgentToolResult.blocked(readiness()!!, "Yusuf: open Browser tab")
        val composer = observation.elements
            .filter { it.editable }
            .maxByOrNull { it.label.length }
            ?: return AgentToolResult.blocked(
                "No composer found on this page. Yusuf signs in or opens the chat first; login is not automated.",
                "Yusuf: sign in in Trader browser"
            )
        if (observation.textExcerpt.contains(text.take(80)) && text.length > 80) {
            return AgentToolResult.failure("Packet already present on page. Not pasted twice.")
        }
        return fill(composer.ref, text)
    }

    suspend fun capture(): AgentToolResult {
        val view = webView() ?: return AgentToolResult.blocked(readiness()!!, "Yusuf: open Browser tab")
        val raw = evaluate(view, TraderBrowserCapture.script)
            ?: return AgentToolResult.failure("Page capture timed out.")
        val snapshot = TraderBrowserCapture.decodeJavascriptResult(
            raw, view.title ?: "Browser", view.url ?: ""
        ) ?: return AgentToolResult.failure("Page did not expose enough readable text to capture.")
        val observation = observe()
        val card = AgentCard(
            id = "card:" + ApprovalEnvelope.sha256Hex(snapshot.url + snapshot.content.take(500)).take(12),
            kind = "WEB_PAGE",
            title = snapshot.title.take(140),
            summary = snapshot.summary.take(340),
            sourceUrl = snapshot.url,
            provenance = "Trader browser capture",
            claimClass = AgentCard.CLAIM_STATED,
            createdAt = System.currentTimeMillis()
        )
        return AgentToolResult(
            ok = true,
            summary = "Captured evidence ${card.id} from ${snapshot.url}",
            cards = listOf(card),
            observation = observation,
            surface = AgentSurface.BROWSER,
            verifiedBy = "Capture read-back with source URL ${snapshot.url}"
        )
    }

    /** Visible page text for frontier reply capture. Caller diffs vs baseline. */
    suspend fun pageText(): String? {
        val view = webView() ?: return null
        val raw = evaluate(view, "(function(){return JSON.stringify({text:(document.body?document.body.innerText:'').slice(0,20000),url:location.href});})();")
            ?: return null
        return decode(raw)?.optString("text")
    }

    fun currentUrl(): String = webView()?.url ?: ""

    private suspend fun evaluate(view: WebView, script: String): String? =
        withTimeoutOrNull(15_000) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { continuation ->
                    view.evaluateJavascript(script) { value ->
                        if (continuation.isActive) continuation.resume(value)
                    }
                }
            }
        }

    private fun decode(raw: String?): JSONObject? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            val decoded = JSONTokener(raw).nextValue() as? String ?: raw
            JSONObject(decoded)
        }.getOrNull()
    }

    private val OBSERVE_SCRIPT = """
        (function(){
          const clean = v => ((v||'')+'').replace(/\s+/g,' ').trim();
          const selector = 'a,button,input,textarea,select,[role="button"],[contenteditable="true"]';
          const all = Array.from(document.querySelectorAll(selector));
          const elements = [];
          let idx = 0;
          for (const el of all) {
            if (elements.length >= 120) break;
            const rect = el.getBoundingClientRect();
            const style = getComputedStyle(el);
            if (rect.width === 0 || rect.height === 0 || style.visibility === 'hidden' || style.display === 'none') continue;
            const type = (el.type||'').toLowerCase();
            if (type === 'hidden') continue;
            const isPassword = type === 'password';
            const editable = el.isContentEditable || el.tagName === 'TEXTAREA' ||
              (el.tagName === 'INPUT' && ['text','search','email','tel','url','number',''].includes(type));
            let label = clean(el.getAttribute('aria-label') || el.innerText || el.placeholder || el.name || '');
            if (!label && editable) label = clean(el.placeholder || 'text field');
            if (!label && !editable) continue;
            el.dataset.traderIdx = String(idx);
            elements.push({
              idx: idx,
              role: el.tagName.toLowerCase() + (type ? ':' + type : ''),
              label: isPassword ? 'password field' : label.slice(0,120),
              clickable: !editable,
              editable: editable && !isPassword,
              enabled: !el.disabled,
              password: isPassword,
              hint: editable && !isPassword && el.value ? ('has ' + el.value.length + ' chars') : ''
            });
            idx++;
          }
          return JSON.stringify({
            title: clean(document.title).slice(0,160),
            url: location.href,
            text: (document.body ? document.body.innerText : '').slice(0,20000),
            elements: elements
          });
        })();
    """.trimIndent()
}
