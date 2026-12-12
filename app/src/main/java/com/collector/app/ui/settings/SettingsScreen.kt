package com.collector.app.ui.settings

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.collector.app.BuildConfig
import com.collector.app.data.repository.PricingRepository
import com.collector.app.data.settings.AppSettings
import com.collector.app.data.settings.EbayMarketplace
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.data.settings.ThemeMode
import com.collector.app.data.sync.GoogleDriveSyncProvider
import com.collector.app.data.sync.LocalBackupFiles
import com.collector.app.data.sync.PriceRefreshScheduler
import com.collector.app.data.sync.SyncManager
import com.collector.app.data.sync.SyncScheduler
import com.collector.app.data.sync.SyncState
import com.collector.app.ui.components.Fmt
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val drive: GoogleDriveSyncProvider,
    private val syncManager: SyncManager,
    private val syncScheduler: SyncScheduler,
    private val pricingRepo: PricingRepository,
    private val priceRefreshScheduler: PriceRefreshScheduler,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val syncState: StateFlow<SyncState> = syncManager.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _localBackupBusy = MutableStateFlow(false)
    val localBackupBusy: StateFlow<Boolean> = _localBackupBusy.asStateFlow()

    fun saveTmdbKey(key: String) = viewModelScope.launch {
        settingsRepo.setTmdbKey(key)
        _messages.emit(if (key.isBlank()) "TMDB key cleared" else "TMDB key saved")
    }

    fun saveOmdbKey(key: String) = viewModelScope.launch {
        settingsRepo.setOmdbKey(key)
        _messages.emit(if (key.isBlank()) "OMDb key cleared" else "OMDb key saved")
    }

    fun saveEbayCredentials(clientId: String, clientSecret: String) = viewModelScope.launch {
        settingsRepo.setEbayCredentials(clientId, clientSecret)
        val cleared = clientId.isBlank() && clientSecret.isBlank()
        _messages.emit(if (cleared) "eBay credentials cleared" else "eBay credentials saved")
    }

    fun saveAndTestEbayCredentials(clientId: String, clientSecret: String) = viewModelScope.launch {
        settingsRepo.setEbayCredentials(clientId, clientSecret)
        pricingRepo.testConnection()
            .onSuccess { isSandbox ->
                _messages.emit(
                    if (isSandbox) "eBay Sandbox token OK (note: Sandbox has no live Blu-ray listings; use Production keys for real prices)"
                    else "eBay Production API connection verified",
                )
            }
            .onFailure { e -> _messages.emit("eBay test failed: ${e.message ?: e.javaClass.simpleName}") }
    }

    fun setEbayMarketplace(marketplace: EbayMarketplace) = viewModelScope.launch {
        settingsRepo.setEbayMarketplace(marketplace)
    }

    fun setAutoRefreshPrices(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoRefreshPrices(enabled)
        priceRefreshScheduler.scheduleWeekly(enabled)
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    fun setCurrency(currency: String) = viewModelScope.launch { settingsRepo.setCurrency(currency) }

    fun setAutoSync(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoSync(enabled)
        syncScheduler.schedulePeriodic(enabled)
    }

    fun connectDrive(onNeedConsent: (PendingIntent) -> Unit) = viewModelScope.launch {
        runCatching { drive.authorize() }
            .onSuccess { res ->
                if (res.hasResolution()) {
                    res.pendingIntent?.let(onNeedConsent)
                } else {
                    val email = drive.accountEmail(res.accessToken) ?: "Google Account"
                    settingsRepo.setDriveAccount(email)
                    if (settings.value.autoSync) syncScheduler.schedulePeriodic(true)
                    _messages.emit("Connected to $email")
                    syncManager.sync()
                }
            }
            .onFailure { e ->
                _messages.emit("Drive sign-in failed: ${e.message ?: e.javaClass.simpleName}")
            }
    }

    fun onAuthIntentResult(data: Intent?) = viewModelScope.launch {
        runCatching {
            val res = drive.resultFromIntent(data)
            val email = drive.accountEmail(res.accessToken) ?: "Google Account"
            settingsRepo.setDriveAccount(email)
            if (settings.value.autoSync) syncScheduler.schedulePeriodic(true)
            _messages.emit("Connected to $email")
            syncManager.sync()
        }.onFailure { e ->
            _messages.emit("Drive authorization failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun syncNow(onNeedConsent: (PendingIntent) -> Unit) = viewModelScope.launch {
        when (val res = syncManager.sync()) {
            is SyncState.Success -> _messages.emit("Synced (${res.pulled} pulled${if (res.pushed) ", pushed" else ""})")
            is SyncState.Error -> {
                if (res.needsConsent) connectDrive(onNeedConsent)
                else _messages.emit("Sync error: ${res.message}")
            }
            else -> Unit
        }
    }

    fun disconnectDrive() = viewModelScope.launch {
        settingsRepo.setDriveAccount(null)
        syncScheduler.schedulePeriodic(false)
        _messages.emit("Google Drive disconnected")
    }

    fun exportBackup(uri: Uri) = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.exportTo(uri) }
            .onSuccess { _messages.emit("Backup exported") }
            .onFailure { e -> _messages.emit("Export failed: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun importBackup(uri: Uri) = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.importFrom(uri) }
            .onSuccess { s -> _messages.emit("Imported: ${s.added} added, ${s.updated} updated") }
            .onFailure { e -> _messages.emit("Import failed: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun saveCopyToDownloads() = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.saveBackupCopyToDownloads() }
            .onSuccess { res -> _messages.emit("Saved backup to ${res.fileName} (${res.itemCount} items)") }
            .onFailure { e -> _messages.emit("Device backup failed: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun createAndLinkBackupFile(uri: Uri) = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.linkLocalBackupFile(uri, mergeExistingFirst = false) }
            .onSuccess { (res, _) -> _messages.emit("Linked ${res.fileName} and backed up ${res.itemCount} items") }
            .onFailure { e -> _messages.emit("Couldn't link backup file: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun linkExistingBackupFile(uri: Uri) = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.linkLocalBackupFile(uri, mergeExistingFirst = true) }
            .onSuccess { (res, imp) ->
                val detail = if (imp != null) {
                    "merged ${imp.added} added, ${imp.updated} updated"
                } else {
                    "backed up ${res.itemCount} items"
                }
                _messages.emit("Linked ${res.fileName} ($detail)")
            }
            .onFailure { e -> _messages.emit("Couldn't link backup file: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun backupToLinkedFileNow() = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.backupToLinkedFile() }
            .onSuccess { res -> _messages.emit("Backed up ${res.itemCount} items to ${res.fileName}") }
            .onFailure { e -> _messages.emit("Backup failed: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun restoreFromLinkedFile() = viewModelScope.launch {
        _localBackupBusy.value = true
        runCatching { syncManager.restoreFromLinkedFile() }
            .onSuccess { s -> _messages.emit("Restored: ${s.added} added, ${s.updated} updated") }
            .onFailure { e -> _messages.emit("Restore failed: ${e.message}") }
        _localBackupBusy.value = false
    }

    fun setAutoLocalBackup(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoLocalBackup(enabled)
        if (!enabled) syncScheduler.cancelLocalBackup()
    }

    fun unlinkLocalBackupFile() = viewModelScope.launch {
        syncScheduler.cancelLocalBackup()
        syncManager.unlinkLocalBackupFile()
        _messages.emit("Device backup file unlinked")
    }
}

private class PersistableCreateDocument(mimeType: String) : ActivityResultContracts.CreateDocument(mimeType) {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
}

private class PersistableOpenDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
}

private val currencyChoices = listOf("£", "$", "€", "¥", "A$", "C$")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val prefs by vm.settings.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val localBackupBusy by vm.localBackupBusy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            vm.onAuthIntentResult(res.data)
        }
    }

    val launchConsent: (PendingIntent) -> Unit = { pi ->
        consentLauncher.launch(IntentSenderRequest.Builder(pi).build())
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportBackup)
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importBackup)
    }

    val createLinkedBackupLauncher = rememberLauncherForActivityResult(PersistableCreateDocument("application/json")) { uri ->
        uri?.let(vm::createAndLinkBackupFile)
    }

    val linkExistingBackupLauncher = rememberLauncherForActivityResult(PersistableOpenDocument()) { uri ->
        uri?.let(vm::linkExistingBackupFile)
    }

    var tmdbInput by remember(prefs.tmdbApiKey) { mutableStateOf(prefs.tmdbApiKey) }
    var omdbInput by remember(prefs.omdbApiKey) { mutableStateOf(prefs.omdbApiKey) }
    var ebayIdInput by remember(prefs.ebayClientId) { mutableStateOf(prefs.ebayClientId) }
    var ebaySecretInput by remember(prefs.ebayClientSecret) { mutableStateOf(prefs.ebayClientSecret) }
    var showTmdb by remember { mutableStateOf(false) }
    var showOmdb by remember { mutableStateOf(false) }
    var showEbaySecret by remember { mutableStateOf(false) }
    var showEbayGuide by remember { mutableStateOf(false) }
    var showDriveGuide by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. API Keys
            SettingsSectionCard("API Keys") {
                Text(
                    "TMDB powers movie/TV metadata, posters, seasons, and cast. OMDb adds IMDb, Rotten Tomatoes, and Metacritic ratings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = tmdbInput,
                        onValueChange = { tmdbInput = it },
                        label = { Text("TMDB API key or v4 token") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                        visualTransformation = if (showTmdb) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showTmdb = !showTmdb }) {
                                Icon(if (showTmdb) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.saveTmdbKey(tmdbInput) },
                        enabled = tmdbInput.trim() != prefs.tmdbApiKey,
                    ) { Text("Save") }
                }
                Text(
                    "Free key: themoviedb.org → Settings → API",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = omdbInput,
                        onValueChange = { omdbInput = it },
                        label = { Text("OMDb API key") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                        visualTransformation = if (showOmdb) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showOmdb = !showOmdb }) {
                                Icon(if (showOmdb) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.saveOmdbKey(omdbInput) },
                        enabled = omdbInput.trim() != prefs.omdbApiKey,
                    ) { Text("Save") }
                }
                Text(
                    "Free key (1,000 req/day): omdbapi.com/apikey.aspx",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 2. eBay Second-Hand Pricing
            SettingsSectionCard("eBay Second-Hand Pricing") {
                Text(
                    "Fetch live second-hand Blu-ray / DVD market values and build price-history graphs via the eBay Browse API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = ebayIdInput,
                    onValueChange = { ebayIdInput = it },
                    label = { Text("eBay Client ID (App ID)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ebaySecretInput,
                    onValueChange = { ebaySecretInput = it },
                    label = { Text("eBay Client Secret (Cert ID)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                    visualTransformation = if (showEbaySecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showEbaySecret = !showEbaySecret }) {
                            Icon(if (showEbaySecret) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.saveEbayCredentials(ebayIdInput, ebaySecretInput) },
                        enabled = ebayIdInput.trim() != prefs.ebayClientId || ebaySecretInput.trim() != prefs.ebayClientSecret,
                        modifier = Modifier.weight(1f),
                    ) { Text("Save keys") }
                    OutlinedButton(
                        onClick = { vm.saveAndTestEbayCredentials(ebayIdInput, ebaySecretInput) },
                        enabled = ebayIdInput.isNotBlank() && ebaySecretInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) { Text("Test connection") }
                }

                if (prefs.hasEbayKeys && prefs.isEbaySandbox) {
                    Text(
                        "Sandbox (SBX) keys detected — connects to eBay's test environment, which has no real second-hand Blu-ray listings. Switch to Production (PRD) keys from developer.ebay.com for live prices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }

                Text("eBay marketplace", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EbayMarketplace.entries.forEach { mp ->
                        FilterChip(
                            selected = prefs.ebayMarketplace == mp,
                            onClick = { vm.setEbayMarketplace(mp) },
                            label = { Text(mp.label) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-track prices weekly", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Refresh owned items once a week on Wi-Fi/network", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = prefs.autoRefreshPrices,
                        onCheckedChange = vm::setAutoRefreshPrices,
                        enabled = prefs.hasEbayKeys,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEbayGuide = !showEbayGuide }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("eBay Developer setup instructions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Icon(if (showEbayGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
                }
                AnimatedVisibility(visible = showEbayGuide) {
                    Text(
                        "1. Sign in at developer.ebay.com and register an Application.\n" +
                            "2. Under Application Keys → Production, copy your App ID (Client ID) and Cert ID (Client Secret).\n" +
                            "3. Paste them above and tap Test connection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3. Cloud Sync (Google Drive)
            SettingsSectionCard("Cloud Sync (Google Drive)") {
                val syncing = syncState is SyncState.Running
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        if (prefs.driveAccountEmail != null) Icons.Default.CloudDone else Icons.Default.CloudOff,
                        null,
                        tint = if (prefs.driveAccountEmail != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            prefs.driveAccountEmail ?: "Not connected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val statusSub = when (val s = syncState) {
                            is SyncState.Running -> "Syncing…"
                            is SyncState.Success -> "Last sync: ${Fmt.dateTime(s.at)}"
                            is SyncState.Error -> "Error: ${s.message}"
                            SyncState.Idle -> if (prefs.lastSyncAt > 0) "Last sync: ${Fmt.dateTime(prefs.lastSyncAt)}" else "Stores collection.json in private appDataFolder"
                        }
                        Text(statusSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (prefs.driveAccountEmail == null) {
                    Button(
                        onClick = { vm.connectDrive(launchConsent) },
                        enabled = !syncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect Google Drive")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { vm.syncNow(launchConsent) },
                            enabled = !syncing,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (syncing) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Sync, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync now")
                            }
                        }
                        OutlinedButton(onClick = vm::disconnectDrive, enabled = !syncing) {
                            Text("Disconnect")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-sync", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Sync after edits and every 6 hours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.autoSync, onCheckedChange = vm::setAutoSync)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDriveGuide = !showDriveGuide }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Google Cloud setup instructions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Icon(if (showDriveGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
                }
                AnimatedVisibility(visible = showDriveGuide) {
                    Text(
                        "1. Create a Google Cloud project and enable the Google Drive API.\n" +
                            "2. Configure the OAuth consent screen with the drive.appdata scope.\n" +
                            "3. Create an Android OAuth 2.0 Client ID for package com.collector.app and your keystore SHA-1.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 4. Device Backup (Local File) & Portable Export
            SettingsSectionCard("Device Backup (Local File)") {
                Text(
                    "Keep a portable JSON backup file right on your phone (saved without API keys). You can save a one-tap copy to Downloads or link a file for automatic offline backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FilledTonalButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            vm.saveCopyToDownloads()
                        } else {
                            exportLauncher.launch(LocalBackupFiles.datedFileName(includeTime = true))
                        }
                    },
                    enabled = !localBackupBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (localBackupBusy) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            "Save backup to Downloads"
                        } else {
                            "Save backup copy on device"
                        },
                    )
                }

                if (!prefs.hasLocalBackupFile) {
                    if (prefs.lastLocalBackupAt > 0) {
                        Text(
                            "Last local copy saved: ${Fmt.dateTime(prefs.lastLocalBackupAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("Auto-backup file (optional)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { createLinkedBackupLauncher.launch("collector-backup.json") },
                            enabled = !localBackupBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Save, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create file", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { linkExistingBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            enabled = !localBackupBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.FolderOpen, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Link existing", maxLines = 1)
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Default.Description,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        prefs.localBackupName ?: "collector-backup.json",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        if (prefs.lastLocalBackupAt > 0) {
                                            "Last backup: ${Fmt.dateTime(prefs.lastLocalBackupAt)}"
                                        } else {
                                            "Linked device backup ready"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Button(
                                    onClick = vm::backupToLinkedFileNow,
                                    enabled = !localBackupBusy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Back up now", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = vm::restoreFromLinkedFile,
                                    enabled = !localBackupBusy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Restore", maxLines = 1)
                                }
                                TextButton(
                                    onClick = vm::unlinkLocalBackupFile,
                                    enabled = !localBackupBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    Text("Unlink")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-backup on changes", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Automatically updates your device file after edits (works offline)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = prefs.autoLocalBackup, onCheckedChange = vm::setAutoLocalBackup)
                    }
                }

                HorizontalDivider()

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch(LocalBackupFiles.datedFileName()) },
                        enabled = !localBackupBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Upload, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        enabled = !localBackupBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
            }

            // 4. Appearance & Preferences
            SettingsSectionCard("Appearance & Preferences") {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                        .forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = prefs.themeMode == mode,
                                onClick = { vm.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, 3),
                            ) { Text(label) }
                        }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Dynamic colour", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Match wallpaper colours (Material You on Android 12+)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = prefs.dynamicColor, onCheckedChange = vm::setDynamicColor)
                }

                Text("Currency", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    currencyChoices.forEach { cur ->
                        FilterChip(
                            selected = prefs.currency == cur,
                            onClick = { vm.setCurrency(cur) },
                            label = { Text(cur) },
                        )
                    }
                }
            }

            // 6. About
            SettingsSectionCard("About") {
                Text(
                    "Collector v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Your API keys are stored only on this device, encrypted with AES-256-GCM via Android Keystore, and are never included in cloud sync or local JSON backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
