package pk.khidmat.gharkarobar.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }
    private val photoBytes = "JPEG-BYTES".toByteArray()

    private fun samplePayload(photoName: String? = "receipt_1.jpg"): BackupPayload = BackupPayload(
        schemaVersion = 1,
        accounts = listOf(AccountBackup("acc-1", "GHAR", "Cash", "CASH", 10_000L, false)),
        contacts = listOf(ContactBackup("con-1", "GHAR", "FAMILY", "Ammi", "03001234567", false)),
        categories = listOf(CategoryBackup("cat-1", "GHAR", "EXPENSE", "Food", "food", true, "category.food", false)),
        transactions = listOf(
            TransactionBackup(
                id = "txn-1",
                book = "GHAR",
                accountId = "acc-1",
                kind = "EXPENSE",
                amountPaisa = 2_500L,
                categoryId = "cat-1",
                contactId = "con-1",
                reserveId = null,
                transferGroupId = null,
                note = "Chai",
                occurredAtEpochMillis = 1_700_000_000_000L,
                receiptPhotoName = photoName,
                dueDateEpochDay = null,
            )
        ),
        reserves = listOf(ReserveBackup("res-1", "GHAR", "BILL", "Bijli", 5_000L, null, null, 20_000L, "MONTHLY", null, false)),
        reserveMovements = listOf(ReserveMovementBackup("mov-1", "res-1", "FUND", 5_000L, "txn-1", 1_700_000_000_000L)),
        preferences = BackupPreferences("roman", "BOTH"),
    )

    private fun sampleSnapshot(): BackupSnapshot = BackupSnapshot(
        payload = samplePayload(),
        photos = mapOf("receipt_1.jpg" to photoBytes),
    )

    @Test fun `round trip preserves every payload field and photo bytes`() {
        val snapshot = sampleSnapshot()

        val decoded = BackupCodec.decode(BackupCodec.encode(snapshot))

        assertEquals(snapshot.payload, decoded.payload)
        assertEquals(setOf("receipt_1.jpg"), decoded.photos.keys)
        assertArrayEquals(photoBytes, decoded.photos.getValue("receipt_1.jpg"))
    }

    @Test fun `encode writes entries in deterministic order`() {
        val a = "a".toByteArray()
        val b = "b".toByteArray()
        val snapshot = BackupSnapshot(
            payload = samplePayload(photoName = null),
            photos = linkedMapOf("b.jpg" to b, "a.jpg" to a),
        )

        val encoded = BackupCodec.encode(snapshot)

        assertEquals(
            listOf("manifest.json", "data.json", "photos/a.jpg", "photos/b.jpg"),
            readZipNames(encoded),
        )
    }

    @Test fun `mismatched data hash is rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        val modifiedPayload = samplePayload().let { payload ->
            payload.copy(accounts = listOf(payload.accounts.single().copy(name = "Changed")))
        }
        val modifiedData = json.encodeToString(BackupPayload.serializer(), modifiedPayload).toByteArray(Charsets.UTF_8)
        val rebuilt = buildZipStored(entries.map { (name, bytes) ->
            name to if (name == "data.json") modifiedData else bytes
        })

        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(rebuilt) }
    }

    @Test fun `flipping a byte inside readable data json is rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        val data = entries.getValue("data.json")
        val flipped = data.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        val rebuilt = buildZipStored(entries.map { (name, bytes) ->
            name to if (name == "data.json") flipped else bytes
        })

        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(rebuilt) }
    }

    @Test fun `truncated archives are rejected`() {
        val encoded = BackupCodec.encode(sampleSnapshot())

        assertThrows(BackupException::class.java) {
            BackupCodec.decode(encoded.copyOfRange(0, encoded.size / 2))
        }
        assertThrows(BackupException::class.java) {
            BackupCodec.decode(encoded.copyOfRange(0, encoded.size - 5))
        }
        assertThrows(BackupException::class.java) { BackupCodec.decode(ByteArray(0)) }
    }

    @Test fun `manifest listing an extra photo is rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        val manifest = decodeManifest(entries.getValue("manifest.json"))
        val extra = "extra".toByteArray()
        val modified = manifest.copy(photos = manifest.photos + BackupPhotoMeta("extra.jpg", sha256Hex(extra), extra.size.toLong()))
        val rebuilt = buildZipStored(entries.map { (name, bytes) ->
            name to if (name == "manifest.json") encodeManifest(modified) else bytes
        })

        assertThrows(BackupException::class.java) { BackupCodec.decode(rebuilt) }
    }

    @Test fun `photo bytes that do not match manifest hash are rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        val photo = entries.getValue("photos/receipt_1.jpg")
        val tampered = photo.copyOf().also { it[0] = (it[0] + 1).toByte() }
        val rebuilt = buildZipStored(entries.map { (name, bytes) ->
            name to if (name == "photos/receipt_1.jpg") tampered else bytes
        })

        assertThrows(BackupException::class.java) { BackupCodec.decode(rebuilt) }
    }

    @Test fun `path traversal and malformed photo names are rejected on encode and decode`() {
        for (badName in listOf("../evil", "a/b", "a\\b", "/abs", ".", "..", "")) {
            val snapshot = BackupSnapshot(samplePayload(), mapOf(badName to photoBytes))
            assertThrows(InvalidBackupException::class.java) { BackupCodec.encode(snapshot) }
        }

        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        for (badEntry in listOf("photos/../evil", "photos/a/b", "photos/a\\b", "../evil.txt")) {
            val rebuilt = buildZipStored(entries.toList() + (badEntry to "evil".toByteArray()))
            assertThrows(BackupException::class.java) { BackupCodec.decode(rebuilt) }
        }
    }

    @Test fun `duplicate zip entries are rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot())).toList()
        val rebuilt = buildZipStored(entries + ("photos/receipt_1.jpg" to photoBytes))

        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(rebuilt) }
    }

    @Test fun `unsupported manifest or payload schema version is rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))
        val manifest = decodeManifest(entries.getValue("manifest.json"))
        val v2Manifest = buildZipStored(entries.map { (name, bytes) ->
            name to if (name == "manifest.json") encodeManifest(manifest.copy(schemaVersion = 2)) else bytes
        })
        assertThrows(UnsupportedBackupVersionException::class.java) { BackupCodec.decode(v2Manifest) }

        val payloadV2 = samplePayload().copy(schemaVersion = 2)
        val dataBytes = json.encodeToString(BackupPayload.serializer(), payloadV2).toByteArray(Charsets.UTF_8)
        val manifestWithNewHash = BackupManifest(
            schemaVersion = 1,
            exportedAtEpochMillis = 1_000L,
            dataSha256 = sha256Hex(dataBytes),
            photos = manifest.photos,
        )
        val v2PayloadZip = buildZipStored(
            listOf(
                "manifest.json" to encodeManifest(manifestWithNewHash),
                "data.json" to dataBytes,
                "photos/receipt_1.jpg" to photoBytes,
            )
        )
        assertThrows(UnsupportedBackupVersionException::class.java) { BackupCodec.decode(v2PayloadZip) }
    }

    @Test fun `payload referencing a photo not listed in manifest is rejected`() {
        val payload = samplePayload(photoName = "missing.jpg")
        val dataBytes = json.encodeToString(BackupPayload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val other = "other".toByteArray()
        val manifest = BackupManifest(
            schemaVersion = 1,
            exportedAtEpochMillis = 1_000L,
            dataSha256 = sha256Hex(dataBytes),
            photos = listOf(BackupPhotoMeta("other.jpg", sha256Hex(other), other.size.toLong())),
        )
        val archive = buildZipStored(
            listOf(
                "manifest.json" to encodeManifest(manifest),
                "data.json" to dataBytes,
                "photos/other.jpg" to other,
            )
        )

        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(archive) }
    }

    @Test fun `malformed json is rejected`() {
        val badData = "{not json".toByteArray(Charsets.UTF_8)
        val manifest = BackupManifest(
            schemaVersion = 1,
            exportedAtEpochMillis = 1_000L,
            dataSha256 = sha256Hex(badData),
            photos = emptyList(),
        )
        val badDataZip = buildZipStored(
            listOf(
                "manifest.json" to encodeManifest(manifest),
                "data.json" to badData,
            )
        )
        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(badDataZip) }

        val badManifestZip = buildZipStored(
            listOf(
                "manifest.json" to "{oops".toByteArray(Charsets.UTF_8),
                "data.json" to "{}".toByteArray(Charsets.UTF_8),
            )
        )
        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(badManifestZip) }
    }

    @Test fun `photos larger than 20 MB are rejected`() {
        val huge = ByteArray(20 * 1024 * 1024 + 1)
        val snapshot = BackupSnapshot(samplePayload(photoName = null), mapOf("huge.jpg" to huge))

        assertThrows(InvalidBackupException::class.java) { BackupCodec.encode(snapshot) }
    }

    @Test fun `missing manifest or data entry is rejected`() {
        val entries = readZip(BackupCodec.encode(sampleSnapshot()))

        val noManifest = buildZipStored(entries.filterKeys { it != "manifest.json" }.toList())
        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(noManifest) }

        val noData = buildZipStored(entries.filterKeys { it != "data.json" }.toList())
        assertThrows(InvalidBackupException::class.java) { BackupCodec.decode(noData) }
    }

    private fun decodeManifest(bytes: ByteArray): BackupManifest =
        json.decodeFromString(BackupManifest.serializer(), bytes.decodeToString())

    private fun encodeManifest(manifest: BackupManifest): ByteArray =
        json.encodeToString(BackupManifest.serializer(), manifest).toByteArray(Charsets.UTF_8)

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256(bytes).joinToString("") { "%02x".format(it) }

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
                result[entry.name] = out.toByteArray()
                zip.closeEntry()
            }
        }
        return result
    }

    private fun readZipNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                names += entry.name
                val buffer = ByteArray(8192)
                while (zip.read(buffer) >= 0) {
                    // consume entry
                }
                zip.closeEntry()
            }
        }
        return names
    }

    private fun buildZipStored(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        for ((name, data) in entries) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(data) }.value
            offsets += out.size()
            out.writeIntLE(0x04034b50)
            out.writeShortLE(20)
            out.writeShortLE(0)
            out.writeShortLE(0)
            out.writeShortLE(0)
            out.writeShortLE(0)
            out.writeIntLE(crc.toInt())
            out.writeIntLE(data.size)
            out.writeIntLE(data.size)
            out.writeShortLE(nameBytes.size)
            out.writeShortLE(0)
            out.write(nameBytes)
            out.write(data)
        }
        val cdOffset = out.size()
        entries.forEachIndexed { index, (name, data) ->
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(data) }.value
            central.writeIntLE(0x02014b50)
            central.writeShortLE(20)
            central.writeShortLE(20)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeIntLE(crc.toInt())
            central.writeIntLE(data.size)
            central.writeIntLE(data.size)
            central.writeShortLE(nameBytes.size)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeIntLE(0)
            central.writeIntLE(offsets[index])
            central.write(nameBytes)
        }
        val cdBytes = central.toByteArray()
        out.write(cdBytes)
        out.writeIntLE(0x06054b50)
        out.writeShortLE(0)
        out.writeShortLE(0)
        out.writeShortLE(entries.size)
        out.writeShortLE(entries.size)
        out.writeIntLE(cdBytes.size)
        out.writeIntLE(cdOffset)
        out.writeShortLE(0)
        return out.toByteArray()
    }
}

private fun ByteArrayOutputStream.writeShortLE(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
}

private fun ByteArrayOutputStream.writeIntLE(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
}
