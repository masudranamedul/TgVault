package com.masud.tgvault

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.FormBody
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.BufferedSink
import okio.source
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream

data class Sent(val messageId: Long, val fileId: String, val thumbId: String)
data class Pinned(val messageId: Long, val fileId: String, val name: String)

private class ProgressBody(
    private val file: File,
    private val type: MediaType?,
    private val onBytes: (Long) -> Unit
) : RequestBody() {
    override fun contentType(): MediaType? = type
    override fun contentLength(): Long = file.length()
    override fun writeTo(sink: BufferedSink) {
        var sent = 0L
        file.source().use { src ->
            val buf = Buffer()
            while (true) {
                val n = src.read(buf, 8192L)
                if (n == -1L) break
                sink.write(buf, n)
                sent += n
                onBytes(sent)
            }
        }
    }
}

class TelegramApi(private val client: OkHttpClient) {
    private val base = "https://api.telegram.org"

    private fun callAny(req: Request): JsonElement {
        client.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            val json = try {
                Json.parseToJsonElement(body).jsonObject
            } catch (e: Exception) {
                throw Exception("সার্ভার ত্রুটি (HTTP ${r.code})")
            }
            if (json["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                throw Exception(json["description"]?.jsonPrimitive?.contentOrNull ?: "HTTP ${r.code}")
            }
            return json["result"] ?: JsonNull
        }
    }

    private fun call(req: Request): JsonObject = callAny(req).jsonObject

    private fun post(method: String, token: String, vararg kv: Pair<String, String>): Request {
        val b = FormBody.Builder()
        for ((k, v) in kv) b.add(k, v)
        return Request.Builder().url("$base/bot$token/$method").post(b.build()).build()
    }

    fun getMe(token: String): String {
        val res = call(post("getMe", token))
        return res["username"]?.jsonPrimitive?.contentOrNull ?: "bot"
    }

    fun sendMessage(token: String, chatId: String, text: String) {
        call(post("sendMessage", token, "chat_id" to chatId, "text" to text))
    }

    fun sendFile(
        token: String, chatId: String, name: String, mime: String,
        file: File, thumb: ByteArray?, onBytes: (Long) -> Unit
    ): Sent {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("document", name, ProgressBody(file, mime.toMediaTypeOrNull(), onBytes))
        if (thumb != null) {
            mb.addFormDataPart("thumbnail", "thumb.jpg", thumb.toRequestBody("image/jpeg".toMediaType()))
        }
        val res = call(
            Request.Builder().url("$base/bot$token/sendDocument").post(mb.build()).build()
        )
        val doc = res["document"]?.jsonObject ?: throw Exception("ডকুমেন্ট তথ্য পাওয়া যায়নি")
        val th = (doc["thumbnail"] ?: doc["thumb"])?.jsonObject?.get("file_id")?.jsonPrimitive?.contentOrNull ?: ""
        return Sent(
            messageId = res["message_id"]!!.jsonPrimitive.long,
            fileId = doc["file_id"]!!.jsonPrimitive.content,
            thumbId = th
        )
    }

    /** Bot API সীমা: ডাউনলোড সর্বোচ্চ ২০ MB (তাই বড় ফাইল ১৯ MB অংশে ভাগ করা হয়). */
    fun download(token: String, fileId: String, out: OutputStream, onBytes: (Long) -> Unit = {}) {
        val res = call(post("getFile", token, "file_id" to fileId))
        val path = res["file_path"]?.jsonPrimitive?.contentOrNull ?: throw Exception("file_path নেই")
        client.newCall(Request.Builder().url("$base/file/bot$token/$path").build()).execute().use { r ->
            if (!r.isSuccessful) throw Exception("ডাউনলোড ব্যর্থ (HTTP ${r.code})")
            r.body!!.byteStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    total += n
                    onBytes(total)
                }
            }
        }
    }

    fun downloadBytes(token: String, fileId: String): ByteArray {
        val bos = ByteArrayOutputStream()
        download(token, fileId, bos)
        return bos.toByteArray()
    }

    fun pin(token: String, chatId: String, messageId: Long) {
        callAny(
            post(
                "pinChatMessage", token,
                "chat_id" to chatId, "message_id" to messageId.toString(),
                "disable_notification" to "true"
            )
        )
    }

    fun deleteMessage(token: String, chatId: String, messageId: Long) {
        callAny(post("deleteMessage", token, "chat_id" to chatId, "message_id" to messageId.toString()))
    }

    /** চ্যাটে সবশেষ pin করা মেসেজ ডকুমেন্ট হলে তার তথ্য দেয়. */
    fun pinnedDocument(token: String, chatId: String): Pinned? {
        val res = call(post("getChat", token, "chat_id" to chatId))
        val pm = res["pinned_message"]?.jsonObject ?: return null
        val doc = pm["document"]?.jsonObject ?: return null
        return Pinned(
            messageId = pm["message_id"]!!.jsonPrimitive.long,
            fileId = doc["file_id"]!!.jsonPrimitive.content,
            name = doc["file_name"]?.jsonPrimitive?.contentOrNull ?: ""
        )
    }
}
