package com.collector.app

import com.collector.app.data.local.DiscFormat
import com.collector.app.domain.TitleCleaner
import com.collector.app.domain.formatSeasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleCleanerTest {

    @Test
    fun parsesMovieSteelbookWithYearAndFormat() {
        val parsed = TitleCleaner.parse("The Dark Knight (Blu-ray + Digital) [2008] Steelbook Edition")
        assertEquals("The Dark Knight", parsed.query)
        assertEquals(2008, parsed.year)
        assertEquals(DiscFormat.BLU_RAY, parsed.format)
        assertEquals("SteelBook", parsed.edition)
        assertFalse(parsed.looksLikeTv)
    }

    @Test
    fun parses4kUhdAndRegionFree() {
        val parsed = TitleCleaner.parse("Blade Runner 2049 [4K Ultra HD + Blu-ray] (2017) Region Free")
        assertEquals("Blade Runner 2049", parsed.query)
        assertEquals(2017, parsed.year)
        assertEquals(DiscFormat.UHD_4K, parsed.format)
        assertEquals("FREE", parsed.region)
    }

    @Test
    fun parsesCompleteSeriesTvBoxSet() {
        val parsed = TitleCleaner.parse("Breaking Bad: The Complete Series [DVD] [Region 2]")
        assertEquals("Breaking Bad", parsed.query)
        assertEquals(DiscFormat.DVD, parsed.format)
        assertTrue(parsed.completeSeries)
        assertTrue(parsed.looksLikeTv)
        assertEquals("2", parsed.region)
    }

    @Test
    fun parsesMultiSeasonRange() {
        val parsed = TitleCleaner.parse("Game of Thrones - Seasons 1-3 (Blu-ray)")
        assertEquals("Game of Thrones", parsed.query)
        assertEquals(DiscFormat.BLU_RAY, parsed.format)
        assertEquals(listOf(1, 2, 3), parsed.seasons)
        assertFalse(parsed.completeSeries)
        assertTrue(parsed.looksLikeTv)
    }

    @Test
    fun parsesOrdinalSeason() {
        val parsed = TitleCleaner.parse("The Sopranos: The Complete First Season [DVD]")
        assertEquals("The Sopranos", parsed.query)
        assertEquals(DiscFormat.DVD, parsed.format)
        assertEquals(listOf(1), parsed.seasons)
        assertTrue(parsed.looksLikeTv)
    }

    @Test
    fun formatsSeasonRangesReadable() {
        assertEquals("Complete Series", formatSeasons(emptyList(), complete = true))
        assertEquals("", formatSeasons(emptyList(), complete = false))
        assertEquals("Season 2", formatSeasons(listOf(2), complete = false))
        assertEquals("Seasons 1–3, 5", formatSeasons(listOf(5, 1, 3, 2), complete = false))
    }

    @Test
    fun parsesWolfOfWallStreetWithTrailingBarcodeAndActor() {
        val parsed = TitleCleaner.parse("The Wolf Of Wall Street [blu-ray] [2013] [region Free], 5050582972832, Leonardo.")
        assertEquals("The Wolf Of Wall Street", parsed.query)
        assertEquals(2013, parsed.year)
        assertEquals(DiscFormat.BLU_RAY, parsed.format)
        assertEquals("FREE", parsed.region)
        assertFalse(parsed.looksLikeTv)
    }

    @Test
    fun parsesOfferTitleWithUltraVioletNoise() {
        val parsed = TitleCleaner.parse("The Wolf of Wall Street (Includes UltraViolet Copy)")
        assertEquals("The Wolf of Wall Street", parsed.query)
    }

    @Test
    fun candidateQueriesStripEmbeddedCodesCommasAndTrailingNames() {
        val queries = TitleCleaner.candidateQueries(
            raw = "Inception 5051892123456 B0047WJ11G, Christopher Nolan",
            extraTitles = listOf("Inception (Triple Play Blu-ray + DVD + Digital Copy)"),
        )
        assertTrue(queries.contains("Inception"))
        assertEquals("Inception, Christopher Nolan", queries.first())

        val wordFallback = TitleCleaner.candidateQueries("The Matrix Warner Bros")
        assertTrue(wordFallback.contains("The Matrix"))
    }
}
