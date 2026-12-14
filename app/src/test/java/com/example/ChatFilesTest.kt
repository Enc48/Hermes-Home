package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.data.hermes.ChatMessage
import com.example.data.hermes.HermesApiClient
import com.example.data.hermes.HermesChatSession
import com.example.data.model.ServerConfig
import com.example.data.sftp.RemoteFileItem
import com.example.ui.files.FileBrowserBar
import com.example.ui.files.FileItemsList
import com.example.ui.files.UploadButton
import com.example.ui.hermes.ChatHistory
import com.example.ui.hermes.HermesChatScreen
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(NavigationTestRunner::class)
@Config(sdk = [28], qualifiers = "w393dp-h851dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatFilesTest {
    @get:Rule val compose = createComposeRule()
    private val client = HermesApiClient()
    private val config = ServerConfig(hermesBaseUrl = "https://example.org/v1", hermesModel = "example/chat-small")

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        // Draw the popup's Android view instead of cropping the activity behind it.
        val root = node.fetchSemanticsNode().root as android.view.View
        root.captureRoboImage(filePath = "build/outputs/chat-files/$name.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Composable private fun Frame(tab: AppTab, content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.fillMaxSize().padding(bottom = 84.dp)) { content() }
            TailHarnessBottomNav(tab, {}, Modifier.align(Alignment.BottomCenter), animationsEnabled = false)
        }
    }

    @Test fun chatModeSwitchKeepsTheDraftAndPersistsForNextLaunch() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        com.example.data.preferences.AppPreferencesStore(context).use { store ->
            store.update(com.example.data.preferences.AppPreferences())
            compose.setContent { MyApplicationTheme(darkTheme = true) {
                val prefs by store.state.collectAsState()
                Frame(AppTab.HERMES) { HermesChatScreen(client, config, preferences = prefs, onPreferencesUpdated = store::update) }
            } }
            compose.onNodeWithText("Buat website").assertIsDisplayed()
            compose.onNodeWithTag("chat_suggestion_2").performClick()
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithTag("mode_general").performClick()
            compose.onNodeWithTag("hermes_chat_input").assertTextContains("website", substring = true)
            compose.onNodeWithTag("hermes_chat_input").performTextClearance()
            compose.onNodeWithText("Cari ide").assertIsDisplayed()
            com.example.data.preferences.AppPreferencesStore(context).use { assertFalse(it.state.value.chatFocused) }
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithTag("mode_focused").performClick()
            compose.onNodeWithText("Buat website").assertIsDisplayed()
            assertTrue(store.state.value.chatFocused)
        }
    }

    @Test fun suggestionsStayDraftsAndClearAlwaysRequiresConfirmation() {
        val messages = mutableStateListOf<ChatMessage>()
        compose.setContent { MyApplicationTheme(darkTheme = true) {
            Frame(AppTab.HERMES) { HermesChatScreen(client, config, messages = messages) }
        } }
        val input = compose.onNodeWithTag("hermes_chat_input")
        val send = compose.onNodeWithTag("hermes_send_button")
        send.assertIsNotEnabled()
        capture("welcome")
        compose.onNodeWithTag("chat_commands").performClick()
        capture("add-menu", compose.onNodeWithTag("action_menu"))
        compose.onNodeWithTag("chat_show_commands").performClick()
        compose.onNodeWithTag("chat_command_/model").assertIsDisplayed()
        compose.onNodeWithTag("chat_commands").performClick()
        compose.onNodeWithTag("chat_suggestion_0").performClick()
        input.assertTextContains("server lambat", substring = true)
        send.assertIsEnabled()
        assertTrue(messages.isEmpty())
        input.performTextReplacement("/help")
        send.performClick()
        assertEquals(2, messages.size)
        input.performTextReplacement("/clear")
        send.performClick()
        compose.onNodeWithText("Batal").performClick()
        assertEquals(2, messages.size)
        compose.onNodeWithTag("chat_more").performClick()
        capture("chat-menu", compose.onNodeWithTag("action_menu"))
        compose.onNodeWithTag("clear_chat_button").performClick()
        compose.onNodeWithText("Bersihkan").performClick()
        compose.onNodeWithTag("chat_welcome").assertIsDisplayed()
        assertTrue(messages.isEmpty())
    }

    @Test fun filePreviewWaitsForSendAndRemovalPreservesDraft() {
        val messages = mutableStateListOf<ChatMessage>()
        val file = mutableStateOf<Pair<String, String>?>("config.txt" to "example")
        compose.setContent { MyApplicationTheme(darkTheme = false) {
            Box(Modifier.size(320.dp, 360.dp)) {
                HermesChatScreen(client, config, messages = messages, attachment = file.value, onRemoveAttachment = { file.value = null })
            }
        } }
        compose.onNodeWithTag("hermes_send_button").assertIsEnabled().assertIsDisplayed()
        compose.onNodeWithTag("hermes_chat_input").performTextInput("Cek isi")
        compose.onNodeWithTag("remove_attachment").performClick()
        compose.onNodeWithTag("chat_attachment").assertDoesNotExist()
        compose.onNodeWithTag("hermes_chat_input").assertTextEquals("Cek isi")
        assertTrue(messages.isEmpty())
    }

    @Test fun retrySendsOnlyOneCopyOfReviewedFileAndKeepsTheNextDraft() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            val endpoint = config.copy(hermesBaseUrl = server.url("/v1").toString())
            server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(503).setBody("{}"))
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"choices":[{"message":{"content":"Siap"}}]}"""))
            val file = mutableStateOf<Pair<String, String>?>("config.txt" to "demo=value")
            val messages = mutableStateListOf<ChatMessage>()
            compose.setContent { MyApplicationTheme(darkTheme = true) {
                HermesChatScreen(client, endpoint, messages = messages, attachment = file.value, onRemoveAttachment = { file.value = null })
            } }
            compose.onNodeWithTag("hermes_chat_input").performTextInput("Cek konfigurasi")
            assertEquals(0, server.requestCount)
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10_000) { messages.lastOrNull()?.isError == true }
            assertNull(file.value)
            compose.onNodeWithTag("hermes_chat_input").performTextInput("Pertanyaan berikutnya")
            compose.onNodeWithTag("retry_reply").performClick()
            compose.waitUntil(10_000) { messages.lastOrNull()?.content == "Siap" }
            assertEquals(2, messages.size)
            assertEquals(2, server.requestCount)
            repeat(2) {
                val request = org.json.JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("messages")
                assertEquals(2, request.length())
                assertTrue(request.getJSONObject(1).getString("content").contains("demo=value"))
            }
            compose.onNodeWithTag("hermes_chat_input").assertTextEquals("Pertanyaan berikutnya")
        }
    }

    @Test fun oldReplyCanBeCancelledSentAndRevisited() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            val endpoint = config.copy(hermesBaseUrl = server.url("/v1").toString())
            val original = ChatMessage(role = "assistant", content = "Catatan awal")
            val messages = mutableStateListOf(original)
            repeat(16) { messages.add(ChatMessage(role = if (it % 2 == 0) "user" else "assistant", content = "Pesan $it")) }
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"choices":[{"message":{"content":"Sudah"}}]}"""))
            compose.setContent { MyApplicationTheme(darkTheme = false) {
                Frame(AppTab.HERMES) { HermesChatScreen(client, endpoint, messages = messages) }
            } }
            val input = compose.onNodeWithTag("hermes_chat_input")
            input.performTextInput("Bisa dijelaskan lagi?")
            compose.onNodeWithTag("chat_messages").performScrollToIndex(0)
            compose.onNodeWithTag("reply_${messages[1].id}").performClick()
            compose.onNodeWithTag("draft_quote").assertTextContains("Membalas Kamu")
            compose.onNodeWithTag("cancel_reply").performClick()
            input.assertTextEquals("Bisa dijelaskan lagi?")
            compose.onNodeWithTag("reply_${original.id}").performClick()
            compose.onNodeWithTag("draft_quote").assertTextContains("Membalas Hermes")
            capture("quote-draft")
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10000) { messages.last().content == "Sudah" }
            compose.mainClock.advanceTimeBy(600)
            assertEquals(original.id, messages[17].replyToId)
            val body = org.json.JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("messages")
            assertTrue(body.getJSONObject(body.length() - 1).getString("content").contains(original.content))
            compose.onNodeWithTag("draft_quote").assertDoesNotExist()
            compose.onNodeWithTag("quote_${original.id}").performClick()
            compose.onNodeWithTag("chat_message_${original.id}").assertIsDisplayed()
        }
    }

    @Test fun scrollingBackDuringTypingKeepsTheReadingPositionAndWholeReply() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            val endpoint = config.copy(hermesBaseUrl = server.url("/v1").toString())
            val messages = mutableStateListOf<ChatMessage>()
            repeat(24) { messages.add(ChatMessage(role = "user", content = "Riwayat $it")) }
            val answer = "Bagian panjang\n\n".repeat(45) + "Bagian terakhir"
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"choices":[{"message":{"content":${org.json.JSONObject.quote(answer)}}}]}"""))
            compose.setContent { MyApplicationTheme {
                HermesChatScreen(client, endpoint, messages = messages)
            } }
            compose.onNodeWithTag("hermes_chat_input").performTextInput("Contoh")
            compose.mainClock.autoAdvance = false
            try {
                compose.onNodeWithTag("hermes_send_button").performClick()
                compose.waitUntil(10000) {
                    compose.mainClock.advanceTimeByFrame()
                    messages.lastOrNull()?.content == answer
                }
                compose.mainClock.advanceTimeBy(350)
                compose.onNodeWithTag("typing_reply").assertIsDisplayed()
                compose.onNodeWithTag("chat_messages").performTouchInput { swipeDown() }
                compose.mainClock.advanceTimeBy(3200)
            } finally { compose.mainClock.autoAdvance = true }
            compose.onNodeWithTag("chat_latest").assertIsDisplayed().performClick()
            compose.onNodeWithText("Bagian terakhir").assertIsDisplayed()
            compose.onNodeWithTag("typing_reply").assertDoesNotExist()
            compose.onNodeWithTag("reply_${messages.last().id}").performClick()
            compose.onNodeWithTag("draft_quote").assertIsDisplayed()
            compose.onNodeWithTag("new_chat_button").performClick()
            compose.onNodeWithTag("draft_quote").assertDoesNotExist()
            compose.onNodeWithTag("chat_welcome").assertIsDisplayed()
        }
    }

    @Test fun typingRevealsOnlyNewAnswerAndDefersCodeActions() {
        okhttp3.mockwebserver.MockWebServer().use { server ->
            val endpoint = config.copy(hermesBaseUrl = server.url("/v1").toString())
            val messages = mutableStateListOf<ChatMessage>()
            val answer = "```bash\npwd\n```\n\n" + "Contoh 📝 ".repeat(22) + "\n\nSelesai"
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"choices":[{"message":{"content":${org.json.JSONObject.quote(answer)}}}]}"""))
            val active = mutableStateOf(true)
            compose.setContent { MyApplicationTheme(darkTheme = true) {
                HermesChatScreen(client, endpoint, messages = messages, isTabActive = active.value,
                    onExecuteInTerminal = { error("Unexpected action") })
            } }
            compose.onNodeWithTag("hermes_chat_input").performTextInput("Contoh")
            compose.mainClock.autoAdvance = false
            try {
                compose.onNodeWithTag("hermes_send_button").performClick()
                compose.waitUntil(10000) {
                    compose.mainClock.advanceTimeByFrame()
                    messages.lastOrNull()?.content == answer
                }
                compose.mainClock.advanceTimeBy(650)
                compose.onNodeWithTag("typing_reply").assertIsDisplayed()
                compose.onNodeWithText("pwd").assertIsDisplayed()
                compose.onNodeWithText("Selesai").assertDoesNotExist()
                compose.onNodeWithTag("open_in_terminal_button").assertDoesNotExist()
                compose.onNodeWithTag("copy_code_button").assertDoesNotExist()
                compose.onNodeWithTag("copy_reply_${messages.last().id}").assertDoesNotExist()
                compose.mainClock.advanceTimeBy(2600)
            } finally { compose.mainClock.autoAdvance = true }
            compose.onNodeWithTag("typing_reply").assertDoesNotExist()
            compose.onNodeWithText("Selesai").assertIsDisplayed()
            compose.onNodeWithTag("open_in_terminal_button").assertIsDisplayed()
            compose.onNodeWithTag("copy_code_button").assertIsDisplayed()
            compose.runOnIdle { active.value = false }
            compose.runOnIdle { active.value = true }
            compose.onNodeWithTag("typing_reply").assertDoesNotExist()
        }
    }

    @Test fun assistantCodeRequiresReviewAndLongAnswersCanReachEnd() {
        val messages = mutableStateListOf(ChatMessage(role = "user", content = "Gimana cara cek ruang disk di server?"),
            ChatMessage(role = "assistant", content = "## Cek kapasitas disk\nGunakan perintah ini untuk melihat ruang kosong di partisi utama.\n\n```bash\ndf -h /\n```\n\nLihat kolom **Avail** untuk sisa ruang dan **Use%** untuk persentase yang terpakai."))
        var executed = false
        compose.setContent { MyApplicationTheme(darkTheme = false) {
            Frame(AppTab.HERMES) { HermesChatScreen(client, config.copy(sshHost = "lab.example.org", sshUser = "demo", sshPassword = "fixture"), messages = messages, onExecuteInTerminal = { executed = true }) }
        } }
        compose.onNodeWithTag("hermes_chat_input").performTextInput("Kalau hampir penuh?")
        capture("conversation")
        compose.onNodeWithTag("open_in_terminal_button").performClick()
        compose.onNodeWithText("Batal").performClick()
        assertFalse(executed)
        compose.onNodeWithContentDescription("Salin jawaban").assertIsDisplayed()
        compose.runOnIdle { messages.add(ChatMessage(role = "assistant", content = "Baris panjang\n\n".repeat(60) + "Selesai")) }
        compose.onNodeWithTag("chat_latest").assertIsDisplayed().performClick()
        compose.onNodeWithText("Selesai").assertIsDisplayed()
        compose.onNodeWithTag("chat_latest").assertDoesNotExist()
    }

    @Test fun commandOutputAllowsCopyButNeverOffersExecution() {
        val output = ChatMessage(role = "assistant", content = "```bash\npwd\n```", isServerOutput = true)
        val configured = config.copy(sshHost = "lab.example.org", sshUser = "demo", sshPassword = "fixture")
        compose.setContent { MyApplicationTheme {
            HermesChatScreen(client, configured, messages = mutableStateListOf(output), onExecuteInTerminal = { error("Unexpected action") })
        } }
        compose.onNodeWithTag("run_on_server_button").assertDoesNotExist()
        compose.onNodeWithTag("open_in_terminal_button").assertDoesNotExist()
        compose.onNodeWithContentDescription("Salin kode").assertIsDisplayed()
    }

    @Test fun phoneCommandRequiresReviewAndNeverUsesTheServerAction() {
        val manager = com.example.data.ssh.SshTerminalManager().withTestPty()
        try {
            manager.openTestPty()
            val messages = mutableStateListOf(ChatMessage(role = "assistant", content = "```bash\npwd\n```"))
            var draft: String? = null
            compose.setContent { MyApplicationTheme {
                HermesChatScreen(client, config, messages = messages, sshTerminalManager = manager, onExecuteInTerminal = { draft = it })
            } }
            compose.onNodeWithTag("run_on_server_button").assertDoesNotExist()
            compose.onNodeWithTag("open_in_terminal_button").performClick()
            compose.onNodeWithText("Tinjau di Terminal HP?").assertIsDisplayed()
            assertNull(draft)
            compose.onNodeWithText("Tinjau").performClick()
            assertEquals("pwd", draft)
        } finally { manager.destroy() }
    }

    @Test fun browserShowsCurrentFolderAndPreservesPathSegments() {
        val entries = listOf("backups", "data", "logs", "compose.yaml", "README.md", "server.conf", "start.sh")
            .mapIndexed { i, name -> RemoteFileItem(name, "/srv/apps/demo/$name", i < 3, 2048, "", 1735689600) }
        val path = mutableStateOf("/srv/apps/demo")
        var navigated = ""
        val query = mutableStateOf("")
        compose.setContent { MyApplicationTheme(darkTheme = true) {
            Frame(AppTab.FILES) {
                Column {
                    FileBrowserBar("demo.example.org", path.value, query.value, "name", false, {}, {}, {}, {},
                        { navigated = it }, { query.value = it }, {}, {})
                    FileItemsList(entries, emptySet(), false, 0.dp, {}, {}, {}, {}, {}, {})
                }
                Box(Modifier.fillMaxSize()) { UploadButton(0.dp) {} }
            }
        } }
        compose.onNodeWithTag("file_item_compose.yaml").assertIsDisplayed()
        capture("files")
        compose.runOnIdle { path.value = "/srv/projects/one/two/three/really-long-folder-name/current" }
        compose.onNodeWithTag("files_crumb_6").assertIsDisplayed().performClick()
        assertEquals(path.value, navigated)
        compose.onNodeWithTag("files_search").performTextInput("readme")
        assertEquals("readme", query.value)
        compose.onNodeWithContentDescription("Hapus pencarian").performClick()
        assertEquals("", query.value)
        compose.onNodeWithTag("files_sort").performClick()
        capture("sort-menu", compose.onNodeWithTag("action_menu"))
        compose.onNodeWithText(org.robolectric.RuntimeEnvironment.getApplication().getString(R.string.sort_name)).performClick()
        compose.onNodeWithTag("files_actions").performClick()
        capture("files-menu", compose.onNodeWithTag("action_menu"))
        compose.onNodeWithTag("new_folder_button").assertIsDisplayed()
        compose.onNodeWithTag("new_file_button").assertIsDisplayed()
    }

    @Test fun historySearchAndDeleteNeedAnExplicitChoice() {
        val sessions = listOf(HermesChatSession(title = "Kapasitas disk"), HermesChatSession(title = "Layanan Docker"))
        var deleted: String? = null
        compose.setContent { MyApplicationTheme(darkTheme = true) {
            ChatHistory(sessions, sessions.first().id, {}, {}, {}, { deleted = it.id })
        } }
        compose.onNodeWithTag("chat_history_search").performTextInput("DISK")
        compose.onNodeWithText("Layanan Docker").assertDoesNotExist()
        compose.onNodeWithTag("delete_chat_${sessions.first().id}").performClick()
        assertNull(deleted)
        compose.onNodeWithTag("confirm_delete_chat").performClick()
        assertEquals(sessions.first().id, deleted)
    }
}
