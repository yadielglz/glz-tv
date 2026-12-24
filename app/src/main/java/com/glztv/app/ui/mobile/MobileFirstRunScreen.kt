package com.glztv.app.ui.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.glztv.app.BuildConfig
import com.glztv.app.R
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MobileSetupStep(val number: Int) {
    Welcome(1),
    Activate(2),
    Sync(3)
}

/**
 * Portrait-first Mobile Onboarding & GLZ Hub Activation flow (v1.48.5.35M).
 *
 * Designed specifically for touch phones in portrait orientation:
 * - Single-column scrollable body with pinned full-width bottom actions (never cramped)
 * - Step 1: Welcome & English/Español language selection
 * - Step 2: Large uncramped Activation Code with one-tap "Open GLZ Hub to Activate",
 *   one-tap "Copy Code", instant "Check Activation" + automatic resume polling, and
 *   optional expandable QR code for pairing from another device
 * - Step 3: Live lineup/EPG/movie/radio download progress & Start Watching CTA
 */
@Composable
fun MobileFirstRunScreen(
    appLanguage: String,
    isAlreadyEnrolled: Boolean,
    onLanguageSelected: (String) -> Unit,
    onBeginEnrollment: suspend () -> String,
    onPollEnrollment: suspend () -> Boolean,
    onInitialSync: suspend ((Int, String) -> Unit) -> String,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    initialAppType: String = if (BuildConfig.IS_MOBILE) "mobile" else "tv",
    onAppTypeSelected: (String) -> Unit = {},
    onSwitchApp: suspend () -> String = { "" }
) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val scope = rememberCoroutineScope()

    var step by remember { mutableStateOf(MobileSetupStep.Welcome) }
    var selectedLang by remember(appLanguage) { mutableStateOf(appLanguage) }
    val isEs = selectedLang.equals("es", ignoreCase = true)

    var pairingCode by remember { mutableStateOf<String?>(null) }
    var pairingLoading by remember { mutableStateOf(false) }
    var pairingChecking by remember { mutableStateOf(false) }
    var pairingError by remember { mutableStateOf<String?>(null) }
    var pairingStatus by remember {
        mutableStateOf(if (isEs) "Solicitando código de activación…" else "Requesting activation code…")
    }
    var pairedConfirmed by remember { mutableStateOf(isAlreadyEnrolled) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var showQrCode by remember { mutableStateOf(false) }

    var syncProgress by remember { mutableStateOf(0) }
    var syncStatus by remember {
        mutableStateOf(if (isEs) "Preparando tu experiencia GlzTV…" else "Preparing your GlzTV experience…")
    }
    var syncDone by remember { mutableStateOf(false) }

    // Asked once, before pairing. TV hardware needs no question, and a paired device has its type in the Hub.
    val asksAppType = !isAlreadyEnrolled && !com.glztv.app.DeviceFormFactor.isTelevision(context)
    var appType by remember { mutableStateOf(initialAppType) }
    var switchStatus by remember { mutableStateOf<String?>(null) }
    var switching by remember { mutableStateOf(false) }
    val chooseAppType: (String) -> Unit = { type ->
        // A pairing code already asked for carries the earlier answer.
        if (type != appType) pairingCode = null
        appType = type
        switchStatus = null
        onAppTypeSelected(type)
    }
    val switchApp: () -> Unit = {
        if (!switching) scope.launch {
            onAppTypeSelected(appType)
            switching = true
            switchStatus = if (isEs) "Buscando la app…" else "Getting the app…"
            switchStatus = runCatching { onSwitchApp() }.getOrElse { it.message.orEmpty() }
            switching = false
        }
    }

    suspend fun requestNewCode() {
        pairingLoading = true
        pairingError = null
        pairingStatus = if (isEs) "Generando código de activación…" else "Generating activation code…"
        runCatching { onBeginEnrollment() }
            .onSuccess { code ->
                pairingCode = code
                pairingError = null
                pairingStatus = if (isEs) {
                    "Esperando activación en glzhub.glztech.com…"
                } else {
                    "Waiting for activation on glzhub.glztech.com…"
                }
            }
            .onFailure { err ->
                pairingError = err.message?.takeIf { it.isNotBlank() }
                    ?: if (isEs) "No se pudo conectar con GLZ Hub" else "Could not reach GLZ Hub"
                pairingStatus = pairingError!!
            }
        pairingLoading = false
    }

    suspend fun checkActivationNow(userInitiated: Boolean = false) {
        if (pairedConfirmed || pairingChecking) return
        pairingChecking = true
        val enrolled = runCatching { onPollEnrollment() }.getOrDefault(false)
        pairingChecking = false
        if (enrolled) {
            pairedConfirmed = true
            pairingError = null
            pairingStatus = if (isEs) "¡Dispositivo activado! Sincronizando…" else "Device activated! Syncing your lineup…"
            delay(750L)
            step = MobileSetupStep.Sync
        } else if (userInitiated) {
            pairingStatus = if (isEs) {
                "Aún pendiente — aprueba el código en GLZ Hub"
            } else {
                "Still waiting — approve the code on GLZ Hub"
            }
        }
    }

    // Automatically check activation immediately when returning from the browser
    DisposableEffect(lifecycleOwner, step, pairedConfirmed) {
        val owner = lifecycleOwner
        if (owner == null) {
            onDispose {}
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && step == MobileSetupStep.Activate && !pairedConfirmed && !pairingCode.isNullOrBlank()) {
                    scope.launch { checkActivationNow(userInitiated = false) }
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
    }

    // Auto-clear "Copied!" toast state
    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2_200L)
            copiedFeedback = false
        }
    }

    // Step 2: Request pairing code and auto-poll every 3.5 seconds until activated
    LaunchedEffect(step) {
        if (step == MobileSetupStep.Activate) {
            if (isAlreadyEnrolled) {
                pairedConfirmed = true
                pairingStatus = if (isEs) "Dispositivo ya vinculado con GLZ Hub" else "Device already linked with GLZ Hub"
                delay(650L)
                step = MobileSetupStep.Sync
                return@LaunchedEffect
            }
            if (pairingCode.isNullOrBlank()) {
                requestNewCode()
            }
            while (step == MobileSetupStep.Activate && !pairedConfirmed) {
                delay(3_500L)
                checkActivationNow(userInitiated = false)
            }
        }
    }

    // Step 3: Run initial lineup & EPG sync
    LaunchedEffect(step) {
        if (step == MobileSetupStep.Sync && !syncDone) {
            syncProgress = 12
            syncStatus = if (isEs) {
                "Descargando canales, guía, radio y películas…"
            } else {
                "Downloading channels, guide, radio & movies…"
            }
            val result = runCatching {
                onInitialSync { pct, msg ->
                    syncProgress = pct.coerceIn(0, 100)
                    syncStatus = msg
                }
            }.getOrElse {
                if (isEs) "Listo para ver (modo sin conexión)" else "Ready to watch (offline mode)"
            }
            syncProgress = 100
            syncStatus = result
            syncDone = true
        }
    }

    BackHandler {
        when (step) {
            MobileSetupStep.Activate -> step = MobileSetupStep.Welcome
            MobileSetupStep.Sync -> if (syncDone) onComplete()
            MobileSetupStep.Welcome -> onComplete()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Mobile Top Bar with Branding & Step Counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (step == MobileSetupStep.Activate) {
                IconButton(
                    onClick = { step = MobileSetupStep.Welcome },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (isEs) "Atrás" else "Back",
                        tint = DtvChrome.PrimaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Image(
                painter = painterResource(id = com.glztv.app.ui.theme.GlzLogo.horizontal),
                contentDescription = "GlzTV",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(22.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (isEs) "Paso ${step.number} de 3" else "Step ${step.number} of 3",
                color = DtvChrome.SecondaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 3-Segment Horizontal Progress Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MobileSetupStep.entries.forEach { s ->
                val filled = s.number <= step.number
                val completed = s.number < step.number || (s == MobileSetupStep.Sync && syncDone)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when {
                                completed -> DtvChrome.ElectricBlueSoft
                                filled -> DtvChrome.ElectricBlue
                                else -> DtvChrome.PrimaryText.copy(alpha = 0.14f)
                            }
                        )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Main Animated Step Area
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = "mobile-setup-step"
        ) { activeStep ->
            when (activeStep) {
                MobileSetupStep.Welcome -> MobileWelcomeStep(
                    selectedLang = selectedLang,
                    isEs = isEs,
                    onSelectLanguage = { lang ->
                        selectedLang = lang
                        onLanguageSelected(lang)
                    },
                    appType = appType.takeIf { asksAppType },
                    switchStatus = switchStatus,
                    onSelectAppType = chooseAppType,
                    onSwitchApp = switchApp,
                    onContinue = {
                        if (asksAppType) onAppTypeSelected(appType)
                        step = MobileSetupStep.Activate
                    },
                    onSkip = onComplete
                )

                MobileSetupStep.Activate -> MobileActivateStep(
                    isEs = isEs,
                    pairingCode = pairingCode,
                    loading = pairingLoading,
                    checking = pairingChecking,
                    paired = pairedConfirmed,
                    errorText = pairingError,
                    statusText = pairingStatus,
                    copiedFeedback = copiedFeedback,
                    showQrCode = showQrCode,
                    onToggleQrCode = { showQrCode = !showQrCode },
                    onOpenHubBrowser = { code ->
                        val url = "https://glzhub.glztech.com/?pair=$code"
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            pairingStatus = if (isEs) {
                                "Abre glzhub.glztech.com en tu navegador e ingresa $code"
                            } else {
                                "Open glzhub.glztech.com in your browser and enter $code"
                            }
                        }
                    },
                    onCopyCode = { code ->
                        runCatching {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("GLZ Hub Pairing Code", code))
                            copiedFeedback = true
                        }
                    },
                    onCheckNow = {
                        scope.launch { checkActivationNow(userInitiated = true) }
                    },
                    onRefreshCode = {
                        scope.launch { requestNewCode() }
                    },
                    onContinueToSync = { step = MobileSetupStep.Sync },
                    onSkip = onComplete
                )

                MobileSetupStep.Sync -> MobileSyncStep(
                    isEs = isEs,
                    progress = syncProgress,
                    statusText = syncStatus,
                    done = syncDone,
                    paired = pairedConfirmed,
                    onFinish = onComplete
                )
            }
        }
    }
}

@Composable
private fun MobileWelcomeStep(
    selectedLang: String,
    isEs: Boolean,
    onSelectLanguage: (String) -> Unit,
    appType: String?,
    switchStatus: String?,
    onSelectAppType: (String) -> Unit,
    onSwitchApp: () -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Image(
                painter = painterResource(id = com.glztv.app.ui.theme.GlzLogo.stacked),
                contentDescription = "GlzTV",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(82.dp)
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isEs) "Bienvenido a GlzTV" else "Welcome to GlzTV",
                    color = DtvChrome.PrimaryText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isEs) {
                        "TV en vivo, películas y radio en tu teléfono, configurado desde GLZ Hub."
                    } else {
                        "Live TV, movies and radio on your phone, set up from GLZ Hub."
                    },
                    color = DtvChrome.SecondaryText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Language Selector (touch-friendly 2-column cards)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Language / Idioma",
                    color = DtvChrome.SecondaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MobileLanguageCard(
                        label = "English",
                        selected = !selectedLang.equals("es", ignoreCase = true),
                        onClick = { onSelectLanguage("en") },
                        modifier = Modifier.weight(1f)
                    )
                    MobileLanguageCard(
                        label = "Español",
                        selected = selectedLang.equals("es", ignoreCase = true),
                        onClick = { onSelectLanguage("es") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (appType != null) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isEs) "Este dispositivo es" else "This device is a",
                        color = DtvChrome.SecondaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MobileLanguageCard(if (isEs) "Teléfono" else "Phone", appType == "mobile", { onSelectAppType("mobile") }, Modifier.weight(1f))
                        MobileLanguageCard("TV", appType == "tv", { onSelectAppType("tv") }, Modifier.weight(1f))
                    }
                    if ((appType == "mobile") != BuildConfig.IS_MOBILE) {
                        Text(
                            text = when {
                                !switchStatus.isNullOrBlank() -> switchStatus
                                appType == "mobile" -> if (isEs) "Tiene la app de TV." else "It has the TV app."
                                else -> if (isEs) "Tiene la app de teléfono." else "It has the phone app."
                            },
                            color = DtvChrome.SecondaryText,
                            fontSize = 14.sp
                        )
                        MobileTextButton(
                            label = when {
                                appType == "mobile" -> if (isEs) "Obtener la app de teléfono" else "Get the phone app"
                                else -> if (isEs) "Obtener la app de TV" else "Get the TV app"
                            },
                            onClick = onSwitchApp
                        )
                    }
                }
            }

            // Mobile Feature Highlights (vertical stack — zero cramping)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MobileFeatureItem(
                    icon = Icons.Default.LiveTv,
                    title = if (isEs) "TV en vivo y guía" else "Live TV and guide",
                    subtitle = if (isEs) "Búsqueda, favoritos y mini reproductor"
                    else "Search, favorites and a mini player"
                )
                MobileFeatureItem(
                    icon = Icons.Default.Movie,
                    title = if (isEs) "Películas y radio" else "Movies and radio",
                    subtitle = if (isEs) "La radio sigue sonando mientras usas otras apps"
                    else "Radio keeps playing while you use other apps"
                )
                MobileFeatureItem(
                    icon = Icons.Default.Sync,
                    title = if (isEs) "Conexión con GLZ Hub" else "Connects to GLZ Hub",
                    subtitle = if (isEs) "Aprueba este teléfono desde su navegador"
                    else "Approve this phone in its own browser"
                )
            }

            Text(
                text = "GlzTV ${BuildConfig.VERSION_NAME} ${BuildConfig.CODENAME}",
                color = DtvChrome.MutedText,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Pinned Bottom Actions
        HorizontalDivider(color = DtvChrome.Divider)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlzLooks.palette.bar)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MobilePrimaryButton(
                label = if (isEs) "Continuar" else "Continue",
                onClick = onContinue
            )
            MobileTextButton(
                label = if (isEs) "Ahora no" else "Not now",
                onClick = onSkip
            )
        }
    }
}

@Composable
private fun MobileActivateStep(
    isEs: Boolean,
    pairingCode: String?,
    loading: Boolean,
    checking: Boolean,
    paired: Boolean,
    errorText: String?,
    statusText: String,
    copiedFeedback: Boolean,
    showQrCode: Boolean,
    onToggleQrCode: () -> Unit,
    onOpenHubBrowser: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onCheckNow: () -> Unit,
    onRefreshCode: () -> Unit,
    onContinueToSync: () -> Unit,
    onSkip: () -> Unit
) {
    val qrBitmap = remember(pairingCode, showQrCode) {
        if (!showQrCode) null
        else pairingCode?.takeIf { it.isNotBlank() }?.let { code ->
            generateMobileQrBitmap("https://glzhub.glztech.com/?pair=$code", 320)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isEs) "Activa este teléfono" else "Activate this phone",
                    color = DtvChrome.PrimaryText,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isEs) {
                        "Toca el botón para abrir GLZ Hub e ingresar este código, o cópialo para activarlo desde otro dispositivo."
                    } else {
                        "Tap below to open GLZ Hub and approve this code right from your phone, or copy it to activate from another device."
                    },
                    color = DtvChrome.SecondaryText,
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                )
            }

            // Large Uncramped Activation Code Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DtvChrome.CellFill,
                border = BorderStroke(
                    1.5.dp,
                    when {
                        paired -> DtvChrome.ElectricBlueSoft.copy(alpha = 0.7f)
                        errorText != null -> DtvChrome.Danger.copy(alpha = 0.6f)
                        else -> DtvChrome.ElectricBlue.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isEs) "Código de activación" else "Activation code",
                        color = if (paired) DtvChrome.ElectricBlueSoft else DtvChrome.ElectricBlueSoft,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    if (loading && pairingCode == null) {
                        CircularProgressIndicator(
                            color = DtvChrome.ElectricBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .size(32.dp)
                        )
                    } else {
                        Text(
                            text = pairingCode ?: "------",
                            color = DtvChrome.PrimaryText,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Live Activation Status Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                when {
                                    paired -> DtvChrome.ElectricBlueSoft.copy(alpha = 0.16f)
                                    errorText != null -> Color(0xFFEF4444).copy(alpha = 0.16f)
                                    else -> DtvChrome.PrimaryText.copy(alpha = 0.06f)
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when {
                            paired -> Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = DtvChrome.ElectricBlueSoft,
                                modifier = Modifier.size(16.dp)
                            )
                            errorText == null && pairingCode != null -> CircularProgressIndicator(
                                color = DtvChrome.ElectricBlueSoft,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = statusText,
                            color = when {
                                paired -> DtvChrome.ElectricBlueSoft
                                errorText != null -> DtvChrome.Danger
                                else -> DtvChrome.SecondaryText
                            },
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // One-Tap Mobile Browser Activation Button
            MobilePrimaryButton(
                label = if (isEs) "Abrir GLZ Hub" else "Open GLZ Hub",
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                enabled = !pairingCode.isNullOrBlank() && !paired,
                onClick = { pairingCode?.let(onOpenHubBrowser) }
            )

            // Copy Code + Check Status (2 clean equal-width touch buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MobButton(
                    label = when {
                        copiedFeedback -> if (isEs) "¡Copiado!" else "Copied!"
                        else -> if (isEs) "Copiar código" else "Copy code"
                    },
                    icon = if (copiedFeedback) Icons.Default.Check else Icons.Default.ContentCopy,
                    enabled = !pairingCode.isNullOrBlank(),
                    onClick = { pairingCode?.let(onCopyCode) },
                    modifier = Modifier.weight(1f)
                )
                MobButton(
                    label = if (checking) {
                        if (isEs) "Verificando…" else "Checking…"
                    } else {
                        if (isEs) "Verificar" else "Check now"
                    },
                    icon = Icons.Default.Refresh,
                    enabled = !pairingCode.isNullOrBlank() && !checking && !paired,
                    onClick = onCheckNow,
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick numbered instructions so users know exact steps
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DtvChrome.CellFill)
                            .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isEs) "Cómo activar" else "How to activate",
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isEs) {
                        "1. Toca \"Abrir GLZ Hub\" e inicia sesión.\n2. Ve a TVs, toca Vincular e ingresa el código de arriba.\n3. Vuelve aquí — esta pantalla avanza sola."
                    } else {
                        "1. Tap \"Open GLZ Hub\" and sign in.\n2. Open TVs, tap Pair a TV and enter the code above.\n3. Return here — setup advances automatically."
                    },
                    color = DtvChrome.SecondaryText,
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                )
            }

            // Optional Collapsible QR Code (for activating from another phone/computer)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DtvChrome.CellFill)
                    ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleQrCode() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = DtvChrome.ElectricBlueSoft,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isEs) "Activar desde otro dispositivo (QR)" else "Activate from another device (QR)",
                        color = DtvChrome.PrimaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showQrCode) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = DtvChrome.SecondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
                AnimatedVisibility(visible = showQrCode && qrBitmap != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (qrBitmap != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DtvChrome.PrimaryText,
                                modifier = Modifier.size(168.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "GLZ Hub Pairing QR",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp)
                                )
                            }
                        }
                        Text(
                            text = "glzhub.glztech.com",
                            color = DtvChrome.SecondaryText,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Generate New Code link
            MobileTextButton(
                label = if (loading) {
                    if (isEs) "Generando nuevo código…" else "Generating new code…"
                } else {
                    if (isEs) "Código nuevo" else "New code"
                },
                enabled = !loading && !paired,
                onClick = onRefreshCode
            )
        }

        // Pinned Bottom Actions
        HorizontalDivider(color = DtvChrome.Divider)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlzLooks.palette.bar)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (paired) {
                MobilePrimaryButton(
                    label = if (isEs) "Continuar" else "Continue",
                    onClick = onContinueToSync
                )
            } else {
                MobButton(
                    label = if (isEs) "Continuar sin activar" else "Continue without activating",
                    onClick = onContinueToSync,
                    modifier = Modifier.fillMaxWidth()
                )
                MobileTextButton(
                    label = if (isEs) "Omitir" else "Skip setup",
                    onClick = onSkip
                )
            }
        }
    }
}

@Composable
private fun MobileSyncStep(
    isEs: Boolean,
    progress: Int,
    statusText: String,
    done: Boolean,
    paired: Boolean,
    onFinish: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = if (done) DtvChrome.ElectricBlueSoft.copy(alpha = 0.16f) else DtvChrome.ElectricBlue.copy(alpha = 0.16f),
                border = BorderStroke(
                    1.dp,
                    if (done) DtvChrome.ElectricBlueSoft.copy(alpha = 0.45f) else DtvChrome.ElectricBlue.copy(alpha = 0.45f)
                ),
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = if (done) DtvChrome.ElectricBlueSoft else DtvChrome.ElectricBlueSoft,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = when {
                    done && isEs -> "¡Todo listo!"
                    done -> "You're all set"
                    isEs -> "Sincronizando GlzTV…"
                    else -> "Setting up GlzTV…"
                },
                color = DtvChrome.PrimaryText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = if (done) {
                    when {
                        paired && isEs -> "Activado con GLZ Hub y tu programación está lista."
                        paired -> "Activated with GLZ Hub and your live lineup is ready."
                        isEs -> "GlzTV está listo. Puedes activar GLZ Hub cuando quieras en Configuración."
                        else -> "GlzTV is ready. You can activate with GLZ Hub anytime in Settings."
                    }
                } else {
                    statusText
                },
                color = DtvChrome.SecondaryText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            LinearProgressIndicator(
                progress = { (progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (done) DtvChrome.ElectricBlueSoft else DtvChrome.ElectricBlue,
                trackColor = DtvChrome.PrimaryText.copy(alpha = 0.12f)
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = "$progress% · $statusText",
                color = DtvChrome.MutedText,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }

        HorizontalDivider(color = DtvChrome.Divider)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlzLooks.palette.bar)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            MobilePrimaryButton(
                label = when {
                    done && isEs -> "Empezar a ver"
                    done -> "Start watching"
                    isEs -> "Preparando…"
                    else -> "Please wait…"
                },
                enabled = done,
                onClick = onFinish
            )
        }
    }
}

@Composable
private fun MobileLanguageCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) DtvChrome.ElectricBlue.copy(alpha = 0.2f) else DtvChrome.CellFill)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) DtvChrome.ElectricBlue else DtvChrome.Divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = DtvChrome.ElectricBlueSoft,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun MobileFeatureItem(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DtvChrome.CellFill)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DtvChrome.ElectricBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = DtvChrome.ElectricBlueSoft,
                modifier = Modifier.size(21.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = DtvChrome.PrimaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = DtvChrome.SecondaryText,
                fontSize = 14.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun MobilePrimaryButton(label: String, onClick: () -> Unit, icon: ImageVector? = null, enabled: Boolean = true) =
    MobButton(label, onClick, Modifier.fillMaxWidth(), icon, primary = true, enabled = enabled)

@Composable
private fun MobileTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) DtvChrome.SecondaryText else DtvChrome.MutedText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun generateMobileQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bitmap.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    bitmap
}.getOrNull()
