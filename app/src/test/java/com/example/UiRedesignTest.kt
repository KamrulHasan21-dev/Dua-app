package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaCollectionEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.repository.CollectionRepository
import com.example.data.repository.CollectionWithCount
import com.example.ui.navigation.AdaptiveDuaNavGraph
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.MyCollectionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppAccentColor
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.MyCollectionUiState
import com.example.ui.viewmodel.SettingsUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiRedesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `bottom navigation switches across Home Dua Quran AI and More sheet`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
                AdaptiveDuaNavGraph()
            }
        }
        composeTestRule.waitForIdle()

        // Start on Home
        composeTestRule.onNodeWithTag("home_recommended_dua_card").assertIsDisplayed()

        // Dua tab -> Dua Library
        composeTestRule.onNodeWithTag("nav_tab_dua").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("filter_all_chip").assertIsDisplayed()

        // Quran tab -> Quran Home
        composeTestRule.onNodeWithTag("nav_tab_quran").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_quran").assertIsDisplayed()

        // AI tab -> Full AI Chat screen (Screen 7)
        composeTestRule.onNodeWithTag("nav_tab_ai").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_welcome_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_chat_input").assertIsDisplayed()

        // More tab -> Modal sheet with 4 entries
        composeTestRule.onNodeWithTag("nav_tab_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_menu_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_menu_collection").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_menu_widget").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_menu_appearance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("more_menu_settings").assertIsDisplayed()

        // Tap Appearance from More sheet
        composeTestRule.onNodeWithTag("more_menu_appearance").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_card_light").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accent_circle_blue").assertIsDisplayed()
        composeTestRule.onNodeWithTag("appearance_font_slider").assertIsDisplayed()
    }

    @Test
    fun `accent color switching updates MaterialTheme primary and persists in DataStore`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AdaptiveDuaApplication>()
        val prefs = app.prefsRepository
        prefs.saveAccentColor(AppAccentColor.GREEN)

        var activeAccent by mutableStateOf(AppAccentColor.GREEN)
        var observedPrimary: Color? = null

        composeTestRule.setContent {
            AdaptiveDuaTheme(
                themeMode = AppThemeMode.LIGHT,
                accentColor = activeAccent,
            ) {
                observedPrimary = MaterialTheme.colorScheme.primary
                AppearanceScreen(
                    themeMode = AppThemeMode.LIGHT,
                    accentColor = activeAccent,
                    fontScale = 1.0f,
                    onBack = {},
                    onSelectThemeMode = {},
                    onSelectAccentColor = { next ->
                        activeAccent = next
                    },
                    onChangeFontScale = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(AppAccentColor.GREEN.lightPrimary, observedPrimary)

        composeTestRule.onNodeWithTag("accent_circle_blue").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppAccentColor.BLUE, activeAccent)
        assertEquals(AppAccentColor.BLUE.lightPrimary, observedPrimary)

        composeTestRule.onNodeWithTag("accent_circle_orange").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppAccentColor.ORANGE.lightPrimary, observedPrimary)

        // Verify DataStore persistence round-trip
        prefs.saveAccentColor(AppAccentColor.PURPLE)
        assertEquals(AppAccentColor.PURPLE, prefs.accentColor.first())
    }

    @Test
    fun `collection create rename and delete flow works in UI and Room v10`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = CollectionRepository(db.collectionDao())
            var uiState by mutableStateOf(MyCollectionUiState())

            suspend fun syncState() {
                val cols = repo.collectionsWithCounts.first()
                uiState = uiState.copy(collections = cols)
            }

            composeTestRule.setContent {
                AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
                    MyCollectionScreen(
                        state = uiState,
                        onBack = {},
                        onOpenDuaDetail = {},
                        onRemoveFavorite = {},
                        onSelectCollection = { id -> uiState = uiState.copy(selectedCollectionId = id) },
                        onCreateCollection = { name ->
                            runBlocking {
                                repo.createCollection(name)
                                syncState()
                            }
                        },
                        onRenameCollection = { id, newName ->
                            runBlocking {
                                repo.renameCollection(id, newName)
                                syncState()
                            }
                        },
                        onDeleteCollection = { id ->
                            runBlocking {
                                repo.deleteCollection(id)
                                syncState()
                            }
                        },
                        onAddDuaToCollection = { _, _ -> },
                        onRemoveDuaFromCollection = { _, _ -> },
                        onMoveDuaToCollection = { _, _, _ -> },
                        onClearStatus = {},
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Switch to Collections tab
            composeTestRule.onNodeWithTag("collection_tab_groups").performClick()
            composeTestRule.waitForIdle()

            // CREATE
            composeTestRule.onNodeWithTag("create_collection_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("collection_name_input").performTextInput("সকালের জিকির")
            composeTestRule.onNodeWithTag("collection_name_confirm_button").performClick()
            composeTestRule.waitForIdle()

            val created = repo.collectionsWithCounts.first()
            assertEquals(1, created.size)
            assertEquals("সকালের জিকির", created.first().collection.name)

            // RENAME
            composeTestRule.onNodeWithTag("custom_collection_menu_সকালের জিকির").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("collection_rename_option").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("collection_name_input").performTextClearance()
            composeTestRule.onNodeWithTag("collection_name_input").performTextInput("রাতের আমল")
            composeTestRule.onNodeWithTag("collection_name_confirm_button").performClick()
            composeTestRule.waitForIdle()

            val renamed = repo.collectionsWithCounts.first()
            assertEquals(1, renamed.size)
            assertEquals("রাতের আমল", renamed.first().collection.name)

            // DELETE
            composeTestRule.onNodeWithTag("custom_collection_menu_রাতের আমল").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("collection_delete_option").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("collection_delete_confirm_button").performClick()
            composeTestRule.waitForIdle()

            assertTrue(repo.collectionsWithCounts.first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `settings screen shows exact 6 reference rows with no manual sync or data source links`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
                SettingsScreen(
                    state = SettingsUiState(),
                    onBack = {},
                    onSetThemeMode = {},
                    onUpdateApiFields = { _, _, _, _ -> },
                    onStartEditingApi = {},
                    onSaveApi = {},
                    onTestApi = {},
                    onDeleteApi = {},
                    onResetLearnedPreferences = {},
                    onExportBackupToUri = { _, _, _ -> },
                    onInspectBackupFromUri = { _, _ -> },
                    onConfirmRestoreBackup = {},
                    onDismissRestoreConfirmation = {},
                    onClearStatus = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_row_notifications").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_row_audio").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_row_ai").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_row_widget").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_row_backup").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_row_about").performScrollTo().assertIsDisplayed()

        // Ensure manual sync/data-source controls are absent
        composeTestRule.onNodeWithTag("settings_open_dua_collection_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_sync_sources_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_import_json_button").assertDoesNotExist()
    }
}
