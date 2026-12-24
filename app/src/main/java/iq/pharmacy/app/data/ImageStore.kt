package iq.pharmacy.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** الصور (الوصفات وصورة الحساب) تُنسخ مصغّرة إلى مساحة التطبيق، ولا تظهر في معرض الصور. */
class ImageStore(private val context: Context) {
    private val folder = File(context.filesDir, "images")

    /** يعيد مسار النسخة المحفوظة، أو null إذا تعذرت قراءة الصورة. */
    suspend fun save(source: Uri): String? = withContext(Dispatchers.IO) {
        try {
            copy(source)
        } catch (_: Exception) {
            // الصورة تأتي من تطبيق آخر، وقد يفشل بأي شكل: ملف محذوف أو صيغة غير معروفة
            null
        }
    }

    private fun copy(source: Uri): String? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(source)?.use { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(size.outWidth, size.outHeight) / (inSampleSize * 2) >= MAX_SIDE) inSampleSize *= 2
        }
        val bitmap = open(source)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val degrees = open(source)?.use { rotation(ExifInterface(it)) } ?: 0f
        val upright = if (degrees == 0f) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
        }
        folder.mkdirs()
        val target = File(folder, "${UUID.randomUUID()}.jpg")
        target.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return target.path
    }

    private fun open(source: Uri) = context.contentResolver.openInputStream(source)

    private fun rotation(exif: ExifInterface): Float =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    /** الملف الذي تكتب فيه الكاميرا قبل نسخ الصورة. */
    fun cameraTarget(): Uri {
        val shots = File(context.cacheDir, "camera").apply { mkdirs() }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", File(shots, "photo.jpg"))
    }

    fun clear() {
        folder.deleteRecursively()
        File(context.cacheDir, "camera").deleteRecursively()
    }

    private companion object {
        const val MAX_SIDE = 1600
    }
}
