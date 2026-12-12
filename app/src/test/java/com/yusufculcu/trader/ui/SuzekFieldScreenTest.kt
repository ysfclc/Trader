package com.yusufculcu.trader.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.data.TraderDatabase
import com.yusufculcu.trader.ui.theme.TraderTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SuzekFieldScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repository = SuzekRepository(database)

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun fieldShowsPlainLineNextStepAndCanAddEntity() {
        composeRule.setContent {
            TraderTheme {
                SuzekFieldScreen(repository = repository)
            }
        }
        composeRule.onNodeWithTag("field-screen").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Someone is looking for something. Someone is offering something. SUZEK finds both."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("field-next-step").assertIsDisplayed()
        composeRule.onNodeWithTag("field-add-entity").performClick()
        composeRule.onNodeWithTag("field-entity-name").performTextInput("First Source Recycler")
        composeRule.onNodeWithText("First source").performClick()
        composeRule.onNodeWithTag("field-entity-save").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { repository.observeEntities().first().isNotEmpty() }
        }
        val entities = runBlocking { repository.observeEntities().first() }
        assertEquals(1, entities.size)
        assertEquals("First Source Recycler", entities.single().displayName)
        assertEquals("FIRST_SOURCE", entities.single().sourcePosition)
        assertTrue(runBlocking { repository.observeSourceInstances().first().isNotEmpty() })
    }
}
