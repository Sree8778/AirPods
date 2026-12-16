package dev.podbridge.diag

import java.net.URLEncoder

/**
 * Builds the text a user pastes into a public GitHub issue. Everything that could identify the user is removed
 * first: Bluetooth addresses, serial numbers, names such as "Alex's AirPods", e-mail and IP addresses.
 */
object BugReport {
    const val NEW_ISSUE = "https://github.com/Sree8778/AirPods/issues/new"

    /** GitHub rejects very long URLs, so the pre-filled issue stays below this length. */
    private const val MAX_URL = 7000

    private val mac = Regex("""\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val owner = Regex(
        """(?:\p{Lu}[^\s,;:()"]*\s)?[^\s,;:()"]+['’]s\s+(?=(?i:AirPods|Beats|iPad|iPhone|Mac|MacBook|iMac|Pixel|Galaxy|Watch|PC|Laptop|Phone|Tablet)\b)""",
    )

    data class Facts(
        val appVersion: String,
        val phone: String,
        val android: String,
        val airPodsModel: String?,
        val firmware: String?,
        val bluetoothConnected: Boolean,
        val controlChannelOpen: Boolean,
        val lastError: String?,
        val bleModel: String?,
        val controls: Map<Int, Pair<Int, Int>>,
        val log: List<String>,
    )

    /**
     * Removes personal details from [text]. [secrets] are exact values to hide wherever they appear, such as
     * the AirPods' Bluetooth name and serial numbers.
     */
    fun redact(text: String, secrets: Collection<String?> = emptyList()): String {
        var out = text
        secrets.filterNotNull().map { it.trim() }.filter { it.length >= 3 }.sortedByDescending { it.length }
            .forEach { out = out.replace(it, if (it.contains("AirPods", true)) "AirPods" else "[hidden]", ignoreCase = true) }
        out = mac.replace(out, "XX:XX:XX:XX:XX:XX")
        out = email.replace(out, "[email]")
        out = ipv4.replace(out, "[ip]")
        out = owner.replace(out, "")
        return out
    }

    /** The full plain-text report, already redacted. [logLines] limits how much of the event log is included. */
    fun text(f: Facts, secrets: Collection<String?>, logLines: Int = f.log.size): String = redact(buildString {
        appendLine("EZ Pair ${f.appVersion}")
        appendLine("Phone: ${f.phone}, Android ${f.android}")
        appendLine("AirPods: ${f.airPodsModel ?: "unknown"}${f.firmware?.let { ", firmware $it" } ?: ""}")
        appendLine("Bluetooth: ${if (f.bluetoothConnected) "connected" else "disconnected"}, control channel: ${if (f.controlChannelOpen) "open" else "closed"}")
        f.bleModel?.let { appendLine("BLE model: $it") }
        f.lastError?.let { appendLine("Last error: $it") }
        if (f.controls.isNotEmpty()) {
            appendLine("Settings: " + f.controls.entries.sortedBy { it.key }
                .joinToString(" ") { (id, v) -> "%02X=%d,%d".format(id, v.first, v.second) })
        }
        if (logLines > 0 && f.log.isNotEmpty()) {
            appendLine()
            appendLine("Event log (newest first):")
            f.log.take(logLines).forEach { appendLine(it) }
        }
    }.trimEnd(), secrets)

    /**
     * A link that opens a new GitHub issue with the bug-report form filled in. The event log is shortened when
     * needed so the link stays short enough for GitHub; the full report goes to the clipboard.
     */
    fun issueUrl(f: Facts, secrets: Collection<String?>): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        fun build(lines: Int): String {
            val params = linkedMapOf(
                "template" to "bug_report.yml",
                "airpods" to redact(f.airPodsModel ?: "", secrets),
                "phone" to redact("${f.phone}, Android ${f.android}", secrets),
                "version" to f.appVersion,
                "diagnostics" to text(f, secrets, lines),
            )
            return NEW_ISSUE + "?" + params.entries.joinToString("&") { (k, v) -> "$k=${enc(v)}" }
        }
        var lines = f.log.size
        var url = build(lines)
        while (url.length > MAX_URL && lines > 0) {
            lines = if (lines > 10) lines * 2 / 3 else lines - 1
            url = build(lines)
        }
        return url
    }
}
