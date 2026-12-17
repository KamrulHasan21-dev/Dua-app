package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AdaptiveDuaApplication
import com.example.ui.screens.DuaLibraryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WidgetCustomizeScreen
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.WidgetCustomizeViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object WidgetCustomizeRoute

@Serializable
data class DuaLibraryRoute(val favoritesOnly: Boolean = false)

@Serializable
data object SettingsRoute

@Composable
fun AdaptiveDuaNavGraph() {
    val navController = rememberNavController()
    val app = LocalContext.current.applicationContext as AdaptiveDuaApplication

    NavHost(
        navController = navController,
        startDestination = HomeRoute,
    ) {
        composable<HomeRoute> {
            val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app))
            val state by vm.uiState.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                onNavigateCustomize = { navController.navigate(WidgetCustomizeRoute) },
                onNavigateLibrary = { navController.navigate(DuaLibraryRoute(favoritesOnly = false)) },
                onNavigateFavorites = { navController.navigate(DuaLibraryRoute(favoritesOnly = true)) },
                onNavigateSettings = { navController.navigate(SettingsRoute) },
                onCycleCardPage = { vm.setActiveCardPage((state.activeCardPage + 1) % 3) },
                onSelectCardPage = vm::setActiveCardPage,
                onLike = vm::likeCurrentDua,
                onDislike = vm::dislikeCurrentDua,
                onToggleFavorite = vm::toggleFavoriteCurrentDua,
                onRefresh = { vm.refreshRecommendation(allowAi = true) },
                onAddWidgetClick = vm::requestAddWidgetToHomeScreen,
                onDismissPinDialog = vm::dismissManualPinDialog,
                onClearBanner = vm::clearFeedbackBanner,
                onDetailOpened = vm::onDuaDetailOpened,
            )
        }

        composable<WidgetCustomizeRoute> {
            val vm: WidgetCustomizeViewModel = viewModel(factory = WidgetCustomizeViewModel.factory(app))
            val state by vm.uiState.collectAsStateWithLifecycle()
            WidgetCustomizeScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSelectTab = vm::selectTab,
                onSelectLanguage = vm::setLanguageMode,
                onSelectFontFamily = vm::setFontFamily,
                onSetTextSize = vm::setTextSize,
                onSetArabicTextSize = vm::setArabicTextSize,
                onSetFontWeight = vm::setFontWeight,
                onSetTextAlign = vm::setTextAlign,
                onSetTextColor = vm::setTextColor,
                onSetBackgroundType = vm::setBackgroundType,
                onSetGradient = vm::setGradient,
                onSetSolidColor = vm::setSolidColor,
                onSetBackgroundAlpha = vm::setBackgroundAlpha,
                onSetCornerRadius = vm::setCornerRadius,
                onSetSizePreset = vm::setSizePreset,
                onSetPreviewDimensions = vm::setPreviewDimensions,
                onToggleShowArabic = { checked -> vm.updateDraft { it.copy(showArabic = checked) } },
                onToggleShowPronunciation = { checked -> vm.updateDraft { it.copy(showBengaliPronunciation = checked) } },
                onToggleShowMeaning = { checked -> vm.updateDraft { it.copy(showBengaliMeaning = checked) } },
                onToggleShowEnglish = { checked -> vm.updateDraft { it.copy(showEnglishTranslation = checked) } },
                onToggleShowTitle = { checked -> vm.updateDraft { it.copy(showTitle = checked) } },
                onSetBackgroundMode = vm::setBackgroundMode,
                onSetDynamicBackgroundMode = vm::setDynamicBackgroundMode,
                onSetAutoChangeBackgroundWithDua = vm::setAutoChangeBackgroundWithDua,
                onSetManualCategory = vm::setManualCategory,
                onSetRefreshInterval = vm::setRefreshIntervalMinutes,
                onToggleAiEnabled = vm::toggleAiEnabled,
                onTogglePersonalization = vm::togglePersonalization,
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
                onToggleVerifiedOnly = vm::setVerifiedOnlyFilter,
                onLoadNextPage = vm::loadNextPage,
                onOpenDetail = vm::openDuaDetail,
                onCloseDetail = vm::closeDuaDetail,
                onToggleFavorite = vm::toggleFavorite,
                onPinToWidget = vm::pinDuaToHomeAndWidget,
                onAddUserDua = vm::addUserDua,
                onSyncOnlineSource = vm::syncOnlineSource,
                onSyncUmmahApi = { vm.syncWithUmmahApi(force = true) },
                onSearchUmmahApi = vm::searchUmmahApi,
                onFetchRandomUmmahDua = vm::fetchRandomUmmahDua,
                onImportJsonUri = vm::importVerifiedJsonFromUri,
                onRestoreVerifiedSeed = vm::restoreDefaultVerifiedDuas,
                onClearStatus = vm::clearStatusMessage,
            )
        }

        composable<SettingsRoute> {
            val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
            val libVm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(app))
            val state by vm.uiState.collectAsStateWithLifecycle()
            SettingsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSetThemeMode = vm::setThemeMode,
                onUpdateApiFields = { url, model, key, proto ->
                    vm.updateApiFields(baseUrl = url, modelName = model, apiKeyInput = key, protocol = proto)
                },
                onStartEditingApi = vm::startEditingApi,
                onSaveApi = vm::saveApiConfiguration,
                onTestApi = vm::testApiConnection,
                onDeleteApi = vm::deleteApiConfiguration,
                onToggleAiEnabled = vm::toggleAiEnabled,
                onTogglePersonalization = vm::togglePersonalization,
                onSetBackgroundMode = vm::setBackgroundMode,
                onToggleChangeDuaOnAppOpen = vm::toggleChangeDuaOnAppOpen,
                onToggleBedtimeProtection = vm::toggleBedtimeProtection,
                onToggleBedtimeOverride = vm::toggleBedtimeOverride,
                onUpdateBedtimeWindow = vm::updateBedtimeWindow,
                onApplyRecommendedBedtimeHours = vm::applyAiRecommendedBedtimeHours,
                onClearCustomBedtimeSchedule = vm::clearCustomBedtimeSchedule,
                onSelectBedtimeDua = vm::selectBedtimeDua,
                onUpdatePersonalContext = vm::updatePersonalContextFields,
                onSavePersonalContext = vm::savePersonalContext,
                onClearPersonalContext = vm::clearPersonalContext,
                onResetLearnedPreferences = vm::resetLearnedPreferences,
                onClearAllLibraryData = libVm::clearAllLibraryData,
                onExportBackupToUri = vm::exportEncryptedBackupToUri,
                onInspectBackupFromUri = vm::inspectBackupFromUri,
                onConfirmRestoreBackup = vm::confirmRestoreBackup,
                onDismissRestoreConfirmation = vm::dismissRestoreConfirmation,
                onClearStatus = vm::clearStatusMessage,
            )
        }
    }
}
