package com.collector.app.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.repository.PricingRepository
import com.collector.app.data.repository.SearchHit
import com.collector.app.data.repository.TitleRepository
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.domain.BarcodeLookup
import com.collector.app.domain.PriceEstimate
import com.collector.app.domain.ScanOutcome
import com.collector.app.domain.TitleCleaner
import com.collector.app.domain.formatSeasons
import com.collector.app.ui.components.EmptyState
import com.collector.app.ui.components.Fmt
import com.collector.app.ui.components.FormatBadge
import com.collector.app.ui.components.PosterImage
import com.collector.app.ui.navigation.ItemPrefill
import com.collector.app.ui.navigation.Routes
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject

data class ScanUiState(
    val busy: Boolean = false,
    val preparing: Boolean = false,
    val outcome: ScanOutcome? = null,
    val selectedCandidate: SearchHit? = null,
    val otherCopiesForSelected: List<CollectionItemEntity> = emptyList(),
    val priceLoading: Boolean = false,
    val priceEstimate: PriceEstimate? = null,
    val priceCurrencySymbol: String = "£",
    val error: String? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val lookup: BarcodeLookup,
    private val titles: TitleRepository,
    private val collection: CollectionRepository,
    private val pricing: PricingRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    fun onBarcodeDetected(raw: String) {
        val code = BarcodeLookup.normalize(raw)
        val cur = _state.value
        if (cur.busy || cur.preparing) return
        if (cur.outcome?.barcode == code) return
        resolveNow(code)
    }

    private fun resolveNow(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, priceEstimate = null, priceLoading = false) }
            val result = lookup.resolve(code)
            val identified = result as? ScanOutcome.Identified
            val defaultHit = identified?.let { id ->
                id.candidates.firstOrNull { it.key == id.confirmedKey } ?: id.candidates.firstOrNull()
            }
            _state.update {
                it.copy(
                    busy = false,
                    outcome = result,
                    selectedCandidate = defaultHit,
                    otherCopiesForSelected = identified?.otherCopies.orEmpty(),
                )
            }
            fetchPriceForOutcome(result, defaultHit)
        }
    }

    private fun fetchPriceForOutcome(outcome: ScanOutcome, hit: SearchHit?) {
        viewModelScope.launch {
            val prefs = settings.current()
            if (!prefs.hasEbayKeys) return@launch
            val symbol = prefs.ebayMarketplace.symbol
            _state.update { it.copy(priceLoading = true, priceEstimate = null, priceCurrencySymbol = symbol) }

            when (outcome) {
                is ScanOutcome.AlreadyCollected -> {
                    val first = outcome.matches.firstOrNull()
                    if (first != null) {
                        val (title, item) = first
                        val est = if (item.status == ItemStatus.OWNED) {
                            pricing.refreshItemPrice(item, title).getOrNull()?.let { p ->
                                PriceEstimate(p.medianPrice, p.lowPrice, p.highPrice, p.sampleCount, p.currency)
                            }
                        } else {
                            pricing.estimateBarcodeOrTitle(
                                barcode = outcome.barcode,
                                title = title?.title,
                                format = item.format,
                                year = title?.year,
                                edition = item.edition,
                                isTvOrBoxSet = title?.mediaType == MediaType.TV || item.completeSeries,
                            ).getOrNull()
                        }
                        _state.update { it.copy(priceLoading = false, priceEstimate = est) }
                    } else {
                        _state.update { it.copy(priceLoading = false) }
                    }
                }
                is ScanOutcome.Identified -> {
                    val est = pricing.estimateBarcodeOrTitle(
                        barcode = outcome.barcode,
                        title = hit?.title ?: outcome.parsed?.query,
                        format = outcome.parsed?.format,
                        year = hit?.year ?: outcome.parsed?.year,
                        edition = outcome.parsed?.edition,
                        isTvOrBoxSet = hit?.mediaType == MediaType.TV || outcome.parsed?.looksLikeTv == true,
                    ).getOrNull()
                    _state.update { it.copy(priceLoading = false, priceEstimate = est) }
                }
                is ScanOutcome.Unknown -> _state.update { it.copy(priceLoading = false) }
            }
        }
    }

    fun selectCandidate(hit: SearchHit) {
        _state.update { it.copy(selectedCandidate = hit) }
        viewModelScope.launch {
            val copies = collection.forTitle(hit.key)
            _state.update { it.copy(otherCopiesForSelected = copies) }
        }
        (_state.value.outcome as? ScanOutcome.Identified)?.let { id ->
            fetchPriceForOutcome(id, hit)
        }
    }

    fun dismissOutcome() {
        _state.update {
            it.copy(
                outcome = null,
                selectedCandidate = null,
                otherCopiesForSelected = emptyList(),
                priceLoading = false,
                priceEstimate = null,
                error = null,
            )
        }
    }

    fun markWishlistItemOwned(itemId: String) {
        val code = _state.value.outcome?.barcode ?: return
        viewModelScope.launch {
            collection.markOwned(itemId)
            resolveNow(code)
        }
    }

    fun prepareAdd(
        hit: SearchHit,
        barcode: String,
        rawTitle: String?,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(preparing = true, error = null) }
            runCatching {
                titles.ensure(hit.mediaType, hit.tmdbId)
                lookup.confirm(barcode, rawTitle, hit.key)
            }.onSuccess {
                _state.update { it.copy(preparing = false) }
                onReady(hit.key)
            }.onFailure { e ->
                _state.update { it.copy(preparing = false, error = e.message ?: "Failed to load title") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    nav: NavHostController,
    vm: ScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan Barcode") },
                actions = {
                    if (hasPermission && cameraRef?.cameraInfo?.hasFlashUnit() == true) {
                        IconButton(onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            cameraRef?.cameraControl?.enableTorch(next)
                        }) {
                            Icon(
                                if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = "Toggle flash",
                            )
                        }
                    }
                    TextButton(onClick = { showManualDialog = true }) {
                        Icon(Icons.Default.Keyboard, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Type code")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (hasPermission) {
                CameraPreviewWithScanner(
                    onBarcode = vm::onBarcodeDetected,
                    onCameraReady = { cameraRef = it },
                )
                ScannerReticleOverlay()

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.busy) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Looking up barcode…", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Icon(Icons.Default.QrCodeScanner, null, Modifier.size(18.dp))
                            Text("Point camera at a DVD or Blu-ray barcode", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            icon = Icons.Default.QrCodeScanner,
                            title = "Camera permission needed",
                            message = "Allow camera access to scan UPC/EAN barcodes, or enter a barcode manually.",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Grant camera")
                            }
                            OutlinedButton(onClick = { showManualDialog = true }) {
                                Text("Type barcode")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualBarcodeDialog(
            onDismiss = { showManualDialog = false },
            onSubmit = { code ->
                showManualDialog = false
                vm.onBarcodeDetected(code)
            },
        )
    }

    val outcome = state.outcome
    if (outcome != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = vm::dismissOutcome,
            sheetState = sheetState,
        ) {
            ScanOutcomeSheet(
                outcome = outcome,
                selectedCandidate = state.selectedCandidate,
                otherCopies = state.otherCopiesForSelected,
                priceLoading = state.priceLoading,
                priceEstimate = state.priceEstimate,
                priceCurrencySymbol = state.priceCurrencySymbol,
                preparing = state.preparing,
                error = state.error,
                onSelectCandidate = vm::selectCandidate,
                onOpenTitle = { key ->
                    vm.dismissOutcome()
                    nav.navigate(Routes.title(key))
                },
                onMarkWishlistOwned = vm::markWishlistItemOwned,
                onAddAnotherCopy = { key, barcode ->
                    vm.dismissOutcome()
                    nav.navigate(Routes.newItem(key, ItemStatus.OWNED, ItemPrefill(barcode = barcode)))
                },
                onAdd = { hit, status, parsed ->
                    vm.prepareAdd(hit, outcome.barcode, (outcome as? ScanOutcome.Identified)?.rawTitle) { key ->
                        val prefill = prefillFromParsed(outcome.barcode, parsed)
                        vm.dismissOutcome()
                        nav.navigate(Routes.newItem(key, status, prefill))
                    }
                },
                onSearchManually = { query, prefill ->
                    vm.dismissOutcome()
                    nav.navigate(Routes.search(query = query, barcode = prefill.barcode, prefill = prefill))
                },
                onScanNext = vm::dismissOutcome,
            )
        }
    }
}

@Composable
private fun CameraPreviewWithScanner(
    onBarcode: (String) -> Unit,
    onCameraReady: (Camera) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_EAN_13,
                    Barcode.FORMAT_EAN_8,
                    Barcode.FORMAT_UPC_A,
                    Barcode.FORMAT_UPC_E,
                )
                .build(),
        )
    }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { imageAnalysis ->
                    imageAnalysis.setAnalyzer(executor) { proxy ->
                        analyzeBarcodeFrame(proxy, scanner, onBarcode)
                    }
                }
            runCatching {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                onCameraReady(cam)
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            if (future.isDone) runCatching { future.get().unbindAll() }
            scanner.close()
            executor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun analyzeBarcodeFrame(
    proxy: ImageProxy,
    scanner: BarcodeScanner,
    onBarcode: (String) -> Unit,
) {
    val mediaImage = proxy.image
    if (mediaImage == null) {
        proxy.close()
        return
    }
    val input = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
    scanner.process(input)
        .addOnSuccessListener { codes ->
            val value = codes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
            if (value != null) onBarcode(value)
        }
        .addOnCompleteListener { proxy.close() }
}

@Composable
private fun ScannerReticleOverlay() {
    val borderColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.fillMaxSize()) {
        val boxW = size.width * 0.74f
        val boxH = boxW * 0.54f
        val left = (size.width - boxW) / 2f
        val top = (size.height - boxH) / 2f
        drawRect(Color.Black.copy(alpha = 0.45f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(24f, 24f),
            blendMode = BlendMode.Clear,
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 5f),
        )
    }
}

@Composable
private fun ManualBarcodeDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter barcode") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit) },
                label = { Text("UPC / EAN digits") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(code) }, enabled = code.length >= 6) { Text("Look up") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanOutcomeSheet(
    outcome: ScanOutcome,
    selectedCandidate: SearchHit?,
    otherCopies: List<CollectionItemEntity>,
    priceLoading: Boolean,
    priceEstimate: PriceEstimate?,
    priceCurrencySymbol: String,
    preparing: Boolean,
    error: String?,
    onSelectCandidate: (SearchHit) -> Unit,
    onOpenTitle: (String) -> Unit,
    onMarkWishlistOwned: (String) -> Unit,
    onAddAnotherCopy: (String, String) -> Unit,
    onAdd: (SearchHit, ItemStatus, TitleCleaner.Parsed?) -> Unit,
    onSearchManually: (String?, ItemPrefill) -> Unit,
    onScanNext: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (outcome) {
            is ScanOutcome.AlreadyCollected -> {
                val hasOwned = outcome.matches.any { it.second.status == ItemStatus.OWNED }
                Surface(
                    color = if (hasOwned) Color(0xFF1B5E20).copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (hasOwned) Icons.Default.CheckCircle else Icons.Default.FavoriteBorder,
                            null,
                            tint = if (hasOwned) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Column {
                            Text(
                                if (hasOwned) "You already own this!" else "On your Wishlist",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Barcode ${outcome.barcode}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                outcome.matches.forEach { (title, item) ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                PosterImage(
                                    path = title?.posterPath,
                                    contentDescription = title?.title,
                                    mediaType = title?.mediaType ?: MediaType.MOVIE,
                                    size = "w185",
                                    modifier = Modifier.width(56.dp),
                                    corner = 6.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        title?.title ?: item.titleKey,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        FormatBadge(item.format)
                                        item.edition?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    val seasonStr = formatSeasons(item.seasonNumbers, item.completeSeries)
                                    if (seasonStr.isNotBlank()) {
                                        Text(seasonStr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    item.location?.let {
                                        Text("Shelf: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onOpenTitle(item.titleKey) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Open details")
                                }
                                if (item.status == ItemStatus.WISHLIST) {
                                    Button(
                                        onClick = { onMarkWishlistOwned(item.id) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.Check, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("I bought it")
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onAddAnotherCopy(item.titleKey, outcome.barcode) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Add copy")
                                    }
                                }
                            }
                        }
                    }
                }
                ScanPriceEstimateBanner(priceLoading, priceEstimate, priceCurrencySymbol)
                TextButton(onClick = onScanNext, modifier = Modifier.align(Alignment.End)) {
                    Text("Scan another")
                }
            }

            is ScanOutcome.Identified -> {
                Text("Barcode ${outcome.barcode}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                outcome.rawTitle?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }

                outcome.parsed?.let { p ->
                    val tags = buildList {
                        p.format?.let { add(it.label) }
                        p.edition?.let { add(it) }
                        formatSeasons(p.seasons, p.completeSeries).takeIf { it.isNotBlank() }?.let { add(it) }
                        p.region?.let { add("Region $it") }
                    }
                    if (tags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            tags.forEach { t ->
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(t, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }

                if (otherCopies.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Info, null, Modifier.size(18.dp))
                            val owned = otherCopies.count { it.status == ItemStatus.OWNED }
                            val wish = otherCopies.count { it.status == ItemStatus.WISHLIST }
                            Text(
                                buildString {
                                    append("You already have ")
                                    if (owned > 0) append("$owned owned copy/copies")
                                    if (owned > 0 && wish > 0) append(" and ")
                                    if (wish > 0) append("$wish on your wishlist")
                                    append(" under another barcode.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                ScanPriceEstimateBanner(priceLoading, priceEstimate, priceCurrencySymbol)

                if (outcome.candidates.isEmpty()) {
                    Text(
                        "No TMDB match found automatically (check your TMDB API key in Settings or search manually).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("Select matching title:", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(minOf(outcome.candidates.size * 84, 240).dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(outcome.candidates, key = { it.key }) { hit ->
                            val isSelected = selectedCandidate?.key == hit.key
                            Card(
                                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCandidate(hit) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = isSelected, onClick = { onSelectCandidate(hit) })
                                    PosterImage(
                                        path = hit.posterPath,
                                        contentDescription = hit.title,
                                        mediaType = hit.mediaType,
                                        size = "w185",
                                        modifier = Modifier.width(42.dp),
                                        corner = 4.dp,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(hit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(hit.year?.toString(), if (hit.mediaType == MediaType.TV) "TV" else "Movie").joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (selectedCandidate != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onAdd(selectedCandidate, ItemStatus.OWNED, outcome.parsed) },
                            enabled = !preparing,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (preparing) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add to Library")
                            }
                        }
                        FilledTonalButton(
                            onClick = { onAdd(selectedCandidate, ItemStatus.WISHLIST, outcome.parsed) },
                            enabled = !preparing,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.FavoriteBorder, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Wishlist")
                        }
                    }
                }

                OutlinedButton(
                    onClick = { onSearchManually(outcome.parsed?.query, prefillFromParsed(outcome.barcode, outcome.parsed)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (outcome.candidates.isEmpty()) "Search TMDB manually" else "Wrong match? Search manually")
                }
            }

            is ScanOutcome.Unknown -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    Column {
                        Text("Barcode not recognized", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Code: ${outcome.barcode}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text(outcome.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onSearchManually(null, ItemPrefill(barcode = outcome.barcode)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Search TMDB manually")
                    }
                    OutlinedButton(onClick = onScanNext) {
                        Text("Dismiss")
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanPriceEstimateBanner(
    loading: Boolean,
    estimate: PriceEstimate?,
    currencySymbol: String,
) {
    if (!loading && estimate == null) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Checking used eBay market value…", style = MaterialTheme.typography.bodySmall)
            } else if (estimate != null) {
                Column {
                    Text(
                        "Est. eBay used value: ${Fmt.money(estimate.median, currencySymbol)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Range ${Fmt.money(estimate.low, currencySymbol)}–${Fmt.money(estimate.high, currencySymbol)} · ${estimate.sampleCount} used listings",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun prefillFromParsed(barcode: String, parsed: TitleCleaner.Parsed?) = ItemPrefill(
    barcode = barcode,
    format = parsed?.format?.name,
    edition = parsed?.edition,
    seasons = parsed?.seasons?.joinToString(","),
    complete = parsed?.completeSeries ?: false,
    region = parsed?.region,
)
