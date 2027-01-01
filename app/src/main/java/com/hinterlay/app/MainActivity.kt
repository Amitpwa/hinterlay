package com.hinterlay.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.composed
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.hinterlay.app.ui.components.gridBackdrop
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hinterlay.app.ads.AdsManager
import com.hinterlay.app.ads.ConsentManager
import com.hinterlay.app.billing.BillingManager
import com.hinterlay.app.cloud.Cloud
import com.hinterlay.app.ui.findActivity
import com.hinterlay.app.cloud.Insights
import com.hinterlay.app.cloud.ContentRepo
import com.hinterlay.app.cloud.Notifier
import com.hinterlay.app.cloud.Preset
import com.hinterlay.app.data.HistoryItem
import com.hinterlay.app.data.HistoryStore
import com.hinterlay.app.editor.EditorViewModel
import com.hinterlay.app.ui.editor.EditorScreen
import com.hinterlay.app.ui.home.CreateTab
import com.hinterlay.app.ui.screens.CreationsScreen
import com.hinterlay.app.ui.screens.InspireScreen
import com.hinterlay.app.ui.screens.MoreScreen
import com.hinterlay.app.ui.screens.OnboardingScreen
import com.hinterlay.app.ui.screens.PrivacyScreen
import com.hinterlay.app.ui.screens.StickersScreen
import com.hinterlay.app.ui.screens.SupportScreen
import com.hinterlay.app.ui.screens.rememberCreations
import com.hinterlay.app.ui.theme.HinterlayTheme

class MainActivity : ComponentActivity() {

    private lateinit var consent: ConsentManager

    // Result of Google Play's update screen (forced or soft in-app update).
    private val updateLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> com.hinterlay.app.update.UpdateManager.onFlowResult(this, result.resultCode) }
    private val pendingAction = mutableStateOf<String?>(null)
    // A photo shared into the app while it is already open, until the editor has taken it.
    private val pendingShare = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge() // Required look on Android 15+ (target SDK 35+).
        super.onCreate(savedInstanceState)
        com.hinterlay.app.render.Compositor.init(applicationContext)
        com.hinterlay.app.fx.Fx.init(applicationContext)
        com.hinterlay.app.data.AdFree.init(applicationContext)
        com.hinterlay.app.data.Referral.init(applicationContext)
        BillingManager.start(applicationContext)
        Cloud.init(applicationContext)
        Insights.init(application)
        if (com.hinterlay.app.BuildConfig.CRASH_TEST) intent?.getStringExtra("hinterlay_test_crash")?.let { kind ->
            android.os.Handler(mainLooper).postDelayed({ com.hinterlay.app.cloud.Crash.testCrash(applicationContext, kind) }, 3000)
        }
        ContentRepo.start()
        Notifier.ensureChannel(applicationContext)
        com.hinterlay.app.cloud.DailyIdeas.ensureScheduled(applicationContext)

        consent = ConsentManager(applicationContext)
        // Ask for consent first (EEA/UK etc.); only then initialise and request ads.
        consent.gather(this) { AdsManager.initializeIfAllowed(applicationContext, consent) }
        // Consent from a previous session lets ads start loading right away.
        AdsManager.initializeIfAllowed(applicationContext, consent)

        val shared = sharedPhoto(intent)
        // Only on a fresh start: a recreated activity (rotation, or a new wallpaper changing the
        // system colours) still carries its launch intent, and must not run its action again.
        if (savedInstanceState == null) pendingAction.value = intent?.getStringExtra(Notifier.EXTRA_ACTION)
        com.hinterlay.app.update.UpdateManager.useTestMode(this, intent?.getStringExtra("hinterlay_test_update"))
        com.hinterlay.app.video.VideoBench.start(this, intent?.getStringExtra("hinterlay_bench_video"))

        setContent {
            HinterlayTheme {
                HinterlayRoot(
                    initialUri = shared,
                    consent = consent,
                    pendingAction = pendingAction.value,
                    onActionHandled = { pendingAction.value = null },
                    pendingShare = pendingShare.value,
                    onShareHandled = { pendingShare.value = null },
                )
            }
        }
    }

    // Every time the app comes to the front: is a (forced or soft) update waiting on Google Play?
    override fun onResume() {
        super.onResume()
        ContentRepo.refreshSeasons(this)
        ContentRepo.rehearseDate(intent?.getStringExtra("hinterlay_test_date"))
        com.hinterlay.app.data.AdFree.active() // ends an ad-free hour that ran out while the app was away
        // Restarts the depth lock screen if the system stopped it (or stops it if its permission was taken away).
        com.hinterlay.app.wallpaper.DepthLock.sync(this)
        // Ads consent that couldn't be fetched earlier (offline at launch, say) is tried again.
        consent.resume(this) { AdsManager.initializeIfAllowed(applicationContext, consent) }
        lifecycleScope.launch {
            com.hinterlay.app.update.UpdateManager.check(this@MainActivity, updateLauncher)
        }
    }

    // A notification tapped, or a photo shared into the app, while it is already open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingAction.value = intent.getStringExtra(Notifier.EXTRA_ACTION)
        sharedPhoto(intent)?.let { pendingShare.value = it }
    }

    private fun sharedPhoto(intent: Intent?): Uri? =
        if (intent?.action == Intent.ACTION_SEND) IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) else null
}

/**
 * The tunnel grid behind every tab. Scrolling anywhere inside (Home, Inspire, Library, More: plain or lazy lists)
 * moves it forward, so it keeps going as far as the content does.
 */
private fun Modifier.gridBackground(): Modifier = composed {
    val travel = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val scroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                travel.floatValue -= consumed.y // content moving up = going deeper
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    this.gridBackdrop(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), travel = { travel.floatValue })
        .nestedScroll(scroll)
}

private enum class Screen { Home, Stickers, Support, Privacy, Onboarding, Camera, ArVideo, Video, Studio }
private enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    Create("Create", Icons.Outlined.Home, Icons.Filled.Home),
    Inspire("Inspire", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    Library("Library", Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    More("More", Icons.Outlined.MoreHoriz, Icons.Filled.MoreHoriz),
}

@Composable
private fun HinterlayRoot(
    initialUri: Uri?, consent: ConsentManager, pendingAction: String?, onActionHandled: () -> Unit,
    pendingShare: Uri?, onShareHandled: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("hinterlay_ui", Context.MODE_PRIVATE)
    var screen by rememberSaveable {
        mutableStateOf(if (prefs.getBoolean("onboarded", false)) Screen.Home else Screen.Onboarding)
    }
    var tab by rememberSaveable { mutableStateOf(Tab.Create) }
    var editingUri by rememberSaveable { mutableStateOf(initialUri) }
    val editor: EditorViewModel = viewModel()
    // Which video draft the video editor opens (null = a new video).
    var videoDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var studioDoc by rememberSaveable { mutableStateOf<String?>(null) }
    val creations = rememberCreations(reloadKey = editingUri == null) // refresh after returning from the editor
    val fb = com.hinterlay.app.fx.rememberFeedback()

    // Nothing is collected and nothing opens until the privacy policy is accepted (asked again after a version bump).
    var privacyOk by rememberSaveable {
        mutableStateOf(prefs.getInt("privacy_version", 0) >= com.hinterlay.app.ui.screens.PRIVACY_POLICY_VERSION)
    }
    if (!privacyOk) {
        com.hinterlay.app.ui.screens.PrivacyConsentScreen(
            onAccept = { shareUsage ->
                prefs.edit().putInt("privacy_version", com.hinterlay.app.ui.screens.PRIVACY_POLICY_VERSION).apply()
                Cloud.privacyAccepted = true
                Cloud.analyticsEnabled = shareUsage
                Insights.setEnabled(context, shareUsage)
                privacyOk = true
            },
            onDecline = { context.findActivity()?.finishAffinity() },
        )
        return
    }

    // "Pick photo" from a shortcut, widget or Assistant: open the system photo picker right away.
    var pickRequest by rememberSaveable { mutableStateOf(false) }
    var createMenuOpen by rememberSaveable { mutableStateOf(false) }
    // Where the centre camera disc is on screen, so the radial menu opens exactly around it.
    var cameraCentre by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    // AR video is parked (left out of the build); when it is built in, its spoke is dimmed on devices without ARCore.
    val arSupported = remember { com.hinterlay.app.ui.ar.ArFeature.supported(context) }
    val quickPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { picked -> if (picked != null) editingUri = picked }
    LaunchedEffect(pickRequest) {
        if (pickRequest) {
            pickRequest = false
            quickPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    // Where a live card or a tapped notification should take the user.
    val route: (String) -> Unit = { action ->
        when {
            action == "camera" -> screen = Screen.Camera
            action == "pick" -> { screen = Screen.Home; tab = Tab.Create; pickRequest = true }
            action == "create" -> { screen = Screen.Home; tab = Tab.Create }
            action == "inspire" -> { screen = Screen.Home; tab = Tab.Inspire }
            action == "wallpaper" -> { screen = Screen.Home; tab = Tab.Library }
            action == "stickers" -> screen = Screen.Stickers
            action == "video" -> { videoDraft = null; screen = Screen.Video } // always a new video
            action == "studio" -> screen = Screen.Studio
            action == "arvideo" && com.hinterlay.app.ui.ar.ArFeature.INCLUDED -> screen = Screen.ArVideo
            action == "clock" -> { editor.pendingClock = true; screen = Screen.Home; tab = Tab.Create; pickRequest = true }
            action == "support" -> screen = Screen.Support
            action.startsWith("url:") -> runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(action.removePrefix("url:"))))
            }
        }
    }
    LaunchedEffect(pendingAction) {
        if (pendingAction != null) {
            editingUri = null
            route(pendingAction)
            onActionHandled()
        }
    }

    // Counts the photos opened by sharing, so sharing the same photo again still starts a fresh editor.
    var shareCount by rememberSaveable { mutableStateOf(0) }
    val openShared: (Uri) -> Unit = { photo ->
        editor.reset()
        editor.pendingPreset = null // a look picked earlier but never used doesn't belong to this photo
        if (screen != Screen.Onboarding) { screen = Screen.Home; tab = Tab.Create }
        editingUri = photo
        shareCount++
        onShareHandled()
    }
    // "Same style, new photo": the finished edit's design waits here while the picker is open. The export
    // already saved that edit to the Library, so the editor can move straight to the new photo.
    var styleToCarry by remember { mutableStateOf<com.hinterlay.app.editor.CarriedStyle?>(null) }
    val stylePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { picked ->
        val style = styleToCarry
        styleToCarry = null
        if (picked != null && style != null) {
            editor.reset()
            editor.pendingPreset = null
            editor.pendingStyle = style
            editingUri = picked
            shareCount++ // a fresh editor for the new photo
            com.hinterlay.app.cloud.Track.event("same_style_used", "layers" to style.layers.size.toString())
        }
    }
    // With an edit open, the editor first asks what to do with unsaved changes (see EditorScreen's incoming).
    LaunchedEffect(pendingShare) { if (pendingShare != null && editingUri == null) openShared(pendingShare) }

    val screenName = when {
        editingUri != null -> "editor"
        screen == Screen.Camera -> "camera"
        screen == Screen.Home -> tab.name.lowercase()
        else -> screen.name.lowercase()
    }
    LaunchedEffect(screenName) { Insights.screen(screenName) }

    // The rating ask comes only right after a successful export (see RatePrompt), never on opening the app.

    // A soft (flexible) update finished downloading in the background: offer to restart into it.
    val updateReady by com.hinterlay.app.update.UpdateManager.readyToInstall.collectAsState()
    var updateLater by rememberSaveable { mutableStateOf(false) }
    if (updateReady && !updateLater) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { updateLater = true },
            title = { Text("Update ready") },
            text = { Text("A new version of Hinterlay has downloaded. Restart now to use it. Your creations stay safe.") },
            confirmButton = { com.hinterlay.app.ui.components.PrimaryButton(text = "Restart", onClick = { com.hinterlay.app.update.UpdateManager.completeUpdate() }) },
            dismissButton = { com.hinterlay.app.ui.components.SubtleButton("Later", onClick = { updateLater = true }) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
    }

    val uri = editingUri
    if (uri != null) {
        androidx.compose.runtime.key(shareCount) {
            EditorScreen(uri = uri, vm = editor, incoming = pendingShare, onKeepEditing = onShareHandled, onSameStyle = {
                styleToCarry = editor.currentStyle()
                stylePicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, onExit = {
                if (pendingShare != null) openShared(pendingShare)
                else {
                    editor.reset()
                    editingUri = null
                }
            })
        }
        return
    }

    val openCreation: (HistoryItem) -> Unit = { item ->
        editor.pendingRestore = HistoryStore.layers(item)
        editor.pendingForeground = item.foreground
        editor.pendingSubjectMask = item.subjectMask
        editor.pendingAdjust = HistoryStore.adjust(item)
        editor.pendingFx = HistoryStore.fx(item)
        editor.pendingBlend = HistoryStore.blendFile(item)
        editingUri = Uri.fromFile(item.source)
    }

    if (screen != Screen.Home) BackHandler { screen = Screen.Home }
    androidx.compose.animation.AnimatedContent(
        targetState = screen,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(com.hinterlay.app.ui.theme.Motion.enter()) +
                androidx.compose.animation.scaleIn(com.hinterlay.app.ui.theme.Motion.enter(), initialScale = 0.97f)) togetherWith
                androidx.compose.animation.fadeOut(com.hinterlay.app.ui.theme.Motion.exit())
        },
        label = "screen",
    ) { currentScreen ->
    when (currentScreen) {
        Screen.Onboarding -> OnboardingScreen(onDone = {
            prefs.edit().putBoolean("onboarded", true).apply()
            com.hinterlay.app.cloud.Track.event("onboarding_complete")
            screen = Screen.Home
        })
        Screen.Camera -> com.hinterlay.app.camera.CameraScreen(
            onClose = { screen = Screen.Home },
            onPhoto = { uri -> screen = Screen.Home; editingUri = uri },
        )
        Screen.Privacy -> PrivacyScreen(onBack = { screen = Screen.Home })
        Screen.ArVideo -> com.hinterlay.app.ui.ar.ArFeature.Screen(onBack = { screen = Screen.Home })
        Screen.Support -> SupportScreen(onBack = { screen = Screen.Home })
        Screen.Studio -> com.hinterlay.app.ui.studio.StudioScreen(onBack = { screen = Screen.Home; studioDoc = null }, docId = studioDoc)
        Screen.Video -> androidx.compose.runtime.key(videoDraft) {
            com.hinterlay.app.ui.video.VideoEditorScreen(draftId = videoDraft, onBack = { screen = Screen.Home })
        }
        Screen.Stickers -> StickersScreen(
            onBack = { screen = Screen.Home },
            onOpenCreations = { screen = Screen.Home; tab = Tab.Library },
        )
        Screen.Home -> {
            // Back from another tab returns to Create first, like most apps.
            if (tab != Tab.Create) BackHandler { tab = Tab.Create }
            if (createMenuOpen) BackHandler { createMenuOpen = false }
            androidx.compose.foundation.layout.Box {
            // Frosted glass: the app behind the radial menu softly blurs (Android 12+) instead of going black.
            val menuBlur by androidx.compose.animation.core.animateDpAsState(if (createMenuOpen) 18.dp else 0.dp, androidx.compose.animation.core.tween(260), label = "menuBlur")
            Scaffold(
                modifier = Modifier.then(if (menuBlur > 0.dp) Modifier.blur(menuBlur) else Modifier),
                bottomBar = {
                    com.hinterlay.app.ui.home.FloatingNavBar(
                        items = Tab.entries.map { com.hinterlay.app.ui.home.NavItem(it.label, it.icon, it.selectedIcon) },
                        selected = tab.ordinal,
                        onSelect = { i -> if (tab.ordinal != i) fb.select(); tab = Tab.entries[i] },
                        onCamera = { fb.toggle(); createMenuOpen = true },
                        onCameraCentre = { cameraCentre = it },
                    )
                },
                containerColor = MaterialTheme.colorScheme.background,
            ) { padding ->
                Box(
                    Modifier.padding(bottom = padding.calculateBottomPadding() - 8.dp)
                        .background(MaterialTheme.colorScheme.background)
                        // Faint tunnel grid behind every tab; the screens above are transparent so it shows through.
                        .gridBackground(),
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                                androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { it / 24 }) togetherWith
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110))
                        },
                        label = "tab",
                    ) { currentTab ->
                    when (currentTab) {
                        Tab.Create -> CreateTab(
                            creations = creations,
                            onPhotoPicked = { editingUri = it },
                            onOpenCreation = openCreation,
                            onSeeAll = { tab = Tab.Library },
                            onCardAction = route,
                            onDepthClock = { editor.pendingClock = true; tab = Tab.Create; pickRequest = true },
                            onCamera = { screen = Screen.Camera },
                            onStickers = { screen = Screen.Stickers },
                            onSeeLooks = { tab = Tab.Inspire },
                            onUseIdea = { preset: Preset, picked: Uri ->
                                editor.pendingPreset = preset
                                editingUri = picked
                            },
                        )
                        Tab.Inspire -> InspireScreen(onUseIdea = { preset: Preset, picked: Uri ->
                            editor.pendingPreset = preset
                            editingUri = picked
                        })
                        Tab.Library -> CreationsScreen(
                            creations, onBack = null, onOpen = openCreation,
                            onOpenStickers = { screen = Screen.Stickers },
                            onPick = { editingUri = it },
                            onOpenDraft = { id -> videoDraft = id; screen = Screen.Video },
                            onOpenDesign = { id -> studioDoc = id; screen = Screen.Studio },
                        )
                        Tab.More -> MoreScreen(
                            consent = consent,
                            onStickers = { screen = Screen.Stickers },
                            onSupport = { screen = Screen.Support },
                            onHowItWorks = { screen = Screen.Onboarding },
                            onPrivacy = { screen = Screen.Privacy },
                        )
                    }
                    }
                }
            }
            if (createMenuOpen) com.hinterlay.app.ui.components.RadialCreateMenu(
                actions = listOfNotNull(
                    com.hinterlay.app.ui.components.RadialAction("Photo", Icons.Outlined.AddPhotoAlternate) { route("pick") },
                    com.hinterlay.app.ui.components.RadialAction("Depth clock", Icons.Outlined.Schedule) { route("clock") },
                    com.hinterlay.app.ui.components.RadialAction("Camera", Icons.Outlined.PhotoCamera) { route("camera") },
                    com.hinterlay.app.ui.components.RadialAction("Stickers", Icons.Outlined.EmojiEmotions) { route("stickers") },
                    com.hinterlay.app.ui.components.RadialAction("Video", Icons.Outlined.Movie) { route("video") },
                    com.hinterlay.app.ui.components.RadialAction("Design", Icons.Outlined.Category) { route("studio") },
                    if (com.hinterlay.app.ui.ar.ArFeature.INCLUDED) com.hinterlay.app.ui.components.RadialAction("AR video", Icons.Outlined.Videocam, enabled = arSupported) { route("arvideo") } else null,
                ),
                anchor = cameraCentre,
                onDismiss = { createMenuOpen = false },
            )
            }
        }
    }
    }
}
