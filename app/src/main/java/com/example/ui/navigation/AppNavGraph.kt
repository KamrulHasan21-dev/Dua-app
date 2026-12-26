package com.example.ui.navigation

import android.os.Build
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AdaptiveDuaApplication
import com.example.data.local.prefs.AiBubbleSettings
import com.example.data.local.prefs.PlayerBubbleSettings
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import com.example.ui.components.AiChatModalSheet
import com.example.ui.components.AppBottomNavBar
import com.example.ui.components.FloatingAiBubbleOverlay
import com.example.ui.components.FloatingPlayerBubbleOverlay
import com.example.ui.components.MainNavTab
import com.example.ui.components.PlayerSettingsModalSheet
import com.example.ui.components.SleepTimerModalSheet
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.DuaDetailScreen
import com.example.ui.screens.DuaLibraryScreen
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyCollectionScreen
import com.example.ui.screens.QuranListScreen
import com.example.ui.screens.QuranReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WidgetCustomizeScreen
import com.example.ui.screens.WidgetHubScreen
import com.example.ui.theme.AppAccentColor
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_ENTER_SLIDE_SPEC
import com.example.ui.theme.NAV_FADE_SPEC
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.AiChatViewModel
import com.example.ui.viewmodel.CustomizeTab
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.MyCollectionViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.WidgetCustomizeViewModel
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object HomeRoute

@Serializable
data object WidgetHubRoute

@Serializable
data class WidgetCustomizeRoute(val initialTab: String = "CONTENT")

@Serializable
data class DuaLibraryRoute(val favoritesOnly: Boolean = false)

@Serializable
data class DuaDetailRoute(val duaId: String)

@Serializable
data object QuranRoute

@Serializable
data class QuranReaderRoute(val surahNumber: Int, val startAyah: Int = 1)

@Serializable
data object SettingsRoute

@Serializable
data object AppearanceRoute

@Serializable
data object MyCollectionRoute

@Serializable
data object FullPlayerRoute

@Serializable
data object AiChatRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveDuaNavGraph(
    openDuaIdRequest: String? = null,
    onOpenDuaRequestHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val app = LocalContext.current.applicationContext as AdaptiveDuaApplication
    val animationsEnabled = rememberAnimationsEnabled()
    val playbackState by app.playbackManager.state.collectAsStateWithLifecycle()
    val voiceSettings by app.prefsRepository.voiceSettings.collectAsStateWithLifecycle(
        initialValue = VoiceSettings(),
    )
    val bubbleSettings by app.prefsRepository.aiBubbleSettings.collectAsStateWithLifecycle(
        initialValue = AiBubbleSettings(),
    )
    val playerBubbleSettings by app.prefsRepository.playerBubbleSettings.collectAsStateWithLifecycle(
        initialValue = PlayerBubbleSettings(),
    )
    val themeMode by app.prefsRepository.themeMode.collectAsStateWithLifecycle(
        initialValue = AppThemeMode.SYSTEM,
    )
    val accentColor by app.prefsRepository.accentColor.collectAsStateWithLifecycle(
        initialValue = AppAccentColor.GREEN,
    )
    val appFontScale by app.prefsRepository.appFontScale.collectAsStateWithLifecycle(
        initialValue = 1.0f,
    )
    val sleepTimerLastChosenKey by app.prefsRepository.sleepTimerLastChosenKey.collectAsStateWithLifecycle(
        initialValue = "OFF",
    )
    val chatVm: AiChatViewModel = viewModel(factory = AiChatViewModel.factory(app))
    val chatState by chatVm.uiState.collectAsStateWithLifecycle()
    val quranVm: QuranViewModel = viewModel(factory = QuranViewModel.factory(app))
    val scope = rememberCoroutineScope()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route.orEmpty()
    val isSplashScreen = currentRoute.contains("SplashRoute")
    val isBubbleScreen = currentRoute.contains("HomeRoute") || currentRoute.contains("DuaLibraryRoute")
    val isTopLevelTab = currentRoute.contains("HomeRoute") ||
        currentRoute.contains("DuaLibraryRoute") ||
        currentRoute.contains("QuranRoute") ||
        currentRoute.contains("AiChatRoute")
    val isQuranReaderScreen = currentRoute.contains("QuranReaderRoute")
    val isDuaDetailScreen = currentRoute.contains("DuaDetailRoute")
    val isFullPlayerScreen = currentRoute.contains("FullPlayerRoute")

    var showMoreSheet by remember { mutableStateOf(false) }
    val selectedTab = when {
        showMoreSheet -> MainNavTab.MORE
        currentRoute.contains("DuaLibraryRoute") -> MainNavTab.DUA
        currentRoute.contains("QuranRoute") -> MainNavTab.QURAN
        currentRoute.contains("AiChatRoute") -> MainNavTab.AI
        else -> MainNavTab.HOME
    }

    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    val startDestination: Any = remember(isRobolectric, openDuaIdRequest) {
        if (isRobolectric || !openDuaIdRequest.isNullOrBlank()) HomeRoute else SplashRoute
    }

    var bubbleHiddenForSession by remember { mutableStateOf(false) }
    var showChatSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showPlayerSettingsSheet by remember { mutableStateOf(false) }
    var hasSeenSuggestionCount by remember { mutableIntStateOf(0) }
    val assistantCount = remember(chatState.messages) {
        chatState.messages.count { it.role == "assistant" }
    }
    val hasNewSuggestion = !showChatSheet && assistantCount > hasSeenSuggestionCount && assistantCount > 0

    LaunchedEffect(openDuaIdRequest) {
        val targetId = openDuaIdRequest
        if (!targetId.isNullOrBlank()) {
            navController.navigate(DuaDetailRoute(targetId)) {
                launchSingleTop = true
                restoreState = false
            }
            onOpenDuaRequestHandled()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                enterTransition = {
                    if (animationsEnabled) {
                        slideInHorizontally(animationSpec = NAV_ENTER_SLIDE_SPEC) { it / 10 } +
                            fadeIn(animationSpec = NAV_FADE_SPEC)
                    } else {
                        EnterTransition.None
                    }
                },
                exitTransition = {
                    if (animationsEnabled) {
                        fadeOut(animationSpec = NAV_FADE_SPEC)
                    } else {
                        ExitTransition.None
                    }
                },
                popEnterTransition = {
                    if (animationsEnabled) {
                        slideInHorizontally(animationSpec = NAV_ENTER_SLIDE_SPEC) { -it / 10 } +
                            fadeIn(animationSpec = NAV_FADE_SPEC)
                    } else {
                        EnterTransition.None
                    }
                },
                popExitTransition = {
                    if (animationsEnabled) {
                        fadeOut(animationSpec = NAV_FADE_SPEC)
                    } else {
                        ExitTransition.None
                    }
                },
            ) {
                composable<SplashRoute> {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(HomeRoute) {
                                popUpTo(SplashRoute) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable<HomeRoute> {
                    val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()

                    HomeScreen(
                        state = state,
                        onNavigateCustomize = { navController.navigate(WidgetHubRoute) },
                        onNavigateLibrary = { navController.navigate(DuaLibraryRoute(favoritesOnly = false)) },
                        onNavigateFavorites = { navController.navigate(MyCollectionRoute) },
                        onNavigateQuran = { navController.navigate(QuranRoute) },
                        onNavigateSettings = { navController.navigate(SettingsRoute) },
                        onNavigateAiChat = {
                            hasSeenSuggestionCount = assistantCount
                            navController.navigate(AiChatRoute) {
                                popUpTo(HomeRoute) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenDuaDetail = { dua ->
                            vm.onDuaDetailOpened(dua)
                            navController.navigate(DuaDetailRoute(dua.id))
                        },
                        onCycleCardPage = { vm.setActiveCardPage((state.activeCardPage + 1) % 3) },
                        onSelectCardPage = vm::setActiveCardPage,
                        onLike = vm::likeCurrentDua,
                        onDislike = vm::dislikeCurrentDua,
                        onToggleFavorite = vm::toggleFavoriteCurrentDua,
                        onRefresh = { vm.refreshRecommendation(allowAi = true) },
                        onTranslateWithAi = vm::translateCurrentDuaWithAi,
                        onAddWidgetClick = { vm.requestAddWidgetToHomeScreen() },
                        onDismissPinDialog = vm::dismissManualPinDialog,
                        onClearBanner = vm::clearFeedbackBanner,
                        onDetailOpened = vm::onDuaDetailOpened,
                        onToggleFavoriteDua = vm::toggleFavoriteDua,
                        onConsumeDeepLinkDua = vm::consumeDeepLinkedDua,
                        playbackState = playbackState,
                        voiceSettings = voiceSettings,
                        onToggleAudio = { dua -> app.playbackManager.togglePlayPause(dua.id) },
                        onAutoPlayDua = { dua -> app.playbackManager.playDua(dua.id) },
                        onStopAudio = { app.playbackManager.stop() },
                        onSelectAudioSpeed = { speed ->
                            scope.launch {
                                app.prefsRepository.saveVoiceSettings(voiceSettings.copy(playbackSpeed = speed))
                            }
                        },
                        onSelectAudioRepeat = { count ->
                            scope.launch {
                                app.prefsRepository.saveVoiceSettings(voiceSettings.copy(repeatCount = count))
                            }
                        },
                        onDismissAiVoiceNote = {
                            scope.launch { app.prefsRepository.saveAiVoiceNoteSeen(true) }
                        },
                        onRefreshTimeScene = { vm.loadTimeScene(forceRefresh = true) },
                        onTimeSceneSuggestionClick = { suggestion ->
                            if (suggestion.actionType == com.example.domain.model.TimeSceneActionType.OPEN_DUA &&
                                !suggestion.duaId.isNullOrBlank()
                            ) {
                                vm.openDuaById(suggestion.duaId)
                            }
                        },
                    )
                }

                composable<WidgetHubRoute> {
                    val homeVm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app))
                    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
                    val settingsVm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
                    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
                    val manualPinnedDuaId by app.prefsRepository.manualPinnedDuaId.collectAsStateWithLifecycle(initialValue = null)
                    val activeDua = homeState.currentDua
                    val isCurrentDuaPinned = activeDua != null && manualPinnedDuaId == activeDua.id

                    WidgetHubScreen(
                        previewDua = activeDua,
                        refreshIntervalMinutes = settingsState.refreshIntervalMinutes,
                        isCurrentDuaPinned = isCurrentDuaPinned,
                        statusMessage = homeState.feedbackBanner ?: settingsState.statusMessage,
                        showManualPinDialog = homeState.showManualPinInstructions,
                        onBack = { navController.popBackStack() },
                        onOpenContent = { navController.navigate(WidgetCustomizeRoute(initialTab = "CONTENT")) },
                        onOpenDesign = { navController.navigate(WidgetCustomizeRoute(initialTab = "DESIGN")) },
                        onApplyRefreshInterval = settingsVm::applyRefreshInterval,
                        onTogglePinCurrentDua = {
                            scope.launch {
                                if (isCurrentDuaPinned || manualPinnedDuaId != null) {
                                    app.recommendationRepository.unpinManualDua()
                                } else if (activeDua != null && activeDua.isEffectivelyVerified) {
                                    app.recommendationRepository.pinManualDua(activeDua)
                                }
                                WidgetUpdater.updateAllWidgets(app, force = true)
                            }
                        },
                        onAddWidgetClick = { homeVm.requestAddWidgetToHomeScreen() },
                        onDismissPinDialog = homeVm::dismissManualPinDialog,
                        onClearStatus = {
                            homeVm.clearFeedbackBanner()
                            settingsVm.clearStatusMessage()
                        },
                    )
                }

                composable<WidgetCustomizeRoute> { entry ->
                    val route = entry.toRoute<WidgetCustomizeRoute>()
                    val vm: WidgetCustomizeViewModel = viewModel(factory = WidgetCustomizeViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()
                    LaunchedEffect(route.initialTab) {
                        val tab = when (route.initialTab.uppercase()) {
                            "DESIGN" -> CustomizeTab.DESIGN
                            "AI" -> CustomizeTab.AI
                            else -> CustomizeTab.CONTENT
                        }
                        vm.selectTab(tab)
                    }
                    WidgetCustomizeScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSelectTab = vm::selectTab,
                        onToggleShowArabic = vm::setShowArabic,
                        onToggleShowBengaliMeaning = vm::setShowBengaliMeaning,
                        onToggleShowPronunciation = vm::setShowBengaliPronunciation,
                        onToggleShowEnglish = vm::setShowEnglishTranslation,
                        onSelectFontFamily = vm::setFontFamily,
                        onSetTextSize = vm::setTextSize,
                        onSetArabicTextSize = vm::setArabicTextSize,
                        onSetFontWeight = vm::setFontWeight,
                        onSetIsItalic = vm::setIsItalic,
                        onSetLineSpacing = vm::setLineSpacingMultiplier,
                        onSetTextAlign = vm::setTextAlign,
                        onSetTextColor = vm::setTextColor,
                        onSetBackgroundType = vm::setBackgroundType,
                        onSetGradient = vm::setGradient,
                        onSetSolidColor = vm::setSolidColor,
                        onSetBackgroundAlpha = vm::setBackgroundAlpha,
                        onSetCornerRadius = vm::setCornerRadius,
                        onToggleShowTitle = { checked -> vm.updateDraft { it.copy(showTitle = checked) } },
                        onToggleShowCountdown = vm::setShowCountdown,
                        onSetBackgroundMode = vm::setBackgroundMode,
                        onSetDynamicBackgroundMode = vm::setDynamicBackgroundMode,
                        onSetAutoChangeBackgroundWithDua = vm::setAutoChangeBackgroundWithDua,
                        onSetManualCategory = vm::setManualCategory,
                        onSelectCatalogBackground = vm::selectAndApplyCatalogBackground,
                        onToggleBackgroundFavorite = vm::toggleBackgroundFavorite,
                        onPickRandomBackground = vm::pickRandomDynamicBackground,
                        onImportOnlineBackground = vm::importOnlineBackground,
                        onPickCustomImageUri = vm::importCustomBackgroundImage,
                        onSave = vm::saveAndApply,
                        onClearStatus = vm::clearStatusMessage,
                    )
                }

                composable<DuaDetailRoute> { entry ->
                    val route = entry.toRoute<DuaDetailRoute>()
                    val allDuas by app.duaRepository.allCatalogDuas.collectAsStateWithLifecycle(initialValue = emptyList())
                    val manualPinnedDuaId by app.prefsRepository.manualPinnedDuaId.collectAsStateWithLifecycle(initialValue = null)
                    val index = allDuas.indexOfFirst { it.id == route.duaId }
                    val dua = if (index >= 0) allDuas[index] else null
                    if (dua != null) {
                        val isPinnedToWidget = manualPinnedDuaId == dua.id
                        DuaDetailScreen(
                            dua = dua,
                            playbackState = playbackState,
                            voiceSettings = voiceSettings,
                            hasPrevious = index > 0,
                            hasNext = index in 0 until allDuas.lastIndex,
                            onBack = { navController.popBackStack() },
                            onToggleFavorite = {
                                scope.launch {
                                    app.duaRepository.toggleFavorite(dua)
                                    WidgetUpdater.updateAllWidgets(app)
                                }
                            },
                            onTogglePlayPause = { app.playbackManager.togglePlayPause(dua.id) },
                            onPrevious = {
                                if (index > 0) {
                                    navController.navigate(DuaDetailRoute(allDuas[index - 1].id)) {
                                        popUpTo(DuaDetailRoute(route.duaId)) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onNext = {
                                if (index in 0 until allDuas.lastIndex) {
                                    navController.navigate(DuaDetailRoute(allDuas[index + 1].id)) {
                                        popUpTo(DuaDetailRoute(route.duaId)) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onOpenQueue = { navController.navigate(DuaLibraryRoute(favoritesOnly = false)) },
                            isPinnedToWidget = isPinnedToWidget,
                            onPinToWidget = {
                                scope.launch {
                                    if (isPinnedToWidget) {
                                        app.recommendationRepository.unpinManualDua()
                                        WidgetUpdater.updateAllWidgets(app, force = true)
                                    } else if (dua.isEffectivelyVerified) {
                                        app.recommendationRepository.pinManualDua(dua)
                                        WidgetUpdater.updateAllWidgets(app, force = true)
                                    }
                                }
                            },
                            onTranslateWithAi = { lang ->
                                scope.launch {
                                    app.recommendationRepository.translateDuaOnDemand(dua, lang)
                                    WidgetUpdater.updateAllWidgets(app)
                                }
                            },
                        )
                    }
                }

                composable<DuaLibraryRoute> { entry ->
                    val route = entry.toRoute<DuaLibraryRoute>()
                    val vm: LibraryViewModel = viewModel(
                        factory = LibraryViewModel.factory(app, initialFavoritesOnly = route.favoritesOnly),
                    )
                    val state by vm.uiState.collectAsStateWithLifecycle()
                    DuaLibraryScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSearchQueryChange = vm::setSearchQuery,
                        onSelectCategory = vm::selectCategory,
                        onToggleFavoritesOnly = vm::setFavoritesOnly,
                        onClearFilters = vm::clearFilters,
                        onLoadNextPage = vm::loadNextPage,
                        onOpenDetail = { dua ->
                            navController.navigate(DuaDetailRoute(dua.id))
                        },
                        onCloseDetail = vm::closeDuaDetail,
                        onToggleFavorite = vm::toggleFavorite,
                        onPinToWidget = vm::pinDuaToHomeAndWidget,
                        onTranslateWithAi = vm::translateSelectedDuaWithAi,
                        onTriggerAiSearch = vm::triggerAiSearch,
                        onClearAiSearch = vm::clearAiSearch,
                        onRestoreVerifiedSeed = vm::restoreDefaultVerifiedDuas,
                        onClearStatus = vm::clearStatusMessage,
                        playbackState = playbackState,
                        voiceSettings = voiceSettings,
                        onToggleAudio = { dua -> app.playbackManager.togglePlayPause(dua.id) },
                        onStopAudio = { app.playbackManager.stop() },
                        onSelectAudioSpeed = { speed ->
                            scope.launch {
                                app.prefsRepository.saveVoiceSettings(voiceSettings.copy(playbackSpeed = speed))
                            }
                        },
                        onSelectAudioRepeat = { count ->
                            scope.launch {
                                app.prefsRepository.saveVoiceSettings(voiceSettings.copy(repeatCount = count))
                            }
                        },
                        onDismissAiVoiceNote = {
                            scope.launch { app.prefsRepository.saveAiVoiceNoteSeen(true) }
                        },
                    )
                }

                composable<MyCollectionRoute> {
                    val vm: MyCollectionViewModel = viewModel(factory = MyCollectionViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()
                    MyCollectionScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onOpenDuaDetail = { dua -> navController.navigate(DuaDetailRoute(dua.id)) },
                        onRemoveFavorite = vm::removeFavorite,
                        onSelectCollection = vm::selectCollection,
                        onCreateCollection = vm::createCollection,
                        onRenameCollection = vm::renameCollection,
                        onDeleteCollection = vm::deleteCollection,
                        onAddDuaToCollection = vm::addDuaToCollection,
                        onRemoveDuaFromCollection = vm::removeDuaFromCollection,
                        onMoveDuaToCollection = vm::moveDuaToCollection,
                        onClearStatus = vm::clearStatus,
                    )
                }

                composable<QuranRoute> {
                    val state by quranVm.listState.collectAsStateWithLifecycle()
                    QuranListScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSearchQueryChange = quranVm::setSearchQuery,
                        onSelectJuzFilter = quranVm::selectJuzFilter,
                        onJumpToJuz = { juz ->
                            scope.launch {
                                val (surah, ayah) = quranVm.findJuzStartLocation(juz)
                                navController.navigate(QuranReaderRoute(surahNumber = surah, startAyah = ayah))
                            }
                        },
                        onOpenSurah = { surah, startAyah ->
                            navController.navigate(QuranReaderRoute(surahNumber = surah, startAyah = startAyah))
                        },
                        onStartFullDownload = quranVm::startFullQuranDownload,
                        onCancelFullDownload = quranVm::cancelFullQuranDownload,
                        onClearStatus = quranVm::clearListStatus,
                    )
                }

                composable<QuranReaderRoute> { entry ->
                    val route = entry.toRoute<QuranReaderRoute>()
                    val state by quranVm.readerState.collectAsStateWithLifecycle()
                    LaunchedEffect(route.surahNumber) {
                        quranVm.openSurah(route.surahNumber)
                    }
                    QuranReaderScreen(
                        surahNumber = route.surahNumber,
                        initialAyahNumber = route.startAyah,
                        state = state,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onRetryLoadSurah = { quranVm.openSurah(route.surahNumber, forceRefresh = true) },
                        onPlayFromAyah = { ayahNum ->
                            app.playbackManager.skipToQuranAyah(route.surahNumber, ayahNum)
                        },
                        onToggleSurahPlayPause = {
                            app.playbackManager.toggleQuranSurahPlayPause(
                                route.surahNumber,
                                route.startAyah.coerceAtLeast(1),
                            )
                        },
                        onRetryAudio = { app.playbackManager.retryCurrentQuranAudio() },
                        onCycleRepeatMode = { nextMode ->
                            app.playbackManager.setQuranRepeatMode(nextMode)
                            quranVm.updateReaderSettings { it.copy(repeatMode = nextMode) }
                        },
                        onOpenSleepTimer = { showSleepTimerSheet = true },
                        onToggleBookmark = { ayahNum -> quranVm.toggleBookmark(route.surahNumber, ayahNum) },
                        onSaveLastRead = { ayahNum -> quranVm.saveLastRead(route.surahNumber, ayahNum) },
                        onUpdateReaderSettings = quranVm::updateReaderSettings,
                        onSelectReciter = quranVm::selectReciter,
                        onSelectBengaliTranslator = quranVm::selectBengaliTranslator,
                        onDownloadAudioOffline = quranVm::downloadCurrentSurahAudioOffline,
                        onDismissBnTtsHint = {
                            scope.launch { app.prefsRepository.saveQuranBnTtsHintSeen(true) }
                        },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onDismissNoBnVoiceBanner = { app.playbackManager.dismissNoBengaliVoiceBanner() },
                        onDownloadBengaliAudio = quranVm::downloadCurrentSurahBengaliAudio,
                        onClearStatus = quranVm::clearReaderStatus,
                    )
                }

                composable<FullPlayerRoute> {
                    FullPlayerScreen(
                        playbackState = playbackState,
                        voiceSettings = voiceSettings,
                        onBack = { navController.popBackStack() },
                        onTogglePlayPause = {
                            if (playbackState.isQuranMode) {
                                app.playbackManager.toggleQuranSurahPlayPause(
                                    playbackState.quranSurahNumber.coerceIn(1, 114),
                                    playbackState.quranAyahNumber.coerceAtLeast(1),
                                )
                            } else {
                                val duaId = playbackState.activeDuaId
                                if (!duaId.isNullOrBlank()) {
                                    app.playbackManager.togglePlayPause(duaId)
                                }
                            }
                        },
                        onPrevious = { app.playbackManager.skipPrevious() },
                        onNext = { app.playbackManager.skipNext() },
                        onCycleSpeed = {
                            val opts = VoiceSettings.SPEED_OPTIONS
                            val idx = opts.indexOfFirst { kotlin.math.abs(it - voiceSettings.playbackSpeed) < 0.02f }
                            val nextSpeed = opts[(idx + 1).coerceAtLeast(0) % opts.size]
                            scope.launch {
                                app.prefsRepository.saveVoiceSettings(voiceSettings.copy(playbackSpeed = nextSpeed))
                                app.playbackManager.reloadSettings(reciterChanged = false)
                            }
                        },
                        onCycleRepeat = {
                            if (playbackState.isQuranMode) {
                                val nextMode = when (playbackState.quranRepeatMode) {
                                    QuranRepeatMode.NONE -> QuranRepeatMode.AYAH
                                    QuranRepeatMode.AYAH -> QuranRepeatMode.SURAH
                                    QuranRepeatMode.SURAH -> QuranRepeatMode.NONE
                                }
                                app.playbackManager.setQuranRepeatMode(nextMode)
                            } else {
                                val opts = VoiceSettings.REPEAT_OPTIONS
                                val idx = opts.indexOfFirst { it == voiceSettings.repeatCount }
                                val nextCount = opts[(idx + 1).coerceAtLeast(0) % opts.size]
                                scope.launch {
                                    app.prefsRepository.saveVoiceSettings(voiceSettings.copy(repeatCount = nextCount))
                                    app.playbackManager.reloadSettings(reciterChanged = false)
                                }
                            }
                        },
                        onOpenSleepTimer = { showSleepTimerSheet = true },
                        onOpenPlaylist = {
                            if (playbackState.isQuranMode && playbackState.quranSurahNumber in 1..114) {
                                navController.navigate(
                                    QuranReaderRoute(
                                        surahNumber = playbackState.quranSurahNumber,
                                        startAyah = playbackState.quranAyahNumber.coerceAtLeast(1),
                                    ),
                                )
                            } else {
                                navController.navigate(DuaLibraryRoute(favoritesOnly = false))
                            }
                        },
                        onOpenPlayerSettings = { showPlayerSettingsSheet = true },
                        onStop = { app.playbackManager.stop() },
                        onSeekFraction = { frac ->
                            if (playbackState.isQuranMode && playbackState.quranAyahCount > 1) {
                                val target = (1 + (frac * (playbackState.quranAyahCount - 1)).toInt())
                                    .coerceIn(1, playbackState.quranAyahCount)
                                app.playbackManager.skipToQuranAyah(playbackState.quranSurahNumber, target)
                            }
                        },
                    )
                }

                composable<SettingsRoute> {
                    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()
                    SettingsScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSetThemeMode = vm::setThemeMode,
                        onApplyRefreshInterval = vm::applyRefreshInterval,
                        onClearIntervalError = vm::clearRefreshIntervalError,
                        onResetIntervalDefault = vm::resetRefreshIntervalToDefault,
                        onUpdateSleepSchedule = vm::updateSleepSchedule,
                        onResetSleepSchedule = vm::resetSleepSchedule,
                        onUpdateApiFields = { url, model, key, proto ->
                            vm.updateApiFields(baseUrl = url, modelName = model, apiKeyInput = key, protocol = proto)
                        },
                        onStartEditingApi = vm::startEditingApi,
                        onSaveApi = vm::saveApiConfiguration,
                        onTestApi = vm::testApiConnection,
                        onDeleteApi = vm::deleteApiConfiguration,
                        onResetLearnedPreferences = vm::resetLearnedPreferences,
                        onExportBackupToUri = vm::exportEncryptedBackupToUri,
                        onInspectBackupFromUri = vm::inspectBackupFromUri,
                        onConfirmRestoreBackup = vm::confirmRestoreBackup,
                        onDismissRestoreConfirmation = vm::dismissRestoreConfirmation,
                        onClearStatus = vm::clearStatusMessage,
                        onUpdateVoiceSettings = vm::updateVoiceSettings,
                        onClearAudioCache = vm::clearAudioCache,
                        onSetAiBubbleEnabled = vm::setAiBubbleEnabled,
                        onSetSleepTimerDefault = vm::setSleepTimerDefault,
                        onUpdateCloudVoiceFields = vm::updateCloudVoiceFields,
                        onSaveCloudVoiceConfig = vm::saveCloudVoiceConfig,
                        onClearCloudVoiceKey = vm::clearCloudVoiceKey,
                        onVerifyCloudVoices = vm::verifyCloudVoices,
                        onResetCloudVoiceUsage = vm::resetCloudVoiceUsage,
                        onTestBengaliVoice = vm::testBengaliVoice,
                        onUpdateHostedServerUrl = vm::updateHostedServerUrl,
                        onSaveHostedServerUrl = vm::saveHostedServerUrl,
                        onTestHostedServer = vm::testHostedServer,
                        onLoadMp3QuranReciters = vm::loadMp3QuranRecitersIfNeeded,
                        onOpenWidgetHub = { navController.navigate(WidgetHubRoute) },
                    )
                }

                composable<AppearanceRoute> {
                    val allDuas by app.duaRepository.allCatalogDuas.collectAsStateWithLifecycle(initialValue = emptyList())
                    val sampleDua = remember(allDuas) { allDuas.firstOrNull() }
                    AppearanceScreen(
                        themeMode = themeMode,
                        accentColor = accentColor,
                        fontScale = appFontScale,
                        onBack = { navController.popBackStack() },
                        onSelectThemeMode = { mode ->
                            scope.launch { app.prefsRepository.saveThemeMode(mode) }
                        },
                        onSelectAccentColor = { color ->
                            scope.launch { app.prefsRepository.saveAccentColor(color) }
                        },
                        onChangeFontScale = { scale ->
                            scope.launch { app.prefsRepository.saveAppFontScale(scale) }
                        },
                        previewArabic = sampleDua?.arabicText,
                        previewBengali = sampleDua?.bengaliMeaning,
                    )
                }

                composable<AiChatRoute> {
                    AiChatScreen(
                        state = chatState,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onSendMessage = chatVm::sendMessage,
                        onUndoAction = chatVm::undoAction,
                        onAddMemory = chatVm::addMemoryManual,
                        onUpdateMemory = chatVm::updateMemory,
                        onDeleteMemory = chatVm::deleteMemory,
                        onClearAllMemories = chatVm::clearAllMemories,
                        onClearChat = chatVm::clearChat,
                        onClearStatus = chatVm::clearStatusMessage,
                        onToggleWebSearch = chatVm::toggleWebSearch,
                        inBottomNavTab = true,
                    )
                }
            }

            // 5-item Bottom Navigation Bar (Home, Dua, Quran, AI, More)
            // Hide while IME keyboard is open on AI Chat so the input bar sits flush above the keyboard.
            val imeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
            val hideBottomNavForIme = currentRoute.contains("AiChatRoute") && imeVisible
            if (isTopLevelTab && !hideBottomNavForIme) {
                AppBottomNavBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        when (tab) {
                            MainNavTab.HOME -> {
                                showMoreSheet = false
                                if (!currentRoute.contains("HomeRoute")) {
                                    navController.navigate(HomeRoute) {
                                        popUpTo(HomeRoute) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            }
                            MainNavTab.DUA -> {
                                showMoreSheet = false
                                if (!currentRoute.contains("DuaLibraryRoute")) {
                                    navController.navigate(DuaLibraryRoute(favoritesOnly = false)) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            MainNavTab.QURAN -> {
                                showMoreSheet = false
                                if (!currentRoute.contains("QuranRoute")) {
                                    navController.navigate(QuranRoute) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            MainNavTab.AI -> {
                                showMoreSheet = false
                                hasSeenSuggestionCount = assistantCount
                                if (!currentRoute.contains("AiChatRoute")) {
                                    navController.navigate(AiChatRoute) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            MainNavTab.MORE -> {
                                showMoreSheet = true
                            }
                        }
                    },
                )
            }
        }

        val playerOverlayVisible = !isSplashScreen && !isQuranReaderScreen && !isDuaDetailScreen && !isFullPlayerScreen &&
            (playbackState.isActive || playbackState.audioUnavailable)
        val aiBubbleVisible = bubbleSettings.enabled && !bubbleHiddenForSession && isBubbleScreen && !showChatSheet
        val bubbleBottomExclusion = if (isTopLevelTab) 72.dp else 0.dp

        // In-app floating AI bubble overlay coordinated with BubbleLayoutManager
        FloatingAiBubbleOverlay(
            visible = aiBubbleVisible,
            initialEdgeRight = bubbleSettings.edgeRight,
            initialYFraction = bubbleSettings.yFraction,
            hasNewSuggestion = hasNewSuggestion,
            onTap = {
                hasSeenSuggestionCount = assistantCount
                showChatSheet = true
            },
            onHideUntilNextLaunch = {
                bubbleHiddenForSession = true
            },
            onPositionCommitted = { edgeRight, yFraction ->
                scope.launch {
                    app.prefsRepository.saveAiBubblePosition(edgeRight, yFraction)
                }
            },
            playerBubbleVisible = playerOverlayVisible,
            playerEdgeRight = playerBubbleSettings.edgeRight,
            playerYFraction = playerBubbleSettings.yFraction,
            bottomExclusionDp = bubbleBottomExclusion,
        )

        // Floating Bubble Player overlay (hidden on screens with full player bars)
        FloatingPlayerBubbleOverlay(
            playbackState = playbackState,
            initialEdgeRight = playerBubbleSettings.edgeRight,
            initialYFraction = playerBubbleSettings.yFraction,
            aiBubbleVisible = aiBubbleVisible,
            aiEdgeRight = bubbleSettings.edgeRight,
            aiYFraction = bubbleSettings.yFraction,
            onTogglePlayPause = {
                if (playbackState.isQuranMode) {
                    app.playbackManager.toggleQuranSurahPlayPause(
                        playbackState.quranSurahNumber.coerceIn(1, 114),
                        playbackState.quranAyahNumber.coerceAtLeast(1),
                    )
                } else {
                    val duaId = playbackState.activeDuaId
                    if (!duaId.isNullOrBlank()) {
                        app.playbackManager.togglePlayPause(duaId)
                    }
                }
            },
            onPrevious = { app.playbackManager.skipPrevious() },
            onNext = { app.playbackManager.skipNext() },
            onOpenSettings = { showPlayerSettingsSheet = true },
            onRetry = { app.playbackManager.retryCurrentQuranAudio() },
            onStop = { app.playbackManager.stop() },
            onPositionCommitted = { edgeRight, yFraction ->
                scope.launch {
                    app.prefsRepository.savePlayerBubblePosition(edgeRight, yFraction)
                }
            },
            overrideVisible = playerOverlayVisible,
            bottomExclusionDp = bubbleBottomExclusion,
            onOpenFullPlayer = { navController.navigate(FullPlayerRoute) },
        )

        if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                MoreMenuSheetContent(
                    onOpenCollection = {
                        showMoreSheet = false
                        navController.navigate(MyCollectionRoute)
                    },
                    onOpenWidget = {
                        showMoreSheet = false
                        navController.navigate(WidgetHubRoute)
                    },
                    onOpenAppearance = {
                        showMoreSheet = false
                        navController.navigate(AppearanceRoute)
                    },
                    onOpenSettings = {
                        showMoreSheet = false
                        navController.navigate(SettingsRoute)
                    },
                )
            }
        }

        if (showChatSheet) {
            AiChatModalSheet(
                state = chatState,
                onDismiss = {
                    hasSeenSuggestionCount = assistantCount
                    showChatSheet = false
                },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onSendMessage = chatVm::sendMessage,
                onRetryLastMessage = chatVm::retryLastMessage,
                onUndoAction = chatVm::undoAction,
                onAddMemory = chatVm::addMemoryManual,
                onUpdateMemory = chatVm::updateMemory,
                onDeleteMemory = chatVm::deleteMemory,
                onClearAllMemories = chatVm::clearAllMemories,
                onClearChat = chatVm::clearChat,
                onClearStatus = chatVm::clearStatusMessage,
            )
        }

        if (showPlayerSettingsSheet) {
            PlayerSettingsModalSheet(
                voiceSettings = voiceSettings,
                sleepTimerOptionKey = playbackState.sleepTimerOptionKey,
                sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                sleepTimerSurahsRemaining = playbackState.sleepTimerSurahsRemaining,
                onUpdateVoiceSettings = { updated, reciterChanged ->
                    val translatorChanged = updated.bengaliTranslatorId != voiceSettings.bengaliTranslatorId
                    scope.launch {
                        app.prefsRepository.saveVoiceSettings(updated)
                        if (translatorChanged) {
                            quranVm.selectBengaliTranslator(updated.bengaliTranslatorId)
                        }
                        app.playbackManager.reloadSettings(reciterChanged = reciterChanged)
                    }
                },
                onOpenSleepTimer = { showSleepTimerSheet = true },
                onDismiss = { showPlayerSettingsSheet = false },
                currentBengaliLabelBn = playbackState.quranBengaliLabelBn,
                onTestBengaliVoice = { app.playbackManager.testBengaliVoice() },
                onOpenCloudVoiceSettings = { navController.navigate(SettingsRoute) },
            )
        }

        if (showSleepTimerSheet) {
            SleepTimerModalSheet(
                activeOptionKey = playbackState.sleepTimerOptionKey,
                remainingMs = playbackState.sleepTimerRemainingMs,
                surahsRemaining = playbackState.sleepTimerSurahsRemaining,
                lastChosenKey = sleepTimerLastChosenKey,
                onSelectOption = { option -> app.playbackManager.setSleepTimer(option) },
                onDismiss = { showSleepTimerSheet = false },
            )
        }
    }
}

@Composable
private fun MoreMenuSheetContent(
    onOpenCollection: () -> Unit,
    onOpenWidget: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
            .navigationBarsPadding()
            .testTag("more_menu_sheet"),
    ) {
        Text(
            text = "আরও",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        MoreSheetRow(
            icon = Icons.Outlined.BookmarkBorder,
            title = "আমার সংগ্রহ",
            subtitle = "প্রিয় দোয়া ও নিজস্ব তালিকা",
            onClick = onOpenCollection,
            testTag = "more_menu_collection",
        )
        HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))
        MoreSheetRow(
            icon = Icons.Outlined.GridView,
            title = "উইজেট",
            subtitle = "ডিজাইন, কনটেন্ট ও আপডেট সময়",
            onClick = onOpenWidget,
            testTag = "more_menu_widget",
        )
        HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))
        MoreSheetRow(
            icon = Icons.Outlined.Palette,
            title = "চেহারার ধরন",
            subtitle = "থিম, অ্যাকসেন্ট রং ও ফন্ট সাইজ",
            onClick = onOpenAppearance,
            testTag = "more_menu_appearance",
        )
        HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))
        MoreSheetRow(
            icon = Icons.Outlined.Settings,
            title = "সেটিংস",
            subtitle = "বিজ্ঞপ্তি, অডিও, AI ও ব্যাকআপ",
            onClick = onOpenSettings,
            testTag = "more_menu_settings",
        )
    }
}

@Composable
private fun MoreSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}
