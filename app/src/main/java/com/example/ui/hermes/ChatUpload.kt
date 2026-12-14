package com.example.ui.hermes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.data.sftp.FilePreview
import com.example.ui.i18n.tr
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.*

internal sealed interface ChatUpload {
    val name: String
    class Document(override val name: String, val text: String) : ChatUpload {
        fun prompt(question: String): String {
            // An outer fence must also contain fenced code examples in Markdown documents.
            var longest = 2
            var run = 0
            for (ch in text) {
                run = if (ch == '`') run + 1 else 0
                longest = maxOf(longest, run)
            }
            val fence = "`".repeat(longest + 1)
            return "File: $name\n\n$fence\n$text\n$fence\n\n$question"
        }
    }
    class Photo(override val name: String, val preview: Bitmap, val jpeg: String) : ChatUpload
}

internal fun readChatDocument(name: String, input: InputStream): ChatUpload.Document {
    val bytes = ByteArrayOutputStream()
    FilePreview.copyBounded(input, bytes, FilePreview.MAX_TEXT_BYTES)
    val text = FilePreview.decodeText(bytes.toByteArray()).removePrefix("\uFEFF")
    require(text.isNotBlank())
    return ChatUpload.Document(name, text)
}

// Re-encode only the oriented pixels. The original file, GPS tags and URI never enter the request.
internal fun readChatPhoto(name: String, input: InputStream, cache: File): ChatUpload.Photo {
    val temp = File.createTempFile("chat-", ".image", cache)
    try {
        temp.outputStream().use { FilePreview.copyBounded(input, it, FilePreview.MAX_IMAGE_BYTES) }
        val source = FilePreview.decodeImage(temp)
        val orientation = runCatching { ExifInterface(temp.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
            }
            val scale = minOf(1f, 1600f / maxOf(source.width, source.height))
            postScale(scale, scale)
        }
        val bitmap = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (source !== bitmap) source.recycle()
        val bytes = ByteArrayOutputStream()
        require(bitmap.compress(Bitmap.CompressFormat.JPEG, 86, bytes))
        return ChatUpload.Photo(name, bitmap, Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP))
    } finally { temp.delete() }
}

private fun loadUpload(context: Context, uri: Uri, photo: Boolean): ChatUpload {
    require(uri.scheme == "content")
    val resolver = context.contentResolver
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.substringAfterLast('/')?.filterNot { it.isISOControl() }?.take(160)?.takeIf { it.isNotBlank() }
        ?: if (photo) "image.jpg" else "document.txt"
    return requireNotNull(resolver.openInputStream(uri)).use {
        if (photo) readChatPhoto(name, it, context.cacheDir) else readChatDocument(name, it)
    }
}

@Composable
internal fun rememberUploadPicker(onReady: (ChatUpload) -> Unit, onLoading: (Boolean) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoError = tr("Foto tidak dapat dibuka. Pilih gambar hingga 25 MB.", "Choose a readable photo up to 25 MB.")
    val textError = tr("Pilih file teks UTF-8 berisi hingga 512 KB, misalnya .md atau .txt.", "Choose a nonempty UTF-8 file up to 512 KB, such as .md or .txt.")
    fun finish(uri: Uri?, photo: Boolean) {
        if (uri == null) { onLoading(false); return }
        scope.launch {
            try {
                onReady(withContext(Dispatchers.IO) { loadUpload(context, uri, photo) })
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { Toast.makeText(context, if (photo) photoError else textError, Toast.LENGTH_LONG).show() }
            finally { onLoading(false) }
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { finish(it, true) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { finish(it, false) }
    return { photo ->
        onLoading(true)
        try {
            if (photo) photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            // Document providers often assign Markdown an unknown MIME type. Validate actual UTF-8 bytes.
            else files.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            onLoading(false)
            Toast.makeText(context, if (photo) photoError else textError, Toast.LENGTH_LONG).show()
        }
    }
}
