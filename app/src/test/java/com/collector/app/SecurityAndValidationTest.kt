package com.collector.app

import com.collector.app.data.local.MediaType
import com.collector.app.data.repository.TitleRepository
import com.collector.app.data.settings.AesGcmCrypto
import com.collector.app.data.sync.BackupValidation
import com.collector.app.di.redactSensitiveQueryParams
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecurityAndValidationTest {

    private fun testKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun aesGcmCrypto_roundTripAndUniqueIvs() {
        val key = testKey()
        val secret = "tmdb_secret_example_12345"

        val enc1 = AesGcmCrypto.encryptWithKey(key, secret)
        val enc2 = AesGcmCrypto.encryptWithKey(key, secret)

        assertTrue(enc1.startsWith(AesGcmCrypto.PREFIX))
        assertTrue(enc2.startsWith(AesGcmCrypto.PREFIX))
        assertNotEquals(enc1, enc2)
        assertFalse(enc1.contains(secret))
        assertEquals(secret, AesGcmCrypto.decryptWithKey(key, enc1))
        assertEquals(secret, AesGcmCrypto.decryptWithKey(key, enc2))
    }

    @Test
    fun aesGcmCrypto_handlesBlankTamperedAndLegacyPlaintext() {
        val key = testKey()
        assertEquals("", AesGcmCrypto.encryptWithKey(key, ""))
        assertEquals("", AesGcmCrypto.encryptWithKey(key, "   "))
        assertEquals("", AesGcmCrypto.decryptWithKey(key, ""))

        // Legacy unencrypted value passes through seamlessly for migration.
        assertEquals("legacy_plain_key", AesGcmCrypto.decryptWithKey(key, "legacy_plain_key"))

        // Tampered or truncated encrypted payload returns "" rather than throwing.
        val enc = AesGcmCrypto.encryptWithKey(key, "my-secret")
        val tampered = enc.dropLast(4) + "AAAA"
        assertEquals("", AesGcmCrypto.decryptWithKey(key, tampered))
        assertEquals("", AesGcmCrypto.decryptWithKey(key, "${AesGcmCrypto.PREFIX}not_valid_base64!!"))
        assertEquals("", AesGcmCrypto.decryptWithKey(testKey(), enc))
    }

    @Test
    fun backupValidation_acceptsWithinLimitAndRejectsOversized() {
        val valid = "hello world".encodeToByteArray()
        assertArrayEquals(valid, BackupValidation.readBoundedBytes(ByteArrayInputStream(valid), maxBytes = 64))

        val oversized = ByteArray(100) { 0x41 }
        val thrown = runCatching {
            BackupValidation.readBoundedBytes(ByteArrayInputStream(oversized), maxBytes = 64)
        }.exceptionOrNull()
        assertTrue(thrown is IllegalArgumentException)
    }

    @Test
    fun titleRepository_parseKeyValidatesFormat() {
        assertEquals(MediaType.MOVIE to 123, TitleRepository.parseKey("movie:123"))
        assertEquals(MediaType.TV to 456, TitleRepository.parseKey("tv:456"))

        val invalidKeys = listOf("", "movie", "movie:abc", "movie:-1", "movie:0", "person:123", "movie:1:2")
        for (bad in invalidKeys) {
            val err = runCatching { TitleRepository.parseKey(bad) }.exceptionOrNull()
            assertTrue("Expected failure for $bad", err is IllegalArgumentException)
        }
    }

    @Test
    fun imdbRegex_validatesIdsAndBlocksPathInjection() {
        assertTrue(TitleRepository.IMDB_TITLE_ID_REGEX.matches("tt0133093"))
        assertFalse(TitleRepository.IMDB_TITLE_ID_REGEX.matches("tt123"))
        assertFalse(TitleRepository.IMDB_TITLE_ID_REGEX.matches("../../evil"))
        assertFalse(TitleRepository.IMDB_TITLE_ID_REGEX.matches("tt0133093?foo=bar"))

        assertTrue(TitleRepository.IMDB_PERSON_ID_REGEX.matches("nm0000138"))
        assertFalse(TitleRepository.IMDB_PERSON_ID_REGEX.matches("tt0133093"))
        assertFalse(TitleRepository.IMDB_PERSON_ID_REGEX.matches("nm0000138/extra"))
    }

    @Test
    fun redactSensitiveQueryParams_stripsApiKeysOnly() {
        val line = "--> GET https://api.themoviedb.org/3/search/movie?query=Matrix&api_key=SECRET123&page=1 http/1.1"
        val redacted = redactSensitiveQueryParams(line)
        assertFalse(redacted.contains("SECRET123"))
        assertTrue(redacted.contains("api_key=REDACTED"))
        assertTrue(redacted.contains("query=Matrix"))
        assertTrue(redacted.contains("page=1"))

        val omdbLine = "--> GET https://www.omdbapi.com/?i=tt0133093&apikey=OMDB999 http/1.1"
        val omdbRedacted = redactSensitiveQueryParams(omdbLine)
        assertFalse(omdbRedacted.contains("OMDB999"))
        assertTrue(omdbRedacted.contains("apikey=REDACTED"))
    }
}
