package pk.khidmat.gharkarobar.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiptPhotoTest {

    @Test fun `sample size subsamples large camera images toward thumbnail target`() {
        assertEquals(1, calculateInSampleSize(256, 256, 256))
        assertEquals(1, calculateInSampleSize(400, 300, 256))
        assertEquals(2, calculateInSampleSize(600, 400, 256))
        assertEquals(8, calculateInSampleSize(4000, 3000, 256))
        assertEquals(1, calculateInSampleSize(0, 3000, 256))
    }

    @Test fun `decodeReceiptThumbnail downsamples a large jpeg file`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.cacheDir, "receipt-test.jpg")
        val source = Bitmap.createBitmap(1024, 768, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.WHITE)
        FileOutputStream(file).use { out ->
            source.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }

        val decoded = decodeReceiptThumbnail(file.absolutePath, targetPx = 128)

        assertNotNull(decoded)
        assertEquals(128, decoded!!.width)
        assertEquals(96, decoded.height)
        assertTrue(decoded.width <= 512 && decoded.height <= 512)
        file.delete()
    }
}
