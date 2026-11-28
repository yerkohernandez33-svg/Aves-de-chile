package com.example

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.AuthRepository
import com.example.firebase.configureAppCheck
import com.example.ui.AvesViewModel
import com.example.ui.components.BiomeBackdrop
import com.example.ui.components.BiomeLocationHeaderBar
import com.example.ui.components.OfflinePackSheet
import com.example.ui.components.ProUpgradeModal
import com.example.ui.screens.AlbumPerfilScreen
import com.example.ui.screens.AuthGateScreen
import com.example.ui.screens.CatalogoScreen
import com.example.ui.screens.ForoScreen
import com.example.ui.screens.IdentificadorScreen
import com.example.ui.screens.MapaGuiaScreen
import com.example.ui.theme.AvesDeChileTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class AppTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    CATALOGO("catalogo", "Aves", Icons.Filled.MenuBook),
    IDENTIFICAR("identificar", "Identificar", Icons.Filled.CameraAlt),
    ALBUM("album", "Álbum", Icons.Filled.PhotoLibrary),
    MAPA("mapa", "Mapa", Icons.Filled.Explore),
    FORO("foro", "Foro", Icons.Filled.Forum)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST run before setContent, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AvesAppRoot()
        }
    }
}

@Composable
private fun AvesAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseReady = remember(context) { AuthRepository.isFirebaseConfigured(context) }

    var currentUser by remember {
        mutableStateOf(if (firebaseReady) Firebase.auth.currentUser else null)
    }
    var isGuestMode by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
                if (auth.currentUser != null) {
                    isGuestMode = false
                }
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose {
                Firebase.auth.removeAuthStateListener(listener)
            }
        }
    }

    LaunchedEffect(firebaseReady) {
        if (firebaseReady && Firebase.auth.currentUser == null && !isGuestMode) {
            AuthRepository.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    isGuestMode = false
                    currentUser = Firebase.auth.currentUser
                },
                onUnauthenticated = { }
            )
        }
    }

    val user = currentUser
    if (user == null && !isGuestMode) {
        AvesDeChileTheme {
            AuthGateScreen(
                onAuthSuccess = {
                    isGuestMode = false
                    currentUser = if (firebaseReady) Firebase.auth.currentUser else null
                },
                onContinueAsGuest = {
                    isGuestMode = true
                }
            )
        }
    } else {
        val activeUid = user?.uid ?: "guest_local"
        val guestActive = user == null && isGuestMode
        key(activeUid) {
            val app = context.applicationContext as Application
            val viewModel: AvesViewModel = viewModel(
                key = activeUid,
                factory = AvesViewModel.Factory(app, activeUid, guestActive)
            )
            AuthenticatedAvesShell(
                viewModel = viewModel,
                onSwitchToGoogleSignIn = {
                    AuthRepository.onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isGuestMode = false
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = {
                            isGuestMode = false
                        }
                    )
                },
                onSignOut = {
                    if (guestActive) {
                        isGuestMode = false
                    } else {
                        AuthRepository.signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = {
                                isGuestMode = false
                                currentUser = null
                            }
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedAvesShell(
    viewModel: AvesViewModel,
    onSwitchToGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val locationState by viewModel.locationBiome.collectAsStateWithLifecycle()
    val allSpecies by viewModel.allSpecies.collectAsStateWithLifecycle()
    val filteredSpecies by viewModel.filteredSpecies.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val albumPhotos by viewModel.albumPhotos.collectAsStateWithLifecycle()
    val unlockedAvatars by viewModel.unlockedAvatars.collectAsStateWithLifecycle()
    val forumPosts by viewModel.forumPosts.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val weeklyLeaders by viewModel.weeklyLeaderboard.collectAsStateWithLifecycle()
    val recommendedSpots by viewModel.recommendedSpots.collectAsStateWithLifecycle()
    val votedSpotIds by viewModel.votedSpotIds.collectAsStateWithLifecycle()
    val idState by viewModel.identificationState.collectAsStateWithLifecycle()
    val audioIdState by viewModel.audioIdentificationState.collectAsStateWithLifecycle()
    val playbackState by viewModel.songPlaybackState.collectAsStateWithLifecycle()
    val micTelemetry by viewModel.micTelemetry.collectAsStateWithLifecycle()
    val offlineZoneStatuses by viewModel.offlineZoneStatuses.collectAsStateWithLifecycle()
    val queuedCaptures by viewModel.queuedCaptures.collectAsStateWithLifecycle()
    val showOfflineSheet by viewModel.showOfflineSheet.collectAsStateWithLifecycle()
    val showProSheet by viewModel.showProUpgradeSheet.collectAsStateWithLifecycle()
    val proLimitSpecies by viewModel.proLimitSpeciesName.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTabName by rememberSaveable { mutableStateOf(AppTab.CATALOGO.name) }
    val currentTab = AppTab.entries.firstOrNull { it.name == currentTabName } ?: AppTab.CATALOGO

    if (currentTab != AppTab.CATALOGO) {
        BackHandler {
            currentTabName = AppTab.CATALOGO.name
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshLocationBiome()
        }
    }

    val requestLocationRefresh = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.refreshLocationBiome()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.refreshLocationBiome()
        }
    }

    val maxPerSpecies = if (userProfile?.planTier == "pro_trial") 50 else 5

    AvesDeChileTheme(biome = locationState.biome) {
        BiomeBackdrop(biome = locationState.biome) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 720.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                            ) {
                                AppTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTabName = tab.name },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            ) {
                                Spacer(Modifier.height(12.dp))
                                AppTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTabName = tab.name },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("rail_tab_${tab.route}")
                                    )
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Spacer(Modifier.height(6.dp))
                            BiomeLocationHeaderBar(
                                locationState = locationState,
                                onRequestGps = requestLocationRefresh,
                                onSelectBiome = viewModel::setManualBiome,
                                onOpenGoogleMaps = {
                                    viewModel.locationManager.openInGoogleMaps(
                                        locationState.latitude,
                                        locationState.longitude,
                                        locationState.placeLabel
                                    )
                                }
                            )
                            Spacer(Modifier.height(6.dp))

                            Box(
                                contentAlignment = Alignment.TopCenter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1f)
                            ) {
                                when (currentTab) {
                                    AppTab.CATALOGO -> CatalogoScreen(
                                        speciesList = filteredSpecies,
                                        totalCount = allSpecies.size,
                                        filterState = filterState,
                                        albumPhotos = albumPhotos,
                                        maxPerSpecies = maxPerSpecies,
                                        queuedOfflineCount = queuedCaptures.size,
                                        playbackState = playbackState,
                                        onSearchChange = viewModel::setSearchQuery,
                                        onZoneSelected = viewModel::setZoneFilter,
                                        onSubzoneSelected = viewModel::setSubzoneFilter,
                                        onRaritySelected = viewModel::setRarityFilter,
                                        onToggleSong = { bird -> viewModel.songPlayer.togglePlay(bird) },
                                        onOpenOfflineSheet = viewModel::openOfflineSheet,
                                        resolvePhotoUrl = viewModel::resolveSpeciesPhoto
                                    )

                                    AppTab.IDENTIFICAR -> IdentificadorScreen(
                                        idState = idState,
                                        audioIdState = audioIdState,
                                        micTelemetry = micTelemetry,
                                        playbackState = playbackState,
                                        defaultLocationLabel = locationState.placeLabel,
                                        maxPerSpecies = maxPerSpecies,
                                        countForSpecies = viewModel::countPhotosForSpecies,
                                        onStartMic = { viewModel.micAnalyzer.start() },
                                        onStopMic = { viewModel.micAnalyzer.stop() },
                                        onStartLiveSongRecording = viewModel::startLiveSongRecording,
                                        onStopAndAnalyzeLiveSong = viewModel::stopAndAnalyzeLiveSong,
                                        onResetAudioId = viewModel::resetAudioIdentification,
                                        onToggleSong = { bird -> viewModel.songPlayer.togglePlay(bird) },
                                        resolvePhotoUrl = viewModel::resolveSpeciesPhoto,
                                        onAnalyzeBitmap = viewModel::analyzeBirdBitmap,
                                        onSaveOfflineQueue = viewModel::saveCaptureForOfflineQueue,
                                        onShareSuccessCard = viewModel::shareSuccessBirdCard,
                                        onSaveToAlbum = viewModel::saveIdentifiedBirdToAlbum,
                                        onReset = viewModel::resetIdentification,
                                        onOpenProSheet = { sp -> viewModel.openProSheet(sp) }
                                    )

                                    AppTab.ALBUM -> AlbumPerfilScreen(
                                        userProfile = userProfile,
                                        albumPhotos = albumPhotos,
                                        unlockedAvatars = unlockedAvatars,
                                        isGuestMode = viewModel.isGuestMode,
                                        maxPerSpecies = maxPerSpecies,
                                        onEquipAvatar = viewModel::equipAvatar,
                                        onSharePhoto = viewModel::shareAlbumPhotoCard,
                                        onDeletePhoto = viewModel::deletePhoto,
                                        onOpenProSheet = { sp -> viewModel.openProSheet(sp) },
                                        onGoToIdentify = { currentTabName = AppTab.IDENTIFICAR.name },
                                        onSwitchToGoogleSignIn = onSwitchToGoogleSignIn,
                                        onSignOut = onSignOut
                                    )

                                    AppTab.MAPA -> MapaGuiaScreen(
                                        hotspots = viewModel.hotspots,
                                        recommendedSpots = recommendedSpots,
                                        votedSpotIds = votedSpotIds,
                                        currentLocation = locationState,
                                        onCreateSpot = viewModel::createRecommendedSpot,
                                        onToggleVoteSpot = viewModel::toggleVoteSpot,
                                        onOpenGoogleMaps = { lat, lng, label ->
                                            viewModel.locationManager.openInGoogleMaps(lat, lng, label)
                                        },
                                        onOpenOfflineSheet = viewModel::openOfflineSheet
                                    )

                                    AppTab.FORO -> ForoScreen(
                                        posts = forumPosts,
                                        weeklyLeaders = weeklyLeaders,
                                        likedPostIds = likedPostIds,
                                        activeComments = activeComments,
                                        isGuestMode = viewModel.isGuestMode,
                                        onRequestGoogleSignIn = onSwitchToGoogleSignIn,
                                        onCreatePost = viewModel::createForumPost,
                                        onToggleLike = viewModel::toggleLikePost,
                                        onOpenComments = viewModel::observeCommentsForPost,
                                        onCloseComments = viewModel::clearObservedComments,
                                        onAddComment = viewModel::addComment
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOfflineSheet) {
        OfflinePackSheet(
            zoneStatuses = offlineZoneStatuses,
            queuedCaptures = queuedCaptures,
            totalDiskMb = viewModel.offlineManager.totalOfflineDiskMb(),
            onDownloadZone = viewModel::downloadOfflineZone,
            onClearZone = viewModel::clearOfflineZone,
            onAnalyzeQueuedCapture = { cap ->
                currentTabName = AppTab.IDENTIFICAR.name
                viewModel.processQueuedCapture(cap)
            },
            onDeleteQueuedCapture = viewModel::deleteQueuedCapture,
            onDismiss = viewModel::dismissOfflineSheet
        )
    }

    if (showProSheet) {
        ProUpgradeModal(
            speciesName = proLimitSpecies,
            onActivatePro = viewModel::activateProTrial,
            onDismiss = viewModel::dismissProSheet
        )
    }
}
