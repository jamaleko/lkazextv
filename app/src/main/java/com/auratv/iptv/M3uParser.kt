package com.auratv.iptv

import org.json.JSONObject

object M3uParser {
    fun parse(m3uContent: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        var cName = ""
        var cLogo = ""
        var cGroup = "Lainnya"
        val cHeaders = mutableMapOf<String, String>()
        var cKey: Pair<String, String>? = null

        for (raw in m3uContent.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF:") -> {
                    cHeaders.clear()
                    cKey = null
                    cLogo = attr(line, "tvg-logo") ?: ""
                    cGroup = attr(line, "group-title")?.ifEmpty { "Lainnya" } ?: "Lainnya"
                    val idx = line.lastIndexOf(',')
                    cName = if (idx != -1 && idx < line.length - 1) {
                        line.substring(idx + 1).trim()
                    } else {
                        attr(line, "tvg-name") ?: "TV"
                    }
                }
                line.startsWith("#EXTVLCOPT:http-user-agent=") -> {
                    cHeaders["User-Agent"] = line.substringAfter("=")
                }
                line.startsWith("#EXTVLCOPT:http-referrer=") -> {
                    cHeaders["Referer"] = line.substringAfter("=")
                }
                line.startsWith("#EXTHTTP:") -> {
                    try {
                        val j = JSONObject(line.substringAfter("#EXTHTTP:"))
                        val ks = j.keys()
                        while (ks.hasNext()) {
                            val k = ks.next()
                            cHeaders[k] = j.getString(k)
                        }
                    } catch (_: Exception) {}
                }
                line.startsWith("#KODIPROP:inputstream.adaptive.stream_headers=") -> {
                    line.substringAfter("=").split("|").forEach { p ->
                        val i = p.indexOf('=')
                        if (i > 0) cHeaders[p.substring(0, i)] = p.substring(i + 1)
                    }
                }
                line.startsWith("#KODIPROP:inputstream.adaptive.license_key=") -> {
                    val p = line.substringAfter("=").substringBefore("&").split(":")
                    if (p.size == 2 && p[0].length == 32 && p[1].length == 32) {
                        cKey = Pair(p[0], p[1])
                    }
                }
                !line.startsWith("#") -> {
                    val u = line.substringBefore("|")
                    if (cName.isNotEmpty() && u.startsWith("http")) {
                        channels.add(Channel(cName, cLogo, cGroup, u, cHeaders.toMap(), cKey))
                    }
                    cName = ""
                }
            }
        }
        return channels
    }

    private fun attr(l: String, a: String): String? {
        return """$a="([^"]*)"""".toRegex().find(l)?.groupValues?.get(1)
    }
}
