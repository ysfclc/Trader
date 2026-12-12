package com.yusufculcu.trader.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.yusufculcu.trader.BuildConfig
import kotlinx.coroutines.delay

/**
 * Android app hands and eyes. Yusuf explicitly enables this service in
 * Android settings; operation is foreground and visible, with a kill switch
 * in the operator panel. Observation distils the tree with hard caps and
 * stable refs; password and editable values are never read into observation,
 * journal or model context. Actions re-resolve refs against the live tree
 * and verify label before acting. Sensitive screens stop the run in the
 * kernel; this service never types secrets.
 */
class TraderAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Observation is pull-based from the kernel; events only refresh
        // the foreground package marker. No background capture.
        event?.packageName?.toString()?.let { foregroundPackage = it }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: TraderAccessibilityService? = null
            private set
        @Volatile var foregroundPackage: String = ""
            private set

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${TraderAccessibilityService::class.java.name}"
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        fun openSettings(context: Context) {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/** Kill switch + bridge between kernel tools and the accessibility service. */
object AccessibilityBridge {
    private const val PREFS = "trader_agent"
    private const val KEY_KILL = "accessibility_kill_switch"

    fun killSwitchOn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_KILL, false)

    fun setKillSwitch(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_KILL, on).apply()
    }

    fun readiness(context: Context): String? = when {
        !BuildConfig.ACCESSIBILITY_INCLUDED ->
            "App control is not included in this installable build. Play Protect blocks " +
                "downloaded apps that declare an accessibility service, so this sideload " +
                "build leaves it out. The full operator build includes app control and " +
                "must be installed over ADB or through Play distribution."
        killSwitchOn(context) ->
            "Accessibility kill switch is ON. Owner: Yusuf turns it off in the operator panel."
        !TraderAccessibilityService.isEnabledInSettings(context) ->
            "Trader accessibility service is not enabled. Owner: Yusuf enables it in Android Settings > Accessibility."
        TraderAccessibilityService.instance == null ->
            "Accessibility service enabled but not connected yet. Owner: Yusuf toggles it once in Android settings."
        else -> null
    }

    private var generation: Long = 0L
    private var refPaths: Map<String, List<Int>> = emptyMap()
    private var refLabels: Map<String, String> = emptyMap()
    @Volatile var lastObservation: AgentObservation? = null
        private set

    private data class Collected(
        val node: ObservationDistiller.RawNode,
        val path: List<Int>
    )

    fun observe(context: Context): AgentObservation? {
        val service = TraderAccessibilityService.instance ?: return null
        val root = service.rootInActiveWindow ?: return null
        val packageName = root.packageName?.toString().orEmpty()
        val collected = mutableListOf<Collected>()
        val textParts = mutableListOf<String>()
        collect(root, emptyList(), 0, collected, textParts)
        generation++
        val observation = ObservationDistiller.distill(
            surface = AgentSurface.APP,
            title = appLabel(context, packageName),
            location = packageName,
            rawText = textParts.joinToString("\n").take(20_000),
            nodes = collected.map { it.node },
            generation = generation,
            capturedAt = System.currentTimeMillis()
        )
        val kept = collected.filter { it.node.label.isNotBlank() || it.node.editable }
        val paths = mutableMapOf<String, List<Int>>()
        val labels = mutableMapOf<String, String>()
        var cursor = 0
        for (element in observation.elements) {
            val item = kept.getOrNull(cursor++) ?: break
            paths[element.ref] = item.path
            labels[element.ref] = element.label
        }
        refPaths = paths
        refLabels = labels
        lastObservation = observation
        root.recycle()
        return observation
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        path: List<Int>,
        depth: Int,
        out: MutableList<Collected>,
        textParts: MutableList<String>
    ) {
        if (depth > 24 || out.size >= ObservationDistiller.MAX_RAW_ELEMENTS) return
        val isPassword = node.isPassword
        val editable = node.isEditable
        val rawLabel = listOfNotNull(
            node.contentDescription?.toString(),
            if (editable || isPassword) null else node.text?.toString(),
            node.hintText?.toString()
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        val label = rawLabel.replace(Regex("\\s+"), " ").trim()
        if (!editable && !isPassword && label.isNotBlank() && textParts.size < 200) {
            textParts += label
        }
        if (label.isNotBlank() || editable || node.isClickable) {
            val bounds = Rect().also { node.getBoundsInScreen(it) }
            out += Collected(
                ObservationDistiller.RawNode(
                    role = node.className?.toString()?.substringAfterLast('.')?.take(24) ?: "node",
                    label = if (isPassword) "password field" else label,
                    clickable = node.isClickable,
                    editable = editable && !isPassword,
                    enabled = node.isEnabled,
                    isPassword = isPassword,
                    hint = when {
                        isPassword -> ""
                        editable && !node.text.isNullOrEmpty() -> "has ${node.text.length} chars"
                        bounds.width() > 0 -> ""
                        else -> ""
                    },
                    path = path.joinToString(".")
                ),
                path
            )
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, path + i, depth + 1, out, textParts)
            child.recycle()
        }
    }

    private fun resolve(path: List<Int>): AccessibilityNodeInfo? {
        val service = TraderAccessibilityService.instance ?: return null
        var node = service.rootInActiveWindow ?: return null
        for (index in path) {
            val child = node.getChild(index) ?: return null
            if (node !== service.rootInActiveWindow) node.recycle()
            node = child
        }
        return node
    }

    private fun labelOf(node: AccessibilityNodeInfo): String =
        listOfNotNull(
            node.contentDescription?.toString(),
            if (node.isEditable || node.isPassword) null else node.text?.toString(),
            node.hintText?.toString()
        ).firstOrNull { it.isNotBlank() }?.replace(Regex("\\s+"), " ")?.trim().orEmpty()

    suspend fun click(context: Context, ref: String): AgentToolResult {
        readiness(context)?.let { return AgentToolResult.blocked(it, "Yusuf: accessibility setup") }
        val path = refPaths[ref] ?: return AgentToolResult.failure("Ref $ref expired. Re-observe the app.")
        val expected = refLabels[ref].orEmpty()
        var node = resolve(path) ?: return AgentToolResult.failure("Element gone. Re-observe the app.")
        val liveLabel = labelOf(node)
        if (expected.isNotBlank() && liveLabel.isNotBlank() &&
            !liveLabel.equals(expected, ignoreCase = true) && !liveLabel.contains(expected, ignoreCase = true)
        ) {
            node.recycle()
            return AgentToolResult.failure(
                "Screen changed: expected '$expected', found '$liveLabel'. Re-observe; nothing was tapped."
            )
        }
        var hops = 0
        while (!node.isClickable && hops < 8) {
            val parent = node.parent ?: break
            node.recycle()
            node = parent
            hops++
        }
        val performed = node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.recycle()
        if (!performed) return AgentToolResult.failure("Tap on '$expected' was not accepted by the app.")
        delay(900)
        val observation = observe(context)
        return AgentToolResult(
            ok = true,
            summary = "Tapped '$expected'; foreground now ${observation?.location}",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = "Post-tap observation gen=${observation?.generation} in ${observation?.location}"
        )
    }

    suspend fun setText(context: Context, ref: String, text: String): AgentToolResult {
        readiness(context)?.let { return AgentToolResult.blocked(it, "Yusuf: accessibility setup") }
        val path = refPaths[ref] ?: return AgentToolResult.failure("Ref $ref expired. Re-observe the app.")
        val node = resolve(path) ?: return AgentToolResult.failure("Field gone. Re-observe the app.")
        if (node.isPassword) {
            node.recycle()
            return AgentToolResult.blocked(
                "Password field refused. The agent never types secrets.",
                "Yusuf types secrets himself"
            )
        }
        if (!node.isEditable) {
            node.recycle()
            return AgentToolResult.failure("Element is not editable.")
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val performed = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        val readBack = node.text?.toString().orEmpty()
        node.recycle()
        if (!performed || readBack != text) {
            return AgentToolResult.failure("Text not verified in field. Nothing was sent.")
        }
        val observation = observe(context)
        return AgentToolResult(
            ok = true,
            summary = "Typed ${text.length} chars; exact field equality verified. Not sent.",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = "Field read-back equals approved text (${text.length} chars)"
        )
    }

    suspend fun scroll(context: Context, direction: String): AgentToolResult {
        readiness(context)?.let { return AgentToolResult.blocked(it, "Yusuf: accessibility setup") }
        val service = TraderAccessibilityService.instance
            ?: return AgentToolResult.blocked("Accessibility service not connected.", "Yusuf: accessibility setup")
        val root = service.rootInActiveWindow
            ?: return AgentToolResult.failure("No foreground window to scroll.")
        val scrollable = findScrollable(root)
        val action = if (direction.lowercase() == "up") {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        val performed = scrollable?.performAction(action) == true
        root.recycle()
        if (!performed) return AgentToolResult.failure("No scrollable surface accepted the scroll.")
        delay(700)
        val observation = observe(context)
        return AgentToolResult(
            ok = true,
            summary = "Scrolled $direction in ${observation?.location}",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = "Post-scroll observation gen=${observation?.generation}"
        )
    }

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollable(child)
            if (found != null) return found
            child.recycle()
        }
        return null
    }

    suspend fun back(context: Context): AgentToolResult {
        readiness(context)?.let { return AgentToolResult.blocked(it, "Yusuf: accessibility setup") }
        val service = TraderAccessibilityService.instance
            ?: return AgentToolResult.blocked("Accessibility service not connected.", "Yusuf: accessibility setup")
        val performed = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        if (!performed) return AgentToolResult.failure("Back action was not accepted.")
        delay(700)
        val observation = observe(context)
        return AgentToolResult(
            ok = true,
            summary = "Pressed back; foreground now ${observation?.location}",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = "Post-back observation gen=${observation?.generation}"
        )
    }

    suspend fun openApp(context: Context, packageName: String): AgentToolResult {
        if (!AgentPolicy.packageAllowed(packageName, context.packageName)) {
            return AgentToolResult.blocked(
                "Package $packageName is not allowed for agent control.",
                "Trust plane package policy"
            )
        }
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return AgentToolResult.failure("App $packageName is not installed or has no launcher entry.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        delay(1_500)
        val observation = observe(context)
        val foreground = observation?.location ?: TraderAccessibilityService.foregroundPackage
        return AgentToolResult(
            ok = foreground == packageName,
            summary = "Opened $packageName; foreground is $foreground",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = if (foreground == packageName) "Foreground package read-back: $packageName" else null,
            blocker = if (foreground == packageName) null else "App did not reach foreground; Yusuf checks the screen."
        )
    }

    private fun appLabel(context: Context, packageName: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)
}
