package com.cinedisc.app.ui.settings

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cinedisc.app.BuildConfig
import com.cinedisc.app.data.repository.PricingRepository
import com.cinedisc.app.data.settings.AppSettings
import com.cinedisc.app.data.settings.EbayMarketplace
import com.cinedisc.app.data.settings.SettingsRepository
import com.cinedisc.app.data.settings.ThemeMode
import com.cinedisc.app.data.sync.GoogleDriveSyncProvider
import com.cinedisc.app.data.sync.LocalBackupFiles
import com.cinedisc.app.data.sync.PriceRefreshScheduler
import com.cinedisc.app.data.sync.SyncManager
import com.cinedisc.app.data.sync.SyncScheduler
import com.cinedisc.app.data.sync.SyncState
import com.cinedisc.app.ui.components.Fmt
import com.cinedisc.app.ui.components.cinediscCardBorder
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.LocalCinediscColors
import com.cinedisc.app.ui.theme.rememberWindowWidthTier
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
    val semantic = LocalCinediscColors.current
    val widthTier = rememberWindowWidthTier()
    val screenMargin = CinediscSpacing.screenMargin(widthTier)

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

    var userToggledApiEditor by remember { mutableStateOf(false) }
    var expandApiEditor by remember { mutableStateOf(!prefs.hasTmdbKey) }
    LaunchedEffect(prefs.hasTmdbKey) {
        if (!userToggledApiEditor) expandApiEditor = !prefs.hasTmdbKey
    }

    val ebayNeedsAttention = !prefs.hasEbayKeys || prefs.isEbaySandbox
    var userToggledEbayEditor by remember { mutableStateOf(false) }
    var expandEbayEditor by remember { mutableStateOf(ebayNeedsAttention) }
    LaunchedEffect(ebayNeedsAttention) {
        if (!userToggledEbayEditor) expandEbayEditor = ebayNeedsAttention
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = screenMargin, vertical = CinediscSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
            ) {
                // 1. Appearance & Preferences
                SettingsSectionCard(title = "Appearance & Preferences") {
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
                        Column(Modifier.weight(1f).padding(end = CinediscSpacing.md)) {
                            Text("Dynamic colour", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Match wallpaper colours (Material You on Android 12+)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = prefs.dynamicColor, onCheckedChange = vm::setDynamicColor)
                    }

                    Text("Currency", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                        currencyChoices.forEach { cur ->
                            FilterChip(
                                selected = prefs.currency == cur,
                                onClick = { vm.setCurrency(cur) },
                                label = { Text(cur) },
                            )
                        }
                    }
                }

                // 2. API Keys (TMDB & OMDb)
                SettingsSectionCard(
                    title = "API Keys",
                    trailing = {
                        StatusPill(
                            text = if (prefs.hasTmdbKey) "Configured" else "Not set",
                            containerColor = if (prefs.hasTmdbKey) semantic.positiveContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (prefs.hasTmdbKey) semantic.onPositiveContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        "TMDB powers movie/TV metadata, posters, seasons, and cast. OMDb adds IMDb, Rotten Tomatoes, and Metacritic ratings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                    ) {
                        StatusPill(
                            text = if (prefs.hasTmdbKey) "TMDB · Configured" else "TMDB · Not set",
                            containerColor = if (prefs.hasTmdbKey) semantic.positiveContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (prefs.hasTmdbKey) semantic.onPositiveContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusPill(
                            text = if (prefs.omdbApiKey.isNotBlank()) "OMDb · Configured" else "OMDb · Not set",
                            containerColor = if (prefs.omdbApiKey.isNotBlank()) semantic.positiveContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (prefs.omdbApiKey.isNotBlank()) semantic.onPositiveContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ExpandableRow(
                        label = if (expandApiEditor) "Hide API key editor" else "Edit API keys",
                        expanded = expandApiEditor,
                        onClick = {
                            userToggledApiEditor = true
                            expandApiEditor = !expandApiEditor
                        },
                    )

                    AnimatedVisibility(visible = expandApiEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
                            Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = tmdbInput,
                                        onValueChange = { tmdbInput = it },
                                        label = { Text("TMDB API key or v4 token") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            autoCorrectEnabled = false,
                                            keyboardType = KeyboardType.Password,
                                        ),
                                        visualTransformation = if (showTmdb) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showTmdb = !showTmdb }) {
                                                Icon(if (showTmdb) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            userToggledApiEditor = true
                                            vm.saveTmdbKey(tmdbInput)
                                        },
                                        enabled = tmdbInput.trim() != prefs.tmdbApiKey,
                                    ) { Text("Save") }
                                }
                                Text(
                                    "Free key: themoviedb.org → Settings → API",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = omdbInput,
                                        onValueChange = { omdbInput = it },
                                        label = { Text("OMDb API key") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            autoCorrectEnabled = false,
                                            keyboardType = KeyboardType.Password,
                                        ),
                                        visualTransformation = if (showOmdb) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showOmdb = !showOmdb }) {
                                                Icon(if (showOmdb) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            userToggledApiEditor = true
                                            vm.saveOmdbKey(omdbInput)
                                        },
                                        enabled = omdbInput.trim() != prefs.omdbApiKey,
                                    ) { Text("Save") }
                                }
                                Text(
                                    "Free key (1,000 req/day): omdbapi.com/apikey.aspx",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // 3. eBay Second-Hand Pricing
                val (ebayPillText, ebayPillBg, ebayPillFg) = when {
                    !prefs.hasEbayKeys -> Triple(
                        "Not set",
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    prefs.isEbaySandbox -> Triple(
                        "Sandbox",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    else -> Triple(
                        "Production",
                        semantic.positiveContainer,
                        semantic.onPositiveContainer,
                    )
                }

                SettingsSectionCard(
                    title = "eBay Second-Hand Pricing",
                    trailing = {
                        StatusPill(
                            text = ebayPillText,
                            containerColor = ebayPillBg,
                            contentColor = ebayPillFg,
                        )
                    },
                ) {
                    Text(
                        "Fetch live second-hand Blu-ray / DVD market values and build price-history graphs via the eBay Browse API.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (prefs.hasEbayKeys && prefs.isEbaySandbox) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Sandbox (SBX) keys detected — connects to eBay's test environment, which has no real second-hand Blu-ray listings. Switch to Production (PRD) keys from developer.ebay.com for live prices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(CinediscSpacing.md),
                            )
                        }
                    }

                    ExpandableRow(
                        label = if (expandEbayEditor) "Hide eBay credentials" else "Edit eBay credentials",
                        expanded = expandEbayEditor,
                        onClick = {
                            userToggledEbayEditor = true
                            expandEbayEditor = !expandEbayEditor
                        },
                    )

                    AnimatedVisibility(visible = expandEbayEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
                            OutlinedTextField(
                                value = ebayIdInput,
                                onValueChange = { ebayIdInput = it },
                                label = { Text("eBay Client ID (App ID)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Ascii,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ebaySecretInput,
                                onValueChange = { ebaySecretInput = it },
                                label = { Text("eBay Client Secret (Cert ID)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Password,
                                ),
                                visualTransformation = if (showEbaySecret) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showEbaySecret = !showEbaySecret }) {
                                        Icon(if (showEbaySecret) Icons.Default.VisibilityOff else Icons.Default.Visibility, null)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Button(
                                    onClick = {
                                        userToggledEbayEditor = true
                                        vm.saveEbayCredentials(ebayIdInput, ebaySecretInput)
                                    },
                                    enabled = ebayIdInput.trim() != prefs.ebayClientId || ebaySecretInput.trim() != prefs.ebayClientSecret,
                                    modifier = Modifier.weight(1f),
                                ) { Text("Save keys") }
                                OutlinedButton(
                                    onClick = {
                                        userToggledEbayEditor = true
                                        vm.saveAndTestEbayCredentials(ebayIdInput, ebaySecretInput)
                                    },
                                    enabled = ebayIdInput.isNotBlank() && ebaySecretInput.isNotBlank(),
                                    modifier = Modifier.weight(1f),
                                ) { Text("Test connection") }
                            }
                        }
                    }

                    Text("eBay marketplace", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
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
                        Column(Modifier.weight(1f).padding(end = CinediscSpacing.md)) {
                            Text("Auto-track prices weekly", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Refresh owned items once a week on Wi-Fi/network",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.autoRefreshPrices,
                            onCheckedChange = vm::setAutoRefreshPrices,
                            enabled = prefs.hasEbayKeys,
                        )
                    }

                    ExpandableRow(
                        label = "eBay Developer setup instructions",
                        expanded = showEbayGuide,
                        onClick = { showEbayGuide = !showEbayGuide },
                    )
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

                // 4. Cloud Sync (Google Drive)
                SettingsSectionCard(title = "Cloud Sync (Google Drive)") {
                    val syncing = syncState is SyncState.Running
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = { vm.syncNow(launchConsent) },
                                enabled = !syncing,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (syncing) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Sync, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(CinediscSpacing.optical))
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
                            Column(Modifier.weight(1f).padding(end = CinediscSpacing.md)) {
                                Text("Auto-sync", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "Sync after edits and every 6 hours",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = prefs.autoSync, onCheckedChange = vm::setAutoSync)
                        }
                    }

                    ExpandableRow(
                        label = "Google Cloud setup instructions",
                        expanded = showDriveGuide,
                        onClick = { showDriveGuide = !showDriveGuide },
                    )
                    AnimatedVisibility(visible = showDriveGuide) {
                        Text(
                            "1. Create a Google Cloud project and enable the Google Drive API.\n" +
                                "2. Configure the OAuth consent screen with the drive.appdata scope.\n" +
                                "3. Create an Android OAuth 2.0 Client ID for package com.cinedisc.app and your keystore SHA-1.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 5. Device Backup (Local File) & Portable Export
                SettingsSectionCard(title = "Device Backup (Local File)") {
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
                            Spacer(Modifier.width(CinediscSpacing.sm))
                        } else {
                            Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(CinediscSpacing.sm))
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = { createLinkedBackupLauncher.launch("cinedisc-backup.json") },
                                enabled = !localBackupBusy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Save, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(CinediscSpacing.xs))
                                Text("Create file", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { linkExistingBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                enabled = !localBackupBusy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.FolderOpen, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(CinediscSpacing.xs))
                                Text("Link existing", maxLines = 1)
                            }
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(CinediscSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                                ) {
                                    Icon(
                                        Icons.Default.Description,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            prefs.localBackupName ?: "cinedisc-backup.json",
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
                                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Button(
                                        onClick = vm::backupToLinkedFileNow,
                                        enabled = !localBackupBusy,
                                        contentPadding = PaddingValues(horizontal = CinediscSpacing.md, vertical = CinediscSpacing.optical),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Back up now", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = vm::restoreFromLinkedFile,
                                        enabled = !localBackupBusy,
                                        contentPadding = PaddingValues(horizontal = CinediscSpacing.md, vertical = CinediscSpacing.optical),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Restore", maxLines = 1)
                                    }
                                    TextButton(
                                        onClick = vm::unlinkLocalBackupFile,
                                        enabled = !localBackupBusy,
                                        contentPadding = PaddingValues(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.optical),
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
                            Column(Modifier.weight(1f).padding(end = CinediscSpacing.md)) {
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

                    Spacer(Modifier.height(CinediscSpacing.xs))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch(LocalBackupFiles.datedFileName()) },
                            enabled = !localBackupBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Upload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(CinediscSpacing.optical))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            enabled = !localBackupBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(CinediscSpacing.optical))
                            Text("Import JSON")
                        }
                    }
                }

                // 6. About
                SettingsSectionCard(title = "About") {
                    Text(
                        "Cinedisc v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Your API keys are stored only on this device, encrypted with AES-256-GCM via Android Keystore, and are never included in cloud sync or local JSON backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(CinediscSpacing.md))
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = cinediscCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(CinediscSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
        )
    }
}

@Composable
private fun ExpandableRow(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CinediscSpacing.xxxl)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = CinediscSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
