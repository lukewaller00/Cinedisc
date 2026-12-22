package com.collector.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.collector.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class LibraryViewMode { GRID, LIST, SHELVES }

enum class EbayMarketplace(
    val id: String,
    val label: String,
    val currencyCode: String,
    val symbol: String,
    val siteDomain: String,
    val countryCode: String,
) {
    UK("EBAY_GB", "UK (£)", "GBP", "£", "ebay.co.uk", "GB"),
    US("EBAY_US", "US ($)", "USD", "$", "ebay.com", "US"),
    DE("EBAY_DE", "Germany (€)", "EUR", "€", "ebay.de", "DE"),
    AU("EBAY_AU", "Australia (A$)", "AUD", "A$", "ebay.com.au", "AU"),
    CA("EBAY_CA", "Canada (C$)", "CAD", "C$", "ebay.ca", "CA"),
    FR("EBAY_FR", "France (€)", "EUR", "€", "ebay.fr", "FR"),
}

data class AppSettings(
    val tmdbApiKey: String = "",
    val omdbApiKey: String = "",
    val ebayClientId: String = "",
    val ebayClientSecret: String = "",
    val ebayMarketplace: EbayMarketplace = EbayMarketplace.UK,
    val autoRefreshPrices: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val libraryGrid: Boolean = true,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val driveAccountEmail: String? = null,
    val autoSync: Boolean = false,
    val lastSyncAt: Long = 0,
    val localBackupUri: String? = null,
    val localBackupName: String? = null,
    val autoLocalBackup: Boolean = false,
    val lastLocalBackupAt: Long = 0,
    val currency: String = "£",
) {
    val hasTmdbKey get() = tmdbApiKey.isNotBlank()
    val hasEbayKeys get() = ebayClientId.isNotBlank() && ebayClientSecret.isNotBlank()
    val isEbaySandbox get() = ebayClientId.contains("-SBX-", ignoreCase = true) || ebayClientSecret.startsWith("SBX-", ignoreCase = true)
    val hasLocalBackupFile get() = !localBackupUri.isNullOrBlank()
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: SecretCrypto,
) {

    private object Keys {
        val tmdb = stringPreferencesKey("tmdb_api_key")
        val omdb = stringPreferencesKey("omdb_api_key")
        val ebayClientId = stringPreferencesKey("ebay_client_id")
        val ebayClientSecret = stringPreferencesKey("ebay_client_secret")
        val ebayMarketplace = stringPreferencesKey("ebay_marketplace")
        val autoRefreshPrices = booleanPreferencesKey("auto_refresh_prices")
        val theme = stringPreferencesKey("theme_mode")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val grid = booleanPreferencesKey("library_grid")
        val viewMode = stringPreferencesKey("library_view_mode")
        val driveEmail = stringPreferencesKey("drive_email")
        val autoSync = booleanPreferencesKey("auto_sync")
        val lastSync = longPreferencesKey("last_sync")
        val localBackupUri = stringPreferencesKey("local_backup_uri")
        val localBackupName = stringPreferencesKey("local_backup_name")
        val autoLocalBackup = booleanPreferencesKey("auto_local_backup")
        val lastLocalBackupAt = longPreferencesKey("last_local_backup_at")
        val currency = stringPreferencesKey("currency")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val legacyGrid = p[Keys.grid] ?: true
        val viewMode = p[Keys.viewMode]
            ?.let { runCatching { LibraryViewMode.valueOf(it) }.getOrNull() }
            ?: if (legacyGrid) LibraryViewMode.GRID else LibraryViewMode.LIST

        AppSettings(
            // User-entered keys take precedence (stored encrypted); fall back to BuildConfig when non-empty.
            tmdbApiKey = p[Keys.tmdb]?.let(crypto::decrypt)?.takeIf { it.isNotBlank() } ?: BuildConfig.TMDB_API_KEY,
            omdbApiKey = p[Keys.omdb]?.let(crypto::decrypt)?.takeIf { it.isNotBlank() } ?: BuildConfig.OMDB_API_KEY,
            ebayClientId = p[Keys.ebayClientId]?.let(crypto::decrypt)?.takeIf { it.isNotBlank() } ?: BuildConfig.EBAY_CLIENT_ID,
            ebayClientSecret = p[Keys.ebayClientSecret]?.let(crypto::decrypt)?.takeIf { it.isNotBlank() } ?: BuildConfig.EBAY_CLIENT_SECRET,
            ebayMarketplace = p[Keys.ebayMarketplace]
                ?.let { runCatching { EbayMarketplace.valueOf(it) }.getOrNull() }
                ?: EbayMarketplace.UK,
            autoRefreshPrices = p[Keys.autoRefreshPrices] ?: false,
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = p[Keys.dynamic] ?: true,
            libraryGrid = viewMode == LibraryViewMode.GRID,
            libraryViewMode = viewMode,
            driveAccountEmail = p[Keys.driveEmail],
            autoSync = p[Keys.autoSync] ?: false,
            lastSyncAt = p[Keys.lastSync] ?: 0,
            localBackupUri = p[Keys.localBackupUri],
            localBackupName = p[Keys.localBackupName],
            autoLocalBackup = p[Keys.autoLocalBackup] ?: false,
            lastLocalBackupAt = p[Keys.lastLocalBackupAt] ?: 0,
            currency = p[Keys.currency] ?: "£",
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTmdbKey(v: String) = context.dataStore.edit { prefs ->
        val trimmed = v.trim()
        if (trimmed.isEmpty()) prefs.remove(Keys.tmdb) else prefs[Keys.tmdb] = crypto.encrypt(trimmed)
    }

    suspend fun setOmdbKey(v: String) = context.dataStore.edit { prefs ->
        val trimmed = v.trim()
        if (trimmed.isEmpty()) prefs.remove(Keys.omdb) else prefs[Keys.omdb] = crypto.encrypt(trimmed)
    }

    suspend fun setEbayCredentials(clientId: String, clientSecret: String) = context.dataStore.edit { prefs ->
        val cleanId = clientId.trim()
        val cleanSecret = clientSecret.trim()
        if (cleanId.isEmpty()) prefs.remove(Keys.ebayClientId) else prefs[Keys.ebayClientId] = crypto.encrypt(cleanId)
        if (cleanSecret.isEmpty()) prefs.remove(Keys.ebayClientSecret) else prefs[Keys.ebayClientSecret] = crypto.encrypt(cleanSecret)
    }
    suspend fun setEbayMarketplace(marketplace: EbayMarketplace) = context.dataStore.edit {
        it[Keys.ebayMarketplace] = marketplace.name
    }
    suspend fun setAutoRefreshPrices(enabled: Boolean) = context.dataStore.edit {
        it[Keys.autoRefreshPrices] = enabled
    }
    suspend fun setThemeMode(v: ThemeMode) = context.dataStore.edit { it[Keys.theme] = v.name }
    suspend fun setDynamicColor(v: Boolean) = context.dataStore.edit { it[Keys.dynamic] = v }
    suspend fun setLibraryGrid(v: Boolean) = setLibraryViewMode(if (v) LibraryViewMode.GRID else LibraryViewMode.LIST)
    suspend fun setLibraryViewMode(mode: LibraryViewMode) = context.dataStore.edit {
        it[Keys.viewMode] = mode.name
        it[Keys.grid] = (mode == LibraryViewMode.GRID)
    }
    suspend fun setAutoSync(v: Boolean) = context.dataStore.edit { it[Keys.autoSync] = v }
    suspend fun setLastSync(v: Long) = context.dataStore.edit { it[Keys.lastSync] = v }
    suspend fun setCurrency(v: String) = context.dataStore.edit { it[Keys.currency] = v }
    suspend fun setDriveAccount(email: String?) = context.dataStore.edit {
        if (email == null) it.remove(Keys.driveEmail) else it[Keys.driveEmail] = email
    }
    suspend fun setLocalBackupFile(uri: String?, displayName: String?) = context.dataStore.edit {
        if (uri == null) {
            it.remove(Keys.localBackupUri)
            it.remove(Keys.localBackupName)
            it[Keys.autoLocalBackup] = false
        } else {
            it[Keys.localBackupUri] = uri
            if (displayName.isNullOrBlank()) it.remove(Keys.localBackupName) else it[Keys.localBackupName] = displayName
        }
    }
    suspend fun setAutoLocalBackup(enabled: Boolean) = context.dataStore.edit { it[Keys.autoLocalBackup] = enabled }
    suspend fun setLastLocalBackupAt(timestamp: Long) = context.dataStore.edit { it[Keys.lastLocalBackupAt] = timestamp }
}
