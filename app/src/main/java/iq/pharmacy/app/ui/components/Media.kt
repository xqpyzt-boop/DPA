package iq.pharmacy.app.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import iq.pharmacy.app.ui.navigation.LocalApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun rememberPhoto(path: String?): ImageBitmap? {
    val photo by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
        }
    }
    return photo
}

/** الصورة كاملة بلا قص، فقد يكون اسم دواء عند طرف الوصفة. [maxHeight] يصغّرها ولا يقصها. */
@Composable
fun WholePhoto(path: String, description: String, maxHeight: Dp = Dp.Unspecified) {
    val image = rememberPhoto(path) ?: return
    Image(
        image,
        contentDescription = description,
        modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight).clip(RoundedCornerShape(16.dp)),
        contentScale = ContentScale.Fit,
    )
}

class PhotoPicker(val fromCamera: () -> Unit, val fromGallery: () -> Unit)

/** يلتقط صورة أو يختارها من المعرض، ثم يعيد مسار النسخة المحفوظة داخل التطبيق. */
@Composable
fun rememberPhotoPicker(onFailed: () -> Unit, onPicked: (String) -> Unit): PhotoPicker {
    val images = LocalApp.current.images
    val scope = rememberCoroutineScope()
    fun keep(uri: Uri) {
        scope.launch {
            val saved = images.save(uri)
            if (saved == null) onFailed() else onPicked(saved)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) keep(images.cameraTarget())
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) keep(uri)
    }
    return PhotoPicker(
        fromCamera = {
            try {
                camera.launch(images.cameraTarget())
            } catch (_: android.content.ActivityNotFoundException) {
                onFailed()
            }
        },
        fromGallery = {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
    )
}

/** رمز QR أسود على أبيض دائماً، حتى تقرأه الكاميرا في الوضع الداكن. */
@Composable
fun QrCode(content: String, modifier: Modifier = Modifier) {
    val matrix = remember(content) {
        QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    }
    Canvas(
        modifier
            .aspectRatio(1f)
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .semantics { contentDescription = "رمز QR للحضور" },
    ) {
        val cell = size.minDimension / matrix.width
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    // زيادة طفيفة في الحجم تمنع ظهور خطوط بيضاء بين المربعات
                    drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}
