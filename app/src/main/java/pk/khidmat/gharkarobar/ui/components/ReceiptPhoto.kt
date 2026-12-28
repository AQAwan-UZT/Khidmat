package pk.khidmat.gharkarobar.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val RECEIPT_THUMBNAIL_TARGET_PX = 256

internal fun calculateInSampleSize(
    width: Int,
    height: Int,
    targetPx: Int = RECEIPT_THUMBNAIL_TARGET_PX,
): Int {
    if (width <= 0 || height <= 0 || targetPx <= 0) return 1
    var sampleSize = 1
    while ((width / (sampleSize * 2)) >= targetPx || (height / (sampleSize * 2)) >= targetPx) {
        sampleSize *= 2
    }
    return sampleSize
}

/// Decodes a downsampled thumbnail off the main thread so full-resolution
/// camera JPEGs do not allocate tens of megabytes during composition.
internal fun decodeReceiptThumbnail(
    path: String,
    targetPx: Int = RECEIPT_THUMBNAIL_TARGET_PX,
): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
    }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

@Composable
fun rememberReceiptPhotoCapture(onCaptured: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    var pendingFile by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingFile
        pendingFile = null
        if (success && file != null && file.exists() && file.length() > 0L) {
            onCaptured(file.absolutePath)
        } else {
            file?.delete()
        }
    }
    return {
        val dir = File(context.filesDir, "receipts").apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        pendingFile = file
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        launcher.launch(uri)
    }
}

@Composable
fun ReceiptPhotoThumbnail(
    path: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeReceiptThumbnail(path) }.getOrNull()
        }
    }
    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(96.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    }
}
