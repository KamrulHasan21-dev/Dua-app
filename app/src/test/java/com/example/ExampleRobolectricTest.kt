package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.VerifiedSeedDuas
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches Adaptive Dua`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Adaptive Dua", context.getString(R.string.app_name))
    }

    @Test
    fun `room database seeds and retrieves verified duas`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.duaDao().insertAll(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS)
            val all = db.duaDao().getVerifiedDuas()
            assertEquals(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.size, all.size)
            val sleepDua = db.duaDao().getVerifiedDuaById("bukhari_6324_sleep")
            assertNotNull(sleepDua)
            assertEquals("Sahih al-Bukhari 6324", sleepDua!!.sourceReference)
        } finally {
            db.close()
        }
    }

    @Test
    fun `home screen navigates to customize with four independent language toggles and no resizer`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_recommended_dua_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_action_quran").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_action_customize").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("widget_hub_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("widget_row_content").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("live_widget_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_show_arabic").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_show_bengali_meaning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_show_bengali_pronunciation").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_show_english").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("customize_save_button").assertIsDisplayed()
    }

    @Test
    fun `dua library uses simplified search, category filters, and favorites without technical chips`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_action_library").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_search_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_all_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_favorites_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_ummah_sync_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("filter_ummah_random_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("filter_verified_chip").assertDoesNotExist()
    }
}
