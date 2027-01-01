package com.masud.tgvault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File

/** ছবি, ভিডিও ও PDF এর ছোট প্রিভিউ (JPEG) বানায় ও ফোনে জমা রাখে. */
object Thumbs {
    private const val MAX = 320

    fun file(ctx: Context, messageId: Long): File {
        val d = File(ctx.filesDir, "thumbs")
        d.mkdirs()
        return File(d, "$messageId.jpg")
    }

    fun save(ctx: Context, messageId: Long, bytes: ByteArray) {
        try { file(ctx, messageId).writeBytes(bytes) } catch (e: Exception) { }
    }

    fun delete(ctx: Context, messageId: Long) {
        try { file(ctx, messageId).delete() } catch (e: Exception) { }
    }

    fun clearAll(ctx: Context) {
        try { File(ctx.filesDir, "thumbs").deleteRecursively() } catch (e: Exception) { }
    }

    fun make(ctx: Context, uri: Uri, mime: String, name: String): ByteArray? {
        return try {
            val bmp = when (catOf(name, mime)) {
                Cat.IMAGE -> image(ctx, uri)
                Cat.VIDEO -> video(ctx, uri)
                Cat.PDF -> pdf(ctx, uri)
                else -> null
            } ?: return null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 75, out)
            out.toByteArray()
        } catch (e: Throwable) {
            null
        }
    }

    private fun scale(b: Bitmap, max: Int): Bitmap {
        val r = max.toFloat() / maxOf(b.width, b.height)
        if (r >= 1f) return b
        return Bitmap.createScaledBitmap(
            b, (b.width * r).toInt().coerceAtLeast(1), (b.height * r).toInt().coerceAtLeast(1), true
        )
    }

    private fun image(ctx: Context, uri: Uri): Bitmap? {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > MAX * 2 || bounds.outHeight / sample > MAX * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = try {
            cr.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: 1
        } catch (e: Exception) {
            1
        }
        val deg = when (orientation) {
            6 -> 90f
            3 -> 180f
            8 -> 270f
            else -> 0f
        }
        val scaled = scale(raw, MAX)
        if (deg == 0f) return scaled
        val m = Matrix().apply { postRotate(deg) }
        return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, m, true)
    }

    private fun video(ctx: Context, uri: Uri): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val f = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: r.getFrameAtTime(0L)
            return f?.let { scale(it, MAX) }
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
    }

    private fun pdf(ctx: Context, uri: Uri): Bitmap? {
        val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return null
        try {
            val renderer = PdfRenderer(pfd)
            try {
                if (renderer.pageCount == 0) return null
                val page = renderer.openPage(0)
                try {
                    val w = MAX
                    val h = (MAX.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                } finally {
                    page.close()
                }
            } finally {
                renderer.close()
            }
        } finally {
            try { pfd.close() } catch (e: Exception) { }
        }
    }
}
