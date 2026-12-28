package pk.khidmat.gharkarobar.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

object BackupCodec {
    const val SUPPORTED_SCHEMA_VERSION = 1
    internal const val MAX_PHOTO_BYTES = 20L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 200L * 1024 * 1024
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val DATA_ENTRY = "data.json"
    private const val PHOTO_PREFIX = "photos/"
    private const val FIXED_ENTRY_TIME = 0L
    private const val BUFFER_SIZE = 8192
    private const val EOCD_SIGNATURE = 0x06054b50
    private const val CENTRAL_SIGNATURE = 0x02014b50
    private const val EOCD_MIN_SIZE = 22
    private val SHA256_HEX = Regex("^[0-9a-f]{64}$")
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }

    fun encode(snapshot: BackupSnapshot): ByteArray {
        validateSnapshotForEncode(snapshot)
        val dataBytes = json.encodeToString(BackupPayload.serializer(), snapshot.payload)
            .toByteArray(Charsets.UTF_8)
        val sortedPhotos = snapshot.photos.entries.sortedBy { it.key }
        val manifest = BackupManifest(
            schemaVersion = SUPPORTED_SCHEMA_VERSION,
            exportedAtEpochMillis = System.currentTimeMillis(),
            dataSha256 = sha256Hex(dataBytes),
            photos = sortedPhotos.map { (name, bytes) ->
                BackupPhotoMeta(name = name, sha256 = sha256Hex(bytes), sizeBytes = bytes.size.toLong())
            },
        )
        val manifestBytes = json.encodeToString(BackupManifest.serializer(), manifest)
            .toByteArray(Charsets.UTF_8)
        val totalBytes = manifestBytes.size.toLong() +
            dataBytes.size.toLong() +
            sortedPhotos.sumOf { it.value.size.toLong() }
        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) throw InvalidBackupException()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            writeEntry(zip, MANIFEST_ENTRY, manifestBytes)
            writeEntry(zip, DATA_ENTRY, dataBytes)
            for ((name, bytes) in sortedPhotos) {
                writeEntry(zip, PHOTO_PREFIX + name, bytes)
            }
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): BackupSnapshot {
        if (bytes.isEmpty()) throw InvalidBackupException()
        val centralNames = validateZipDirectory(bytes)
        val contents = readEntries(bytes, centralNames)
        val manifestBytes = contents.entries[MANIFEST_ENTRY] ?: throw InvalidBackupException()
        val dataBytes = contents.entries[DATA_ENTRY] ?: throw InvalidBackupException()

        val manifest = try {
            json.decodeFromString(BackupManifest.serializer(), decodeUtf8(manifestBytes))
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw InvalidBackupException(e)
        }
        if (manifest.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException()
        }

        val payload = try {
            json.decodeFromString(BackupPayload.serializer(), decodeUtf8(dataBytes))
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw InvalidBackupException(e)
        }
        if (payload.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException()
        }

        val expectedDataHash = parseSha256(manifest.dataSha256)
        if (!MessageDigest.isEqual(expectedDataHash, sha256(dataBytes))) {
            throw InvalidBackupException()
        }

        val manifestPhotoNames = HashSet<String>()
        for (meta in manifest.photos) {
            validatePhotoName(meta.name)
            if (!manifestPhotoNames.add(meta.name)) throw InvalidBackupException()
            if (meta.sizeBytes < 0L || meta.sizeBytes > MAX_PHOTO_BYTES) throw InvalidBackupException()
            parseSha256(meta.sha256)
        }
        if (manifest.photos.size != contents.photos.size) throw InvalidBackupException()
        if (manifestPhotoNames != contents.photos.keys) throw InvalidBackupException()

        val photos = LinkedHashMap<String, ByteArray>()
        for (meta in manifest.photos) {
            val photoBytes = contents.photos[meta.name] ?: throw InvalidBackupException()
            if (photoBytes.size.toLong() != meta.sizeBytes) throw InvalidBackupException()
            if (!MessageDigest.isEqual(parseSha256(meta.sha256), sha256(photoBytes))) {
                throw InvalidBackupException()
            }
            photos[meta.name] = photoBytes
        }

        for (transaction in payload.transactions) {
            val photoName = transaction.receiptPhotoName ?: continue
            validatePhotoName(photoName)
            if (photoName !in photos) throw InvalidBackupException()
        }

        return BackupSnapshot(payload = payload, photos = photos)
    }

    internal fun validatePhotoName(name: String) {
        if (
            name.isBlank() ||
            name == "." ||
            name.contains('/') ||
            name.contains('\\') ||
            name.contains("..") ||
            name.any { it.code < 0x20 || it.code == 0x7F }
        ) {
            throw InvalidBackupException()
        }
    }

    private fun validateSnapshotForEncode(snapshot: BackupSnapshot) {
        val payload = snapshot.payload
        if (payload.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException()
        }
        var totalPhotoBytes = 0L
        for ((name, bytes) in snapshot.photos) {
            validatePhotoName(name)
            if (bytes.size.toLong() > MAX_PHOTO_BYTES) throw InvalidBackupException()
            totalPhotoBytes += bytes.size.toLong()
            if (totalPhotoBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) throw InvalidBackupException()
        }
        for (transaction in payload.transactions) {
            val photoName = transaction.receiptPhotoName ?: continue
            validatePhotoName(photoName)
            if (photoName !in snapshot.photos) throw InvalidBackupException()
        }
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        val entry = ZipEntry(name)
        entry.time = FIXED_ENTRY_TIME
        zip.putNextEntry(entry)
        zip.write(bytes)
        zip.closeEntry()
    }

    private data class ZipContents(
        val entries: Map<String, ByteArray>,
        val photos: Map<String, ByteArray>,
    )

    private fun readEntries(bytes: ByteArray, centralNames: List<String>): ZipContents {
        val entries = LinkedHashMap<String, ByteArray>()
        val photos = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (entry.isDirectory) throw InvalidBackupException()
                    val isManifest = name == MANIFEST_ENTRY
                    val isData = name == DATA_ENTRY
                    val photoName = if (name.startsWith(PHOTO_PREFIX)) name.removePrefix(PHOTO_PREFIX) else null
                    if (!isManifest && !isData && photoName == null) throw InvalidBackupException()
                    if (photoName != null) validatePhotoName(photoName)
                    if (entries.containsKey(name)) throw InvalidBackupException()

                    val remainingTotal = MAX_TOTAL_UNCOMPRESSED_BYTES - totalBytes
                    if (remainingTotal <= 0L) throw InvalidBackupException()
                    val entryLimit = if (photoName != null) {
                        minOf(MAX_PHOTO_BYTES, remainingTotal)
                    } else {
                        remainingTotal
                    }
                    if (entry.size > entryLimit) throw InvalidBackupException()
                    val content = readLimited(zip, entryLimit)
                    totalBytes += content.size.toLong()
                    if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) throw InvalidBackupException()
                    entries[name] = content
                    if (photoName != null) photos[photoName] = content
                    zip.closeEntry()
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: IOException) {
            throw InvalidBackupException(e)
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException(e)
        }
        if (centralNames.size != entries.size) throw InvalidBackupException()
        if (centralNames.toSet() != entries.keys) throw InvalidBackupException()
        return ZipContents(entries, photos)
    }

    private fun readLimited(input: ZipInputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read.toLong()
            if (total > maxBytes) throw InvalidBackupException()
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun validateZipDirectory(bytes: ByteArray): List<String> {
        if (bytes.size < EOCD_MIN_SIZE) throw InvalidBackupException()
        val minOffset = maxOf(0, bytes.size - EOCD_MIN_SIZE - 0xFFFF)
        var eocdOffset = -1
        var index = bytes.size - EOCD_MIN_SIZE
        while (index >= minOffset) {
            if (hasSignature(bytes, index, EOCD_SIGNATURE)) {
                val commentLength = readUInt16(bytes, index + 20)
                if (index + EOCD_MIN_SIZE + commentLength == bytes.size) {
                    eocdOffset = index
                    break
                }
            }
            index--
        }
        if (eocdOffset < 0) throw InvalidBackupException()

        val entryCount = readUInt16(bytes, eocdOffset + 10)
        val directorySize = readUInt32(bytes, eocdOffset + 12)
        val directoryOffset = readUInt32(bytes, eocdOffset + 16)
        if (entryCount == 0xFFFF || directorySize == 0xFFFFFFFFL || directoryOffset == 0xFFFFFFFFL) {
            throw InvalidBackupException()
        }
        if (directoryOffset + directorySize != eocdOffset.toLong()) throw InvalidBackupException()

        val names = ArrayList<String>(entryCount)
        var position = directoryOffset.toInt()
        val end = (directoryOffset + directorySize).toInt()
        while (position < end) {
            if (position + 46 > end) throw InvalidBackupException()
            if (!hasSignature(bytes, position, CENTRAL_SIGNATURE)) throw InvalidBackupException()
            val nameLength = readUInt16(bytes, position + 28)
            val extraLength = readUInt16(bytes, position + 30)
            val commentLength = readUInt16(bytes, position + 32)
            val nameStart = position + 46
            val next = nameStart + nameLength + extraLength + commentLength
            if (next > end) throw InvalidBackupException()
            names += decodeUtf8(bytes.copyOfRange(nameStart, nameStart + nameLength))
            position = next
        }
        if (position != end) throw InvalidBackupException()
        if (names.size != entryCount) throw InvalidBackupException()
        if (names.size != names.toSet().size) throw InvalidBackupException()
        return names
    }

    private fun hasSignature(bytes: ByteArray, offset: Int, signature: Int): Boolean =
        (bytes[offset].toInt() and 0xFF) == (signature and 0xFF) &&
            (bytes[offset + 1].toInt() and 0xFF) == ((signature ushr 8) and 0xFF) &&
            (bytes[offset + 2].toInt() and 0xFF) == ((signature ushr 16) and 0xFF) &&
            (bytes[offset + 3].toInt() and 0xFF) == ((signature ushr 24) and 0xFF)

    private fun readUInt16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)

    private fun decodeUtf8(bytes: ByteArray): String = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (e: Exception) {
        throw InvalidBackupException(e)
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String {
        val hash = sha256(bytes)
        val chars = CharArray(hash.size * 2)
        for (index in hash.indices) {
            val value = hash[index].toInt() and 0xFF
            chars[index * 2] = HEX_CHARS[value ushr 4]
            chars[index * 2 + 1] = HEX_CHARS[value and 0x0F]
        }
        return String(chars)
    }

    private fun parseSha256(value: String): ByteArray {
        if (!SHA256_HEX.matches(value)) throw InvalidBackupException()
        return ByteArray(32) { index ->
            val high = Character.digit(value[index * 2], 16)
            val low = Character.digit(value[index * 2 + 1], 16)
            ((high shl 4) or low).toByte()
        }
    }
}
