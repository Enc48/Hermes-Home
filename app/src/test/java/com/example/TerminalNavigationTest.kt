package com.example

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ConnectionProfile
import com.example.data.model.ServerConfig
import com.example.data.ssh.SshSessionHost
import com.example.data.ssh.SshTerminalManager
import com.example.ui.terminal.TerminalScreen
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(NavigationTestRunner::class)
@Config(sdk = [28], qualifiers = "w393dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalNavigationTest {
    // Queue profile-load continuations instead of recomposing on the IO worker.
    @OptIn(ExperimentalTestApi::class)
    @get:Rule val compose = createComposeRule(kotlinx.coroutines.test.StandardTestDispatcher())

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) = compose.onRoot().captureRoboImage(
        filePath = "build/outputs/workspace/$name.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
    )

    @Test fun mainNavigationReturnsAfterLeavingTheCanvas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = context.getSharedPreferences("homeserver_encrypted_vault", Context.MODE_PRIVATE)
        vault.edit().putString("saved_profile_ids", "local").putString("active_profile_id", "local")
            .putString("profile_local_name", "Test").commit()
        try {
            SshSessionHost.manager(context).withTestPty()
            lateinit var back: androidx.activity.OnBackPressedDispatcher
            compose.setContent {
                back = checkNotNull(androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
                MyApplicationTheme { MainContentScreen() }
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("host_library").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("tab_terminal").assertIsSelected()
            compose.onNodeWithTag("terminal_canvas").assertDoesNotExist()
            compose.onNodeWithContentDescription("Pengaturan terminal").performClick()
            compose.onNodeWithTag("terminal_preferences_sheet").assertIsDisplayed()
            compose.onNodeWithTag("tab_terminal").assertIsSelected()
            compose.onNodeWithTag("close_terminal_preferences").performClick()
            compose.onNodeWithTag("configure_terminal_host").performClick()
            compose.onNodeWithTag("choose_host_mascot").assertIsDisplayed()
            compose.onNodeWithTag("settings_test_ssh").assertIsDisplayed()
            compose.runOnIdle { back.onBackPressed() }
            compose.onNodeWithTag("tab_terminal").assertIsSelected()
            compose.onNodeWithTag("tab_home").performClick()
            compose.onNodeWithTag("home_profiles").performClick()
            compose.onNodeWithTag("edit_profile_ssh").performScrollTo().performClick()
            compose.onNodeWithTag("settings_back").performClick()
            compose.onNodeWithTag("edit_profile_ssh").assertIsDisplayed()
            compose.runOnIdle { back.onBackPressed() }
            compose.onNodeWithTag("tab_home").assertIsSelected()
            compose.onNodeWithTag("tab_terminal").performClick()
            compose.onNodeWithTag("local_session").performClick()
            compose.onNodeWithTag("terminal_canvas").assertIsDisplayed()
            compose.onNodeWithTag("liquid_bottom_nav").assertDoesNotExist()
            compose.onNodeWithTag("terminal_back").performClick()
            compose.onNodeWithTag("tab_terminal").assertIsSelected()
            capture("return-to-app")
            compose.onNodeWithTag("tab_settings").performClick()
            compose.onNodeWithTag("settings_terminal").assertIsDisplayed()
            compose.onNodeWithTag("tab_terminal").performClick()
            compose.onNodeWithTag("resume_terminal").performClick()
            compose.onNodeWithTag("terminal_session_picker").assertIsDisplayed()
            compose.onNodeWithTag("liquid_bottom_nav").assertDoesNotExist()
        } finally { SshSessionHost.close() }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test fun imeResizeKeepsBothRowsInsideAvailableArea() {
        val manager = SshTerminalManager().withTestPty()
        val ime = MutableWindowInsets(WindowInsets(0, 0, 0, 0))
        try {
            manager.openTestPty()
            compose.setContent { MyApplicationTheme {
                Box(Modifier.size(320.dp, 560.dp).windowInsetsPadding(ime)) { TerminalScreen(manager, ServerConfig()) }
            } }
            fun canvas() = compose.onNodeWithTag("terminal_canvas").fetchSemanticsNode().boundsInRoot.height
            val before = canvas()
            compose.runOnIdle { ime.insets = WindowInsets(bottom = 260.dp) }
            assertEquals(before - 260f, canvas(), 1f)
            compose.onNodeWithTag("terminal_keypad").assertIsDisplayed()
            val strip = compose.onNodeWithContentDescription("Cari output").fetchSemanticsNode().boundsInRoot
            assertTrue(strip.bottom <= 300f)
            compose.onNodeWithText("→").performScrollTo().assertIsDisplayed()
            compose.runOnIdle { ime.insets = WindowInsets(0, 0, 0, 0) }
            assertEquals(before, canvas(), 1f)
        } finally { manager.destroy() }
    }

    @Test fun recentShowsTypedPhoneCommandsAndReviewedHomeShortcutsOnlyInTheirSession() {
        val manager = SshTerminalManager().withTestPty()
        val shortcut = com.example.data.model.CustomSnippet.getDefaultSnippets().first()
        val draft = mutableStateOf<com.example.data.model.CustomSnippet?>(null)
        try {
            manager.openTestPty()
            val first = manager.activeSession.value
            compose.setContent {
                MyApplicationTheme {
                    TerminalScreen(manager, ServerConfig(), commandToReview = draft.value, onCommandOpened = { draft.value = null })
                }
            }
            manager.sendRawBytes("ls".toByteArray())
            manager.sendKeyEnter()
            compose.waitUntil(5000) {
                synchronized(first.engine.lock) { first.engine.emulator.screen.transcriptText.contains("fixture.txt") }
            }
            compose.runOnIdle { draft.value = shortcut }
            compose.onNodeWithTag("terminal_command_draft").assertTextContains(shortcut.command)
            compose.onNodeWithText("Sisipkan ke terminal").performClick()
            fun openHistory() {
                compose.onNodeWithTag("terminal_keypad").performClick()
                compose.onNodeWithTag("tool_history").performClick()
            }
            openHistory()
            compose.waitUntil(5000) { compose.onAllNodesWithText("ls").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(shortcut.name).assertIsDisplayed()
            compose.onNodeWithText("ls").assertIsDisplayed()
            capture("recent-commands")
            compose.onNodeWithTag("new_terminal_session").performClick()
            compose.onNodeWithTag("new_local_session").performClick()
            openHistory()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("recent_empty").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(shortcut.name).assertDoesNotExist()
            compose.onNodeWithText("ls").assertDoesNotExist()
        } finally { manager.destroy() }
    }

    @Test fun connectionOptionsOpenSftpOnlyForTheConfiguredProfile() {
        val manager = SshTerminalManager().withTestPty()
        val active = ServerConfig(sshHost = "one.example.org", sshUser = "demo", sshPassword = "fixture")
        val profiles = listOf(ConnectionProfile("one", "Studio", active), ConnectionProfile("two", "Build", active.copy(sshHost = "two.example.org")))
        val files = mutableStateOf(false)
        try {
            compose.setContent { MyApplicationTheme {
                TerminalScreen(manager, active, savedProfiles = profiles, onOpenFiles = { files.value = true })
            } }
            compose.onNodeWithContentDescription("Urutkan A–Z").performClick()
            val build = compose.onNodeWithText("Build").fetchSemanticsNode().boundsInRoot
            assertTrue(build.top < compose.onNodeWithText("Studio").fetchSemanticsNode().boundsInRoot.top)
            capture("connection-library")
            compose.onNodeWithTag("open_sftp").assertDoesNotExist()
            compose.onNodeWithTag("host_options").performClick()
            compose.onNodeWithText("Hubungkan SSH").assertIsDisplayed()
            compose.onNodeWithTag("host_open_sftp").assertIsDisplayed().performClick()
            assertTrue(files.value)
            assertTrue(manager.activeSession.value.isNewSession)
        } finally { manager.destroy() }
    }
}
