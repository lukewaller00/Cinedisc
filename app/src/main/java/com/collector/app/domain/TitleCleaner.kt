package com.collector.app.domain

import com.collector.app.data.local.DiscFormat

/**
 * Turns noisy retail product titles (from barcode databases) such as
 *   "The Dark Knight (Blu-ray + Digital) [2008] Steelbook Edition"
 *   "The Wolf Of Wall Street [blu-ray] [2013] [region Free], 5050582972832, Leonardo."
 *   "Breaking Bad: The Complete Series [DVD] [Region 2]"
 *   "Game of Thrones - Season 1-3 (Blu-ray)"
 * into a clean search query plus structured hints about the physical product.
 */
object TitleCleaner {

    data class Parsed(
        val query: String,
        val year: Int? = null,
        val format: DiscFormat? = null,
        val edition: String? = null,
        val seasons: List<Int> = emptyList(),
        val completeSeries: Boolean = false,
        val region: String? = null,
    ) {
        /** True if the product looks like a TV release. */
        val looksLikeTv: Boolean get() = completeSeries || seasons.isNotEmpty()
    }

    private val ordinals = mapOf(
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5,
        "sixth" to 6, "seventh" to 7, "eighth" to 8, "ninth" to 9, "tenth" to 10,
        "eleventh" to 11, "twelfth" to 12,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
    )
    private val ordinalAlt = ordinals.keys.joinToString("|")

    private val editionPatterns = listOf(
        "steelbook", "criterion collection", "collector'?s edition", "limited edition",
        "special edition", "extended edition", "extended cut", "director'?s cut", "ultimate edition",
        "anniversary edition", "\\d+(?:th)? anniversary(?: edition)?", "deluxe edition", "theatrical cut",
        "unrated", "remastered", "box ?set", "gift set", "mediabook", "definitive edition",
    )

    private val noisePatterns = listOf(
        "ultra ?hd", "4k", "uhd", "3d", "blu[- ]?ray", "bluray", "\\bbd\\b", "\\bdvd\\b", "hd[- ]?dvd",
        "\\+ ?digital(?: copy| code| hd| download)?", "digital(?: copy| code| hd| download)",
        "ultraviolet", "\\buv\\b", "triple play", "double play", "combi ?pack", "combo pack",
        "widescreen", "full ?screen",
        "region (?:free|[a-c0-9](?:/[a-c0-9])*)", "\\bregion\\b", "\\bpal\\b", "\\bntsc\\b",
        "cert(?:ificate)?\\s*(?:u|pg|12a?|15|18|r)\\b",
        "rated\\s*(?:g|pg(?:-13)?|r|nc-17|nr)\\b",
        "\\d+[- ]?dis[ck](?: set)?", "dis[ck] set", "multi[- ]?format", "\\bsealed\\b",
        "\\bincludes?\\b.*$", "\\bw/.*$", "with slipcover", "slipcover", "slipcase",
        "amaray", "digibook", "digipak", "lenticular", "o-ring", "\\bedition\\b",
    )

    // Captures title text followed by one or more bracketed tags, then a comma/semicolon/pipe listing suffix.
    private val trailingAfterBracketsRegex = Regex(
        """^(\s*[^\[({].*?(?:\[[^]]*]|\([^)]*\)|\{[^}]*\})(?:\s*(?:\[[^]]*]|\([^)]*\)|\{[^}]*\}))*)\s*[,;|].*$""",
    )
    private val barcodeNumberRegex = Regex("""\b\d{8,14}\b""")
    private val asinRegex = Regex("""\bB0[0-9A-Z]{8}\b""")

    fun parse(raw: String): Parsed {
        var s = " " + raw.replace('\u2013', '-').replace('\u2014', '-').replace('’', '\'') + " "
        val lower = s.lowercase()

        val format = detectFormat(lower)
        val region = Regex("region\\s*([a-c0-9](?:\\s*/\\s*[a-c0-9])*|free)", RegexOption.IGNORE_CASE)
            .find(s)?.groupValues?.get(1)?.replace(" ", "")?.uppercase()

        // Year: prefer a bracketed 4-digit year, else a trailing one.
        val yearMatch = Regex("[\\[(](19\\d{2}|20\\d{2})[\\])]").find(s)
            ?: Regex("\\b(19\\d{2}|20\\d{2})\\b\\s*$").find(s.trimEnd())
        val year = yearMatch?.groupValues?.get(1)?.toIntOrNull()

        val edition = editionPatterns.firstNotNullOfOrNull { p ->
            Regex(p, RegexOption.IGNORE_CASE).find(s)?.value
        }?.let { prettify(it) }

        // Drop trailing marketplace junk after metadata brackets (e.g. "Title [Blu-ray] [2013], 505058..., Actor.").
        trailingAfterBracketsRegex.matchEntire(s)?.let { m ->
            val headWithoutBrackets = m.groupValues[1]
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace(Regex("\\{[^}]*\\}"), " ")
            if (headWithoutBrackets.any { it.isLetterOrDigit() }) {
                s = m.groupValues[1]
            }
        }

        val (seasons, complete, seasonless) = extractSeasons(s)
        s = seasonless

        // Strip bracketed content, embedded barcodes/ASINs, and release year.
        s = s.replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\{[^}]*\\}"), " ")
            .replace(barcodeNumberRegex, " ")
            .replace(asinRegex, " ")
        if (year != null) s = s.replace(Regex("\\b$year\\b"), " ")

        (editionPatterns + noisePatterns).forEach { p -> s = s.replace(Regex(p, RegexOption.IGNORE_CASE), " ") }

        s = cleanQueryText(s)

        return Parsed(
            query = s.ifBlank { raw.trim() },
            year = year,
            format = format,
            edition = edition,
            seasons = seasons,
            completeSeries = complete,
            region = region,
        )
    }

    /**
     * Produces an ordered, deduplicated list of candidate search queries to try against TMDB,
     * falling back from the primary cleaned title to separator-split prefixes, offer titles,
     * and progressive trailing-word truncations.
     */
    fun candidateQueries(raw: String, extraTitles: List<String> = emptyList()): List<String> {
        val out = LinkedHashSet<String>()
        val primary = parse(raw).query

        addQueryVariants(primary, out)

        extraTitles.forEach { extra ->
            val cleaned = parse(extra).query
            addQueryVariants(cleaned, out)
        }

        // Progressive trailing-word truncation on the primary query (drops trailing actor/studio words).
        val words = primary.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size == 2) {
            val single = cleanQueryText(words.first())
            if (single.length >= 2) out += single
        } else if (words.size >= 3) {
            for (drop in 1..3) {
                val keep = words.size - drop
                if (keep >= 2) {
                    val truncated = cleanQueryText(words.take(keep).joinToString(" "))
                    if (truncated.length >= 2) out += truncated
                }
            }
        }

        return out.filter { it.length >= 2 }.distinct()
    }

    private fun addQueryVariants(query: String, out: LinkedHashSet<String>) {
        val base = cleanQueryText(query)
        if (base.isBlank()) return
        out += base
        for (sep in listOf(",", ";", "|", "/", ":", " - ")) {
            if (base.contains(sep)) {
                val prefix = cleanQueryText(base.substringBefore(sep))
                if (prefix.length >= 2) out += prefix
            }
        }
    }

    private fun cleanQueryText(input: String): String = input
        .replace(Regex("\\s*,\\s*(?:,\\s*)+"), ", ")
        .replace(Regex("[+&/|]\\s*$"), " ")
        .replace(Regex("\\s+"), " ")
        .replace(Regex("\\s+([,;:])"), "$1")
        .trim()
        .trim('-', ':', ',', ';', '+', '/', '|', '.', ' ')
        .replace(Regex("\\s*[-:;,]\\s*$"), "")
        .trim()

    fun detectFormat(lower: String): DiscFormat? = when {
        Regex("4k|ultra ?hd|\\buhd\\b").containsMatchIn(lower) -> DiscFormat.UHD_4K
        Regex("\\b3d\\b").containsMatchIn(lower) && Regex("blu").containsMatchIn(lower) -> DiscFormat.BLU_RAY_3D
        Regex("blu[- ]?ray|bluray|\\bbd\\b").containsMatchIn(lower) -> DiscFormat.BLU_RAY
        Regex("\\bdvd\\b").containsMatchIn(lower) -> DiscFormat.DVD
        else -> null
    }

    private data class SeasonResult(val seasons: List<Int>, val complete: Boolean, val remaining: String)

    private fun extractSeasons(input: String): SeasonResult {
        var s = input
        val found = sortedSetOf<Int>()
        var complete = false

        // "The Complete Series" / "Complete Collection" / "The Complete Box Set"
        Regex("(the )?complete (series|collection|box ?set|saga)", RegexOption.IGNORE_CASE).find(s)?.let {
            complete = true
            s = s.replace(it.value, " ")
        }

        // "Seasons 1-3", "Series 1 to 4", "Season 1, 2 & 3", "Seasons 1 - 5"
        val numList = "(\\d{1,2}(?:\\s*(?:-|to|,|&|and)\\s*\\d{1,2})*)"
        Regex("(?:the )?(?:complete )?(?:season|series)s?\\s*$numList", RegexOption.IGNORE_CASE).findAll(s).toList().forEach { m ->
            found += expandNumberList(m.groupValues[1])
            s = s.replace(m.value, " ")
        }

        // "The Complete First Season", "Season One", "First and Second Seasons"
        Regex(
            "(?:the )?(?:complete )?\\b((?:$ordinalAlt)(?:\\s*(?:,|&|and|to|-)\\s*(?:$ordinalAlt))*)\\s+(?:season|series)s?",
            RegexOption.IGNORE_CASE,
        ).findAll(s).toList().forEach { m ->
            found += expandOrdinalList(m.groupValues[1])
            s = s.replace(m.value, " ")
        }
        Regex("(?:season|series)\\s+($ordinalAlt)\\b", RegexOption.IGNORE_CASE).findAll(s).toList().forEach { m ->
            ordinals[m.groupValues[1].lowercase()]?.let { found += it }
            s = s.replace(m.value, " ")
        }

        // Bare "The Complete Series"-less "Complete Season" with no number left – treat as unspecified.
        s = s.replace(Regex("\\bthe complete\\b", RegexOption.IGNORE_CASE), " ")

        return SeasonResult(found.toList(), complete, s)
    }

    internal fun expandNumberList(text: String): List<Int> {
        val out = sortedSetOf<Int>()
        val norm = text.lowercase().replace("to", "-").replace("and", ",").replace("&", ",")
        norm.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            val range = part.split('-').mapNotNull { it.trim().toIntOrNull() }
            when {
                range.size >= 2 && range[0] <= range[1] && range[1] - range[0] < 50 -> out += (range[0]..range[1])
                range.isNotEmpty() -> out += range
            }
        }
        return out.toList()
    }

    private fun expandOrdinalList(text: String): List<Int> {
        val words = Regex(ordinalAlt, RegexOption.IGNORE_CASE).findAll(text).mapNotNull { ordinals[it.value.lowercase()] }.toList()
        val isRange = Regex("\\bto\\b|-").containsMatchIn(text)
        return if (isRange && words.size == 2 && words[0] <= words[1]) (words[0]..words[1]).toList() else words.distinct().sorted()
    }

    private fun prettify(s: String): String =
        s.trim().split(Regex("\\s+")).joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            .replace("Steelbook", "SteelBook")
}

/** Formats season coverage for display, e.g. [1,2,3,5] → "Seasons 1–3, 5". */
fun formatSeasons(seasons: List<Int>, complete: Boolean): String {
    if (complete) return "Complete Series"
    if (seasons.isEmpty()) return ""
    val sorted = seasons.distinct().sorted()
    val ranges = mutableListOf<String>()
    var start = sorted.first()
    var prev = start
    for (n in sorted.drop(1) + Int.MIN_VALUE) {
        if (n == prev + 1) { prev = n; continue }
        ranges += if (start == prev) "$start" else "$start–$prev"
        start = n; prev = n
    }
    return (if (sorted.size == 1) "Season " else "Seasons ") + ranges.joinToString(", ")
}
