package com.fuzzy.traineropeniv.openiv

import com.fuzzy.traineropeniv.shizuku.ShizukuBridge
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Parser & Replacer dasar format RAGE RPF7 untuk arsip GTA V (common.rpf, update.rpf, androida.rpf, dlc.rpf).
 * Mendukung inspeksi struktur TOC untuk arsip unencrypted (OPEN / NONE) dan deteksi enkripsi AES/NG.
 */
object Rpf7Archive {

    private const val MAGIC_RPF7 = 0x52504637 // "RPF7" in little-endian: 0x37465052
    private const val MAGIC_RPF7_LE = 0x37465052
    const val ENC_OPEN = 0x4E45504F // "OPEN"
    const val ENC_NONE = 0x00000000
    const val ENC_AES = 0x0FFFFFF9
    const val ENC_NG = 0x0FEFFFFF

    data class RpfHeader(
        val version: Int,
        val entryCount: Int,
        val namesLength: Int,
        val encryption: Int
    ) {
        val encryptionName: String
            get() = when (encryption) {
                ENC_OPEN, ENC_NONE -> "OPEN (Unencrypted)"
                ENC_AES -> "AES (Encrypted)"
                ENC_NG -> "NG/TFIT (Encrypted)"
                else -> "CUSTOM (0x${encryption.toString(16)})"
            }

        val isEncrypted: Boolean
            get() = encryption != ENC_OPEN && encryption != ENC_NONE
    }

    data class RpfEntry(
        val index: Int,
        val name: String,
        val isDirectory: Boolean,
        val isResource: Boolean,
        val offsetBytes: Long,
        val compressedSize: Int,
        val uncompressedSize: Int,
        val entriesIndex: Int,
        val entriesCount: Int
    )

    data class RpfParseResult(
        val header: RpfHeader?,
        val entries: List<RpfEntry>,
        val error: String? = null
    )

    suspend fun parseHeaderAndToc(rpfPath: String): RpfParseResult {
        val headerBytes = ShizukuBridge.readChunkedBytes(rpfPath, 0L, 16)
            ?: return RpfParseResult(null, emptyList(), "Gagal membaca header RPF via Shizuku.")

        val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        val version = bb.int
        val entryCount = bb.int
        val namesLength = bb.int
        val encryption = bb.int

        if (version != MAGIC_RPF7_LE && version != MAGIC_RPF7) {
            return RpfParseResult(
                null,
                emptyList(),
                "Bukan file RPF7 valid (magic=0x${version.toString(16)})."
            )
        }

        val header = RpfHeader(version, entryCount, namesLength, encryption)
        if (header.isEncrypted) {
            return RpfParseResult(
                header,
                emptyList(),
                "Arsip RPF7 ini terenkripsi (${header.encryptionName}). " +
                    "Ekstrak/konversi ke RPF7 OPEN terlebih dahulu atau tambahkan kunci dekripsi NG/AES."
            )
        }

        val tocSize = entryCount * 16
        val tocBytes = ShizukuBridge.readChunkedBytes(rpfPath, 16L, tocSize)
            ?: return RpfParseResult(header, emptyList(), "Gagal membaca tabel TOC RPF7.")
        val namesBytes = ShizukuBridge.readChunkedBytes(rpfPath, 16L + tocSize, namesLength)
            ?: return RpfParseResult(header, emptyList(), "Gagal membaca string table RPF7.")

        val tocBuf = ByteBuffer.wrap(tocBytes).order(ByteOrder.LITTLE_ENDIAN)
        val parsed = mutableListOf<RpfEntry>()

        for (i in 0 until entryCount) {
            val base = i * 16
            val nameOffset = tocBuf.getShort(base).toInt() and 0xFFFF
            val field1 = tocBuf.getInt(base + 4)
            val field2 = tocBuf.getInt(base + 8)
            val field3 = tocBuf.getInt(base + 12)

            val name = readNullTerminatedString(namesBytes, nameOffset)
            // Directory entries have 0x7FFFFF00 in offset/size marker bits
            val isDir = (field1 == 0x7FFFFF00) || ((tocBuf.getInt(base) ushr 16) == 0 && field1 == 0x7FFFFF00)
            if (isDir) {
                parsed.add(
                    RpfEntry(
                        index = i,
                        name = if (i == 0 && name.isEmpty()) "/" else name,
                        isDirectory = true,
                        isResource = false,
                        offsetBytes = 0L,
                        compressedSize = 0,
                        uncompressedSize = 0,
                        entriesIndex = field2,
                        entriesCount = field3
                    )
                )
            } else {
                val isResource = (field1 and 0x80000000.toInt()) != 0
                val dataOffsetBlocks = field1 and 0x7FFFFF
                val offsetBytes = dataOffsetBlocks.toLong() * 512L
                val sizeComp = (tocBuf.getInt(base) ushr 16) and 0xFFFF
                parsed.add(
                    RpfEntry(
                        index = i,
                        name = name,
                        isDirectory = false,
                        isResource = isResource,
                        offsetBytes = offsetBytes,
                        compressedSize = if (sizeComp > 0) sizeComp else field2,
                        uncompressedSize = field2,
                        entriesIndex = -1,
                        entriesCount = 0
                    )
                )
            }
        }
        return RpfParseResult(header, parsed)
    }

    /**
     * Mengganti konten entri biner di dalam arsip RPF7 OPEN jika ukuran baru <= ukuran blok tersedia
     * (in-place patch aman dengan backup otomatis di OpenIvManager).
     */
    suspend fun replaceBinaryEntryInPlace(
        rpfPath: String,
        entry: RpfEntry,
        newData: ByteArray,
        compressDeflate: Boolean = false
    ): Result<String> {
        if (entry.isDirectory) return Result.failure(IllegalArgumentException("Tidak bisa replace direktori."))
        val payload = if (compressDeflate) deflateRaw(newData) else newData
        val alignedLimit = ((entry.compressedSize + 511) / 512) * 512
        if (payload.size > alignedLimit && alignedLimit > 0) {
            return Result.failure(
                IllegalStateException(
                    "Ukuran file baru (${payload.size} B) melebihi blok asli ($alignedLimit B). " +
                        "Gunakan mode append/repack atau folder mods/."
                )
            )
        }
        val ok = ShizukuBridge.writeChunkedBytes(rpfPath, entry.offsetBytes, payload)
        return if (ok) {
            Result.success("Berhasil replace ${entry.name} (${payload.size} bytes) di $rpfPath")
        } else {
            Result.failure(RuntimeException("Gagal menulis bytes ke $rpfPath via Shizuku."))
        }
    }

    fun inflateRaw(data: ByteArray): ByteArray {
        val inflater = Inflater(true)
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) {
            val count = inflater.inflate(buf)
            if (count <= 0) break
            out.write(buf, 0, count)
        }
        inflater.end()
        return out.toByteArray()
    }

    fun deflateRaw(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            if (count <= 0) break
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun readNullTerminatedString(bytes: ByteArray, offset: Int): String {
        if (offset < 0 || offset >= bytes.size) return ""
        var end = offset
        while (end < bytes.size && bytes[end].toInt() != 0) end++
        return String(bytes, offset, end - offset, Charsets.UTF_8)
    }
}
