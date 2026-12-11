package com.collector.app

import com.collector.app.domain.BarcodeLookup
import org.junit.Assert.assertEquals
import org.junit.Test

class BarcodeLookupTest {

    @Test
    fun normalizesUpcAToEan13() {
        assertEquals("0012345678905", BarcodeLookup.normalize("012345678905"))
    }

    @Test
    fun keepsEan13AsIs() {
        assertEquals("5051892123456", BarcodeLookup.normalize("5051892123456"))
    }

    @Test
    fun stripsFormattingCharacters() {
        assertEquals("0012345678905", BarcodeLookup.normalize("0-12345 67890-5"))
    }
}
