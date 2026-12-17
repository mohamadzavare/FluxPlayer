package com.cdm.player.data

data class SeriesEpisode(val video: VideoItem, val season: Int, val episode: Int)

data class SeriesGroup(
    val name: String,
    val episodes: List<SeriesEpisode>,
) {
    val poster: VideoItem get() = episodes.first().video
}

/**
 * Detects TV-series episodes from file names:
 * S01E02, s1e2, 1x02, E025, EP25, Episode 25, قسمت ۲۵, فصل ۲ قسمت ۵.
 * Returns null for plain movies.
 */
object SeriesParser {

    private fun faDigitsToEn(s: String): String {
        val fa = "۰۱۲۳۴۵۶۷۸۹"; val ar = "٠١٢٣٤٥٦٧٨٩"
        return s.map { c ->
            when {
                c in fa -> '0' + fa.indexOf(c)
                c in ar -> '0' + ar.indexOf(c)
                else -> c
            }
        }.joinToString("")
    }

    private val qualityTags = Regex(
        "(?i)\\b(1080p|720p|480p|2160p|4k|bluray|web[- ]?dl|webrip|hdrip|dvdrip|x264|x265|h264|h265|hevc|aac|ac3|dts|10bit|hdr|remux|proper|repack|hardsub|softsub|fa|en)\\b"
    )

    fun cleanName(raw: String): String {
        var name = raw.substringBeforeLast('.')
        name = qualityTags.replace(name, " ")
        name = name.replace(Regex("[._\\[\\](){}@-]+"), " ")
        name = name.replace(Regex("\\s+"), " ").trim()
        // Drop trailing year-like / junk tokens left after cleaning.
        name = name.replace(Regex("\\s+(19|20)\\d{2}$"), "").trim()
        return name
    }

    /** Triple(seriesName, season, episode) or null. */
    fun parse(title: String): Triple<String, Int, Int>? {
        val t = faDigitsToEn(title)

        // فصل ۲ قسمت ۵  /  قسمت ۲۵
        Regex("فصل\\s*(\\d{1,2})\\s*قسمت\\s*(\\d{1,3})").find(t)?.let { m ->
            val name = cleanName(t.substring(0, m.range.first))
            if (name.isNotBlank()) return Triple(name, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        Regex("قسمت\\s*(\\d{1,3})").find(t)?.let { m ->
            val name = cleanName(t.substring(0, m.range.first))
            if (name.isNotBlank()) return Triple(name, 1, m.groupValues[1].toInt())
        }
        // S01E02
        Regex("(?i)\\bS(\\d{1,2})[ ._-]?E(\\d{1,3})\\b").find(t)?.let { m ->
            val name = cleanName(t.substring(0, m.range.first))
            if (name.isNotBlank()) return Triple(name, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        // 1x02
        Regex("\\b(\\d{1,2})x(\\d{1,3})\\b").find(t)?.let { m ->
            val name = cleanName(t.substring(0, m.range.first))
            if (name.isNotBlank()) return Triple(name, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        // Episode 25 / EP25 / E025 (require a name before it)
        Regex("(?i)\\b(?:EPISODE|EP|E)[ ._-]?(\\d{1,3})\\b").find(t)?.let { m ->
            val name = cleanName(t.substring(0, m.range.first))
            if (name.length >= 2) return Triple(name, 1, m.groupValues[1].toInt())
        }
        return null
    }

    fun group(videos: List<VideoItem>): List<SeriesGroup> {
        val byName = linkedMapOf<String, MutableList<SeriesEpisode>>()
        val displayName = mutableMapOf<String, String>()
        for (video in videos) {
            val parsed = parse(video.title) ?: continue
            val (name, season, episode) = parsed
            val key = name.lowercase()
            displayName.putIfAbsent(key, name)
            byName.getOrPut(key) { mutableListOf() }
                .add(SeriesEpisode(video, season, episode))
        }
        return byName.entries
            .map { (key, eps) ->
                SeriesGroup(
                    name = displayName[key] ?: key,
                    episodes = eps.sortedWith(compareBy({ it.season }, { it.episode }, { it.video.title })),
                )
            }
            .filter { it.episodes.size >= 2 }
            .sortedByDescending { g -> g.episodes.maxOfOrNull { it.video.dateAddedSec } ?: 0L }
    }
}
