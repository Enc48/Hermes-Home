package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.example.data.hermes.ChatMessage
import com.example.data.hermes.HermesApiClient
import com.example.data.model.ServerConfig
import com.example.ui.hermes.*
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.*
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(NavigationTestRunner::class)
@Config(sdk = [28], qualifiers = "w393dp-h851dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatUploadTest {
    @get:Rule val compose = createComposeRule()
    private val client = HermesApiClient()
    private val markdown = "# Catatan 📝\n\n```kotlin\nval city = \"東京\"\n```\n"
    private val ok = """{"choices":[{"message":{"content":"Siap"}}]}"""
    private fun endpoint(server: MockWebServer) = ServerConfig(hermesModel = "demo", hermesBaseUrl = server.url("/v1").toString())
    private fun imageBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(1920, 960, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff325ade.toInt())
        val bytes = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
        bitmap.recycle()
        return bytes.toByteArray()
    }

    @Test fun markdownRetainsNestedCodeAndRejectsBinaryOrOversizeInput() {
        val document = readChatDocument("guide.md", ("﻿" + markdown).byteInputStream())
        assertEquals(markdown, document.text)
        val prompt = document.prompt("Cek")
        assertTrue(prompt.contains(markdown))
        assertEquals(markdown, parseMessageBlocks(prompt).filterIsInstance<MessageBlock.Code>().single().text)
        for (bytes in listOf(byteArrayOf(0, 1), byteArrayOf(-61, 40), "  ".toByteArray(), ByteArray(524289) { 65 })) {
            assertThrows(IllegalArgumentException::class.java) { readChatDocument("bad.md", bytes.inputStream()) }
        }
        assertEquals(524288, readChatDocument("limit.txt", ByteArray(524288) { 65 }.inputStream()).text.length)
    }

    @Test fun photoResizesReencodesAndCleansTemporaryFiles() {
        val cache = RuntimeEnvironment.getApplication().cacheDir.resolve("conversion").apply { mkdirs() }
        val photo = readChatPhoto("demo.png", imageBytes().inputStream(), cache)
        val bytes = Base64.decode(photo.jpeg, Base64.DEFAULT)
        assertTrue(bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
        val result = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(1600, result.width)
        assertEquals(800, result.height)
        assertEquals(result.width, photo.preview.width)
        assertThrows(IllegalArgumentException::class.java) { readChatPhoto("bad.jpg", "abc".byteInputStream(), cache) }
        assertTrue(cache.list()!!.isEmpty())
    }

    @Test fun currentPhotoAndOldQuoteReachBothProtocolsWithoutReplayingImage() = runBlocking {
        MockWebServer().use { server ->
            val original = ChatMessage(role = "assistant", content = "Old quote " + "a".repeat(4100) + " OMIT")
            val history = listOf(original) + List(12) { ChatMessage(role = if (it % 2 == 0) "user" else "assistant", content = "m$it") }
            val photo = "c3ludGhldGlj"
            for (native in listOf(false, true)) {
                val config = if (!native) endpoint(server) else endpoint(server).copy(hermesProvider = "claude", hermesApiKey = "fixture")
                server.enqueue(MockResponse().setBody(if (!native) ok else """{"content":[{"type":"text","text":"Siap"}]}"""))
                assertEquals("Siap", client.sendMessage("Lihat", history, config, replyToId = original.id, photoJpeg = photo).getOrThrow())
                val request = server.takeRequest()
                assertEquals(if (native) "/v1/messages" else "/v1/chat/completions", request.path)
                val list = JSONObject(request.body.readUtf8()).getJSONArray("messages")
                assertEquals(if (native) 11 else 12, list.length())
                val current = list.getJSONObject(list.length() - 1).getJSONArray("content")
                val image = current.getJSONObject(0)
                if (native) {
                    assertEquals("image", image.getString("type"))
                    val source = image.getJSONObject("source")
                    assertEquals("image/jpeg", source.getString("media_type"))
                    assertEquals("base64", source.getString("type"))
                    assertEquals(photo, source.getString("data"))
                } else {
                    assertEquals("image_url", image.getString("type"))
                    assertEquals("data:image/jpeg;base64,$photo", image.getJSONObject("image_url").getString("url"))
                }
                val prompt = current.getJSONObject(1).getString("text")
                assertTrue(prompt.contains("Old quote") && !prompt.contains("OMIT") && prompt.endsWith("Lihat"))
            }
            server.enqueue(MockResponse().setBody(ok))
            client.sendMessage("Lanjut", history + ChatMessage(role = "user", content = "Lihat", hasPhoto = true), endpoint(server)).getOrThrow()
            val plain = server.takeRequest().body.readUtf8()
            assertFalse(plain.contains(photo) || plain.contains("image_url") || plain.contains("Old quote"))
            assertEquals("Lanjut", JSONObject(plain).getJSONArray("messages").getJSONObject(11).get("content"))
        }
    }

    // Exercise the production result contracts and content resolver with synthetic content only.
    private class Picker : ActivityResultRegistryOwner {
        var cancelled = false
        var photo = false
        var bytes = ByteArray(0)
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                assertTrue(if (photo) contract is ActivityResultContracts.PickVisualMedia else contract is ActivityResultContracts.OpenDocument)
                val uri = Uri.parse("content://fixture/item")
                shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStream(uri, bytes.inputStream())
                dispatchResult(requestCode, if (cancelled) null else uri)
            }
        }
    }

    private fun pick(photo: Boolean) {
        compose.onNodeWithTag("chat_commands").performClick()
        compose.onNodeWithTag(if (photo) "chat_add_photo" else "chat_add_document").performClick()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) = compose.onRoot().captureRoboImage(filePath = "build/outputs/chat-files/$name.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))

    private fun waitForUpload() {
        compose.waitUntil(10000) { compose.onAllNodesWithTag("chat_attachment").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("preview_attachment").assertIsDisplayed()
    }

    @Test fun pickedPhotoWaitsForSendAndRetryKeepsOnlyOneCaption() {
        MockWebServer().use { server ->
            val picker = Picker().apply { photo = true; bytes = imageBytes() }
            val original = ChatMessage(role = "assistant", content = "Bisa kirim tampilan yang mau dibahas?")
            val messages = mutableStateListOf(original)
            val config = mutableStateOf(endpoint(server))
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"echoed-payload"}}"""))
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"photo-model"}]}"""))
            server.enqueue(MockResponse().setBody(ok))
            server.enqueue(MockResponse().setResponseCode(503))
            compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                MyApplicationTheme(darkTheme = true) { HermesChatScreen(client, config.value, messages = messages) }
            } }
            compose.onNodeWithTag("reply_${original.id}").performClick()
            pick(true)
            waitForUpload()
            capture("photo-reply")
            compose.onNodeWithTag("preview_attachment").performClick()
            compose.onNodeWithTag("attachment_content").assertIsDisplayed()
            compose.onNodeWithContentDescription("Tutup").performClick()
            assertEquals(0, server.requestCount)
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10000) { messages.last().isError }
            assertFalse(messages.last().content.contains("echoed-payload"))
            compose.onNodeWithTag("hermes_chat_input").performTextInput("/model")
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithTag("model_option_photo-model").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("close_model_picker").performClick()
            compose.onNodeWithTag("retry_reply").performClick()
            compose.waitUntil(10000) { messages.last().content == "Siap" }
            assertEquals(3, messages.size)
            assertEquals(original.id, messages[1].replyToId)
            assertTrue(messages[1].hasPhoto)
            assertEquals("Jelaskan foto ini.", messages[1].content)
            val payload = server.takeRequest().body.readUtf8()
            assertEquals("GET", server.takeRequest().method)
            assertEquals(payload, server.takeRequest().body.readUtf8())
            val image = JSONObject(payload).getJSONArray("messages").getJSONObject(2).getJSONArray("content").getJSONObject(0)
            assertTrue(image.getJSONObject("image_url").getString("url").startsWith("data:image/jpeg;base64,/9j"))
            pick(true)
            waitForUpload()
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10000) { messages.last().isError }
            compose.onNodeWithTag("retry_reply").assertExists()
            compose.runOnIdle { config.value = config.value.copy(hermesModel = "other") }
            compose.onNodeWithTag("retry_reply").assertDoesNotExist()
            assertEquals(4, server.requestCount)
        }
    }

    @Test fun documentPickerCancelReviewRemoveAndSendPreserveDraft() {
        MockWebServer().use { server ->
            val picker = Picker().apply { bytes = markdown.toByteArray(); cancelled = true }
            val config = endpoint(server)
            val messages = mutableStateListOf<ChatMessage>()
            server.enqueue(MockResponse().setBody(ok))
            compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                MyApplicationTheme(darkTheme = false) { HermesChatScreen(client, config, messages = messages) }
            } }
            val input = compose.onNodeWithTag("hermes_chat_input")
            input.performTextInput("Cek contoh")
            pick(false)
            compose.onNodeWithTag("chat_attachment").assertDoesNotExist()
            picker.cancelled = false
            pick(false)
            waitForUpload()
            compose.onNodeWithTag("preview_attachment").performClick()
            compose.onNodeWithText(markdown).assertIsDisplayed()
            compose.onNodeWithContentDescription("Tutup").performClick()
            compose.onNodeWithTag("remove_attachment").performClick()
            input.assertTextEquals("Cek contoh")
            pick(false)
            waitForUpload()
            capture("document-draft")
            assertEquals(0, server.requestCount)
            compose.onNodeWithTag("hermes_send_button").performClick()
            compose.waitUntil(10000) { messages.lastOrNull()?.content == "Siap" }
            val prompt = JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("messages").getJSONObject(1).getString("content")
            assertTrue(prompt.contains(markdown) && prompt.endsWith("Cek contoh"))
            assertEquals(prompt, messages.first().content)
            assertFalse(messages.first().hasPhoto)
        }
    }
}
