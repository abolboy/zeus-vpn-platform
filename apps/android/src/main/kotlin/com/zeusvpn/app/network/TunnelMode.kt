package com.zeusvpn.app.network

enum class TunnelMode(val label: String) {
    STEALTH("Stealth"),
    FAST("Fast"),
    BALANCED("AmneziaWG");

    companion object {
        fun fromStorage(raw: String?): TunnelMode =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

object TunnelModeProfileTuner {
    fun apply(profileText: String, mode: TunnelMode): String {
        val lines = profileText.lines().toMutableList()
        fun setKey(key: String, value: String, afterSection: String) {
            val line = "$key = $value"
            val idx = lines.indexOfFirst {
                val t = it.trim()
                t.startsWith("$key =") || t.startsWith("$key=")
            }
            if (idx >= 0) {
                lines[idx] = line
                return
            }
            val sec = lines.indexOfFirst { it.trim() == afterSection }
            if (sec >= 0) lines.add(sec + 1, line) else lines.add(line)
        }
        when (mode) {
            TunnelMode.FAST -> {
                setKey("MTU", "1380", "[Interface]")
                setKey("Jc", "2", "[Interface]")
                setKey("Jmin", "20", "[Interface]")
                setKey("Jmax", "40", "[Interface]")
                setKey("S1", "20", "[Interface]")
                setKey("S2", "60", "[Interface]")
                setKey("PersistentKeepalive", "15", "[Peer]")
            }
            TunnelMode.STEALTH -> {
                setKey("MTU", "1280", "[Interface]")
                setKey("Jc", "8", "[Interface]")
                setKey("Jmin", "50", "[Interface]")
                setKey("Jmax", "100", "[Interface]")
                setKey("S1", "70", "[Interface]")
                setKey("S2", "180", "[Interface]")
                setKey("PersistentKeepalive", "25", "[Peer]")
            }
            TunnelMode.BALANCED -> {
                setKey("MTU", "1280", "[Interface]")
                setKey("Jc", "4", "[Interface]")
                setKey("Jmin", "40", "[Interface]")
                setKey("Jmax", "70", "[Interface]")
                setKey("S1", "47", "[Interface]")
                setKey("S2", "150", "[Interface]")
                setKey("PersistentKeepalive", "25", "[Peer]")
            }
        }
        return lines.joinToString("\n").trim() + "\n"
    }
}
