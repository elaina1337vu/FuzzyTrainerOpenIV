package com.fuzzy.traineropeniv.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.fuzzy.traineropeniv.BuildConfig
import com.fuzzy.traineropeniv.IFileOpsService
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

object ShizukuBridge {

    const val TARGET_PACKAGE = "com.thegwchr.fuzzy"
    const val GAME_ROOT = "/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/game"
    const val MODS_BACKUP_DIR = "/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/fuzzy_openiv_backup"
    const val ADDON_REGISTRY_FILE = "/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/fuzzy_addons_registry.json"
    const val TRAINER_CMD_FILE = "/storage/emulated/0/Android/data/com.thegwchr.fuzzy/files/game/fuzzy_trainer_cmd.json"

    private val gson = Gson()
    private var service: IFileOpsService? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _statusText = MutableStateFlow("Menunggu Shizuku...")
    val statusText: StateFlow<String> = _statusText

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, FileOpsUserService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("fileops_service")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IFileOpsService.Stub.asInterface(binder)
                _isConnected.value = true
                _statusText.value = "Shizuku aktif (Non-Root Shell UID ${Shizuku.getUid()})"
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            _isConnected.value = false
            _statusText.value = "Shizuku UserService terputus"
        }
    }

    fun isShizukuAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        isShizukuAvailable() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(requestCode: Int = 1001) {
        if (!isShizukuAvailable()) {
            _statusText.value = "Aplikasi Shizuku belum berjalan. Aktifkan Shizuku via Wireless Debugging."
            return
        }
        if (hasPermission()) {
            bindService()
        } else {
            Shizuku.requestPermission(requestCode)
        }
    }

    fun bindService() {
        if (!hasPermission()) return
        try {
            Shizuku.bindUserService(userServiceArgs, connection)
        } catch (e: Exception) {
            _statusText.value = "Gagal bind Shizuku: ${e.message}"
        }
    }

    fun unbindService() {
        try {
            Shizuku.unbindUserService(userServiceArgs, connection, true)
        } catch (_: Exception) {
        }
        service = null
        _isConnected.value = false
    }

    fun getService(): IFileOpsService? = service

    suspend fun listDirectory(path: String): List<FileOpsUserService.RemoteFileEntry> =
        withContext(Dispatchers.IO) {
            val svc = service ?: return@withContext emptyList()
            val json = svc.listDirJson(path) ?: "[]"
            val type = object : TypeToken<List<FileOpsUserService.RemoteFileEntry>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        }

    suspend fun readChunkedBytes(path: String, offset: Long, totalLength: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            val svc = service ?: return@withContext null
            val result = ByteArray(totalLength)
            var copied = 0
            val chunkSize = 256 * 1024
            while (copied < totalLength) {
                val toRead = minOf(chunkSize, totalLength - copied)
                val chunk = svc.readBytes(path, offset + copied, toRead) ?: return@withContext null
                if (chunk.isEmpty()) break
                System.arraycopy(chunk, 0, result, copied, chunk.size)
                copied += chunk.size
            }
            if (copied == totalLength) result else result.copyOf(copied)
        }

    suspend fun writeChunkedBytes(path: String, offset: Long, data: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            val svc = service ?: return@withContext false
            var written = 0
            val chunkSize = 256 * 1024
            while (written < data.size) {
                val toWrite = minOf(chunkSize, data.size - written)
                val slice = data.copyOfRange(written, written + toWrite)
                if (!svc.writeBytes(path, offset + written, slice)) return@withContext false
                written += toWrite
            }
            true
        }

    suspend fun isGameRunning(): Boolean = withContext(Dispatchers.IO) {
        val out = service?.runShellCommand("pidof $TARGET_PACKAGE") ?: ""
        out.trim().isNotEmpty()
    }
}
