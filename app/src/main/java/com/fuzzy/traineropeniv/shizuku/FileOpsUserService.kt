package com.fuzzy.traineropeniv.shizuku

import androidx.annotation.Keep
import com.fuzzy.traineropeniv.IFileOpsService
import com.google.gson.Gson
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.system.exitProcess

@Keep
class FileOpsUserService : IFileOpsService.Stub() {

    private val gson = Gson()

    data class RemoteFileEntry(
        val name: String,
        val path: String,
        val isDir: Boolean,
        val size: Long,
        val lastModified: Long
    )

    override fun destroy() {
        exitProcess(0)
    }

    override fun exists(path: String): Boolean = File(path).exists()

    override fun isDirectory(path: String): Boolean = File(path).isDirectory

    override fun mkdirs(path: String): Boolean {
        val f = File(path)
        return f.exists() || f.mkdirs()
    }

    override fun getFileSize(path: String): Long {
        val f = File(path)
        return if (f.exists() && f.isFile) f.length() else -1L
    }

    override fun listDirJson(path: String): String {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return "[]"
        val entries = dir.listFiles()?.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
        )?.map {
            RemoteFileEntry(
                name = it.name,
                path = it.absolutePath,
                isDir = it.isDirectory,
                size = if (it.isFile) it.length() else 0L,
                lastModified = it.lastModified()
            )
        } ?: emptyList()
        return gson.toJson(entries)
    }

    override fun copyFile(srcPath: String, dstPath: String): Boolean {
        return try {
            val src = File(srcPath)
            val dst = File(dstPath)
            if (!src.exists() || !src.isFile) return false
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output, bufferSize = 65536)
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun deletePath(path: String): Boolean {
        return try {
            val f = File(path)
            if (!f.exists()) return true
            if (f.isDirectory) f.deleteRecursively() else f.delete()
        } catch (e: Exception) {
            false
        }
    }

    override fun readBytes(path: String, offset: Long, length: Int): ByteArray? {
        return try {
            val f = File(path)
            if (!f.exists() || !f.isFile || offset < 0 || length <= 0) return null
            // Cap single binder transaction to 512 KB for Binder stability
            val safeLen = minOf(length, 512 * 1024, (f.length() - offset).toInt().coerceAtLeast(0))
            if (safeLen <= 0) return ByteArray(0)
            val buf = ByteArray(safeLen)
            RandomAccessFile(f, "r").use { raf ->
                raf.seek(offset)
                raf.readFully(buf)
            }
            buf
        } catch (e: Exception) {
            null
        }
    }

    override fun writeBytes(path: String, offset: Long, data: ByteArray?): Boolean {
        if (data == null) return false
        return try {
            val f = File(path)
            f.parentFile?.mkdirs()
            RandomAccessFile(f, "rw").use { raf ->
                raf.seek(offset)
                raf.write(data)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun appendBytes(path: String, data: ByteArray?): Boolean {
        if (data == null) return false
        return try {
            val f = File(path)
            f.parentFile?.mkdirs()
            FileOutputStream(f, true).use { fos ->
                fos.write(data)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun readText(path: String): String? {
        return try {
            val f = File(path)
            if (!f.exists() || !f.isFile) return null
            f.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    override fun writeText(path: String, content: String?): Boolean {
        if (content == null) return false
        return try {
            val f = File(path)
            f.parentFile?.mkdirs()
            f.writeText(content, Charsets.UTF_8)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun runShellCommand(command: String): String {
        return try {
            val proc = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val out = proc.inputStream.bufferedReader().readText()
            val err = proc.errorStream.bufferedReader().readText()
            proc.waitFor()
            if (out.isNotBlank()) out else err
        } catch (e: Exception) {
            "ERROR: ${e.message}"
        }
    }
}
