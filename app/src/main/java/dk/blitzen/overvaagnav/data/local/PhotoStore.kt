package dk.blitzen.overvaagnav.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dk.blitzen.overvaagnav.domain.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Et foto klar til indberetning: en lokal kopi i appens cache. */
data class LocalPhoto(
    val file: File,
    val mimeType: String,
    /** GPS-position fra fotoets EXIF, hvis den findes. */
    val exifLocation: LatLng?,
)

/**
 * Håndterer fotos til indberetning. Alt ligger i appens private cache (`cache/photos/`) og slettes,
 * når indberetningen er sendt eller opgivet.
 *
 * EXIF-politik: se [STRIP_EXIF_ON_DEVICE].
 */
@Singleton
class PhotoStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File get() = File(context.cacheDir, "photos").apply { mkdirs() }

    /** Ny tom fil og en content-URI, som kameraappen kan skrive til. */
    fun newCameraTarget(): Pair<File, Uri> {
        val file = File(dir, "camera-${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /** Læser et foto, kameraet har skrevet til [file]. Null, hvis kameraet blev annulleret (tom fil). */
    suspend fun fromCameraFile(file: File): LocalPhoto? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            file.delete()
            return@withContext null
        }
        LocalPhoto(file, "image/jpeg", readExifLocation(file))
    }

    /** Kopierer et billede fra galleriet til cachen. */
    suspend fun fromUri(uri: Uri): LocalPhoto? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val ext = when (mime) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/heic", "image/heif" -> "heic"
                else -> "jpg"
            }
            val file = File(dir, "gallery-${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { input.copyTo(it) }
            } ?: return@runCatching null
            LocalPhoto(file, mime, readExifLocation(file))
        }.getOrNull()
    }

    /**
     * Den fil, der faktisk uploades. Med [STRIP_EXIF_ON_DEVICE] = true genkodes billedet som JPEG uden
     * nogen metadata (og nedskaleres til højst [MAX_UPLOAD_EDGE_PX]); ellers sendes originalen, og
     * backenden tjekker og fjerner EXIF.
     */
    suspend fun prepareForUpload(photo: LocalPhoto): LocalPhoto = withContext(Dispatchers.IO) {
        if (!STRIP_EXIF_ON_DEVICE) return@withContext photo
        runCatching { stripToJpeg(photo) }.getOrDefault(photo)
    }

    fun delete(photo: LocalPhoto?) {
        photo?.file?.delete()
    }

    /** Rydder gamle filer, fx efter et nedbrud midt i en indberetning. */
    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun readExifLocation(file: File): LatLng? = runCatching {
        val latLong = ExifInterface(file.absolutePath).latLong ?: return@runCatching null
        val (lat, lon) = latLong[0] to latLong[1]
        if (lat == 0.0 && lon == 0.0) null else LatLng(lat, lon)
    }.getOrNull()

    private fun stripToJpeg(photo: LocalPhoto): LocalPhoto {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.file.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_UPLOAD_EDGE_PX) sample *= 2
        val decoded = BitmapFactory.decodeFile(photo.file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return photo
        val rotation = runCatching { ExifInterface(photo.file.absolutePath).rotationDegrees }.getOrDefault(0)
        val upright = if (rotation != 0) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        } else {
            decoded
        }
        val out = File(dir, "upload-${UUID.randomUUID()}.jpg")
        out.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return LocalPhoto(out, "image/jpeg", exifLocation = null)
    }

    companion object {
        /**
         * false (standard, som i briefen): originalen sendes, så backenden kan lave sit eget 50 m-tjek og
         * derefter fjerne EXIF. true: telefonen fjerner al metadata før upload (mere privat, men backenden
         * kan så ikke verificere fotoets position).
         */
        const val STRIP_EXIF_ON_DEVICE = false
        const val MAX_UPLOAD_EDGE_PX = 2048
    }
}
