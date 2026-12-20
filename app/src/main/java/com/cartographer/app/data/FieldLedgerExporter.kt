package com.cartographer.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Exports Field Ledger PNG snapshots into `Pictures/Cartographer/` via `MediaStore`
 * (API 33+ scoped storage, no runtime storage permission required).
 */
class FieldLedgerExporter(private val context: Context) {

    suspend fun exportPngToGallery(
        bitmap: Bitmap,
        displayName: String = "cartographer_ledger_${System.currentTimeMillis()}.png"
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val safeName = if (displayName.endsWith(".png", ignoreCase = true)) {
                displayName
            } else {
                "$displayName.png"
            }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Cartographer")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore entry")

            try {
                val stream = resolver.openOutputStream(uri)
                    ?: error("Failed to open MediaStore output stream")
                stream.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Bitmap PNG compression failed"
                    }
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        }
    }
}
