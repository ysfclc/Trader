package com.yusufculcu.trader.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yusufculcu.trader.TraderApplication
import com.yusufculcu.trader.agent.AgentEffectClass
import com.yusufculcu.trader.agent.AgentOperatorController
import com.yusufculcu.trader.agent.AgentRunState
import com.yusufculcu.trader.agent.AgentRunStatus
import com.yusufculcu.trader.agent.AgentStepRecord
import com.yusufculcu.trader.agent.AgentStepStatus
import com.yusufculcu.trader.ai.TraderModelStore
import com.yusufculcu.trader.data.RoomAgentJournal
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.data.TraderDatabase
import com.yusufculcu.trader.ui.theme.TraderTheme
import com.yusufculcu.trader.viewmodel.TraderViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OperateNavigationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
        .allowMainThreadQueries().build()

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun fiveDestinationsKeepEverySurfaceReachable() {
        val application = context.applicationContext as TraderApplication
        val viewModel = TraderViewModel(application.repository)
        composeRule.setContent {
            TraderTheme {
                TraderApp(viewModel = viewModel)
            }
        }
        // Exactly the five consolidated destinations, Operate first.
        listOf("tab-operate", "tab-discover", "tab-work", "tab-live", "tab-more").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
        composeRule.onNodeWithTag("operate-screen").assertIsDisplayed()
        composeRule.onNodeWithTag("operate-needs-you").assertIsDisplayed()

        // Work keeps Pipeline, Inbox and Sourcing as filtered views.
        composeRule.onNodeWithTag("tab-work").performClick()
        composeRule.onNodeWithTag("tab-pipeline").assertIsDisplayed()
        composeRule.onNodeWithTag("tab-inbox").assertIsDisplayed()
        composeRule.onNodeWithTag("tab-sourcing").assertIsDisplayed()

        // Live keeps Browser and Activity.
        composeRule.onNodeWithTag("tab-live").performClick()
        composeRule.onNodeWithTag("tab-browser").assertIsDisplayed()
        composeRule.onNodeWithTag("tab-activity").assertIsDisplayed()

        // More keeps Field graph, Models and backup without dead ends.
        composeRule.onNodeWithTag("tab-more").performClick()
        composeRule.onNodeWithTag("more-home").assertIsDisplayed()
        composeRule.onNodeWithTag("tab-field").assertIsDisplayed()
        composeRule.onNodeWithTag("tab-models").assertIsDisplayed()
        composeRule.onNodeWithTag("more-backup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tab-field").performClick()
        composeRule.onNodeWithTag("field-screen").assertIsDisplayed()
    }

    @Test
    fun operateShowsExactApprovalPayloadAndBlockedModelState() {
        val journal = RoomAgentJournal(database)
        runBlocking {
            journal.createRun(
                AgentRunState(
                    id = "run-approval", goal = "Message the heel producer",
                    status = AgentRunStatus.WAITING_APPROVAL, stepCount = 1,
                    createdAt = 1, updatedAt = 2
                )
            )
            journal.appendStep(
                AgentStepRecord(
                    id = "step-approval", runId = "run-approval", index = 0,
                    toolId = "app.click", argsJson = """{"ref":"e1","_label":"Send"}""",
                    status = AgentStepStatus.AWAITING_APPROVAL,
                    effectClass = AgentEffectClass.EXTERNAL_COMMIT,
                    approvalHash = "b".repeat(64),
                    approvalPayload = "Action: app.click\nTarget: com.example.chat :: Send\n" +
                        "Exact payload:\nHello, do you produce heels?",
                    startedAt = 1
                )
            )
        }
        val controller = AgentOperatorController(
            context, database, SuzekRepository(database), TraderModelStore(context)
        )
        composeRule.setContent {
            TraderTheme {
                OperateScreen(
                    controller = controller,
                    suzekRepository = SuzekRepository(database),
                    onOpenBrowser = {},
                    onOpenModels = {},
                    onOpenField = {}
                )
            }
        }
        composeRule.waitUntil(10_000) {
            controller.state.value.pendingApproval != null
        }
        composeRule.onNodeWithTag("operate-needs-you").assertIsDisplayed()
        composeRule.onNodeWithText("Needs you: 1", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agent-goal").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("agent-approval").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hello, do you produce heels?", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("agent-approve").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reject").performScrollTo().assertIsDisplayed()
        // No model installed in the test environment: truthful blocked route.
        composeRule.onNodeWithText("No local model installed", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open Model Hub").performScrollTo().assertIsDisplayed()
        // Empty matches state explains itself instead of showing fake metrics.
        composeRule.onNodeWithTag("operate-screen").performScrollToIndex(4)
        composeRule.onNodeWithText("No reviewable match yet.", substring = true)
            .assertIsDisplayed()
    }
}
