package com.example.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AdaptiveDuaApplication
import com.example.ui.components.AiChatModalSheet
import com.example.ui.components.AppBottomNavBar
import com.example.ui.components.FloatingAiBubbleOverlay
import com.example.ui.components.FloatingPlayerBubbleOverlay
import com.example.ui.components.MainNavTab
import com.example.ui.components.PlayerSettingsModalSheet
import com.example.ui.components.SleepTimerModalSheet
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.DuaCollectionScreen
import com.example.ui.screens.DuaLibraryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.QuranListScreen
import com.example.ui.screens.QuranReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WidgetCustomizeScreen
import com.example.ui.theme.NAV_ENTER_SLIDE_SPEC
import com.example.ui.theme.NAV_FADE_SPEC
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.AiChatViewModel
import com.example.ui.viewmodel.DuaCollectionViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.WidgetCustomizeViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object WidgetCustomizeRoute

@Serializable
data class DuaLibraryRoute(val favoritesOnly: Boolean = false)

@Serializable
data object QuranRoute

@Serializable
data class QuranReaderRoute(val surahNumber: Int, val startAyah: Int = 1)

@Serializable
data object SettingsRoute

@Serializable
data object AiChatRoute

@Serializable
data object DuaCollectionRoute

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
        initialValue = com.example.data.local.prefs.VoiceSettings(),
    )
    val bubbleSettings by app.prefsRepository.aiBubbleSettings.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.prefs.AiBubbleSettings(),
    )
    val playerBubbleSettings by app.prefsRepository.playerBubbleSettings.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.prefs.PlayerBubbleSettings(),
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
    val isBubbleScreen = currentRoute.contains("HomeRoute") || currentRoute.contains("DuaLibraryRoute")
    val isTopLevelTab = currentRoute.contains("HomeRoute") ||
        currentRoute.contains("DuaLibraryRoute") ||
        currentRoute.contains("QuranRoute")
    val selectedTab = when {
        currentRoute.contains("DuaLibraryRoute") -> MainNavTab.DUA
        currentRoute.contains("QuranRoute") -> MainNavTab.QURAN
        else -> MainNavTab.HOME
    }
    val isQuranReaderScreen = currentRoute.contains("QuranReaderRoute")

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
        if (!openDuaIdRequest.isNullOrBlank()) {
            navController.popBackStack(HomeRoute, inclusive = false)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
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
                composable<HomeRoute> {
                    val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(openDuaIdRequest) {
                        val targetId = openDuaIdRequest
                        if (!targetId.isNullOrBlank()) {
                            vm.openDuaById(targetId)
                            onOpenDuaRequestHandled()
                        }
                    }

                    HomeScreen(
                        state = state,
                        onNavigateCustomize = { navController.navigate(WidgetCustomizeRoute) },
                        onNavigateLibrary = { navController.navigate(DuaLibraryRoute(favoritesOnly = false)) },
                        onNavigateFavorites = { navController.navigate(DuaLibraryRoute(favoritesOnly = true)) },
                        onNavigateSettings = { navController.navigate(SettingsRoute) },
                        onNavigateAiChat = {
                            hasSeenSuggestionCount = assistantCount
                            showChatSheet = true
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
                    )
                }

                composable<WidgetCustomizeRoute> {
                    val vm: WidgetCustomizeViewModel = viewModel(factory = WidgetCustomizeViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()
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
                        onOpenDetail = vm::openDuaDetail,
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

                composable<QuranRoute> {
                    val state by quranVm.listState.collectAsStateWithLifecycle()
                    QuranListScreen(
                        state = state,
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
                        onSyncUmmahApi = { vm.syncUmmahApi(force = true) },
                        onOpenDuaCollection = { navController.navigate(DuaCollectionRoute) },
                        onSyncOnlineSource = vm::syncOnlineSource,
                        onImportJsonUri = vm::importVerifiedJsonFromUri,
                        onAddUserDua = vm::addUserDua,
                        onRestoreVerifiedSeed = vm::restoreDefaultVerifiedDuas,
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
                    )
                }

                composable<DuaCollectionRoute> {
                    val vm: DuaCollectionViewModel = viewModel(factory = DuaCollectionViewModel.factory(app))
                    val state by vm.uiState.collectAsStateWithLifecycle()
                    DuaCollectionScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onSyncNow = vm::syncAllNow,
                        onClearStatus = vm::clearStatusMessage,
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
                    )
                }
            }

            // Bottom Navigation Bar (হোম, দোয়া, কুরআন)
            if (isTopLevelTab) {
                AppBottomNavBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        when (tab) {
                            MainNavTab.HOME -> {
                                if (selectedTab != MainNavTab.HOME) {
                                    navController.navigate(HomeRoute) {
                                        popUpTo(HomeRoute) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            }
                            MainNavTab.DUA -> {
                                if (selectedTab != MainNavTab.DUA) {
                                    navController.navigate(DuaLibraryRoute(favoritesOnly = false)) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            MainNavTab.QURAN -> {
                                if (selectedTab != MainNavTab.QURAN) {
                                    navController.navigate(QuranRoute) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }

        // In-app floating AI bubble overlay (shown ONLY on Home and Library, hidden when chat sheet is open)
        val aiBubbleVisible = bubbleSettings.enabled && !bubbleHiddenForSession && isBubbleScreen && !showChatSheet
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
        )

        // Floating Bubble Player overlay (replaces card/bar mini-player completely; no band/scrim behind it)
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
            overrideVisible = !isQuranReaderScreen && (playbackState.isActive || playbackState.audioUnavailable),
        )

        if (showChatSheet) {
            AiChatModalSheet(
                state = chatState,
                onDismiss = {
                    hasSeenSuggestionCount = assistantCount
                    showChatSheet = false
                },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onSendMessage = chatVm::sendMessage,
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
