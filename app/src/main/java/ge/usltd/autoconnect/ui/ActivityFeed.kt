package ge.usltd.autoconnect.ui

enum class EventType { ONLINE, VERIFY, PORTAL, AUTH, WIFI, WARNING, ERROR, MONITOR }

data class MonitorEvent(val time: String, val title: String, val type: EventType)

private val line = Regex("""^\d{4}-\d\d-\d\d (\d\d:\d\d:\d\d)\.\d{3} [+-]\d{4} \[\d+] (?:\[attempt \d+ observed=\d+] )?(.+)$""")

// Only surface known monitor events. Raw URLs and network dumps stay in Logs.
fun recentEvents(log: String): List<MonitorEvent> =
    log.lines().asReversed().asSequence().mapNotNull { raw ->
        val (time, message) = line.matchEntire(raw)?.destructured ?: return@mapNotNull null
        val title = message.removePrefix("Status: ")
        val type = when {
            title.startsWith("Connected — waiting") -> EventType.VERIFY
            title.startsWith("Connected —") -> EventType.ONLINE
            title.startsWith("HTTPS 204;") -> EventType.ONLINE
            title.startsWith("Target Wi-Fi") -> EventType.VERIFY
            title.startsWith("Captive portal — unsupported") -> EventType.ERROR
            title.startsWith("Captive portal") -> EventType.PORTAL
            title.startsWith("Fresh portal redirect") -> EventType.PORTAL
            title.startsWith("Authenticating") || title.startsWith("Continue clicked") -> EventType.AUTH
            title.startsWith("Fast login failed") || title.startsWith("Retry") ||
                title.startsWith("Location permission") -> EventType.WARNING
            title.startsWith("Main page error") || title.startsWith("Portal error") ||
                title.startsWith("Monitor start failed") -> EventType.ERROR
            title.startsWith("Wi-Fi network") || title.startsWith("Waiting for supported") -> EventType.WIFI
            title.startsWith("Monitor started") || title == "Monitor stopped" ||
                title == "Manual retry requested" -> EventType.MONITOR
            else -> return@mapNotNull null
        }
        MonitorEvent(time, title.substringBefore(" — adaptor API").take(100), type)
    }.take(30).toList()
