package com.fuzzy.traineropeniv.trainer

import android.net.LocalSocket
import android.net.LocalSocketAddress
import com.fuzzy.traineropeniv.shizuku.ShizukuBridge
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Mengirim perintah Trainer ke game com.thegwchr.fuzzy.
 * 1. Mencoba Local Unix Socket (@fuzzy_trainer_ipc) jika native script hook aktif di proses game.
 * 2. Fallback ke file antrean JSON via Shizuku (fuzzy_trainer_cmd.json) di direktori game.
 */
object TrainerCommandBridge {

    private const val SOCKET_NAME = "fuzzy_trainer_ipc"
    private val gson = Gson()

    data class TrainerCommand(
        val action: String,
        val payload: Map<String, Any>,
        val timestamp: Long = System.currentTimeMillis()
    )

    suspend fun sendCommand(action: String, payload: Map<String, Any>): String =
        withContext(Dispatchers.IO) {
            val cmd = TrainerCommand(action, payload)
            val json = gson.toJson(cmd)

            // Jalur 1: Coba koneksi IPC real-time (jika modul hook/script di dalam game aktif)
            val socketOk = trySendLocalSocket(json)
            if (socketOk) {
                return@withContext "Terkirim via IPC Real-time: $action"
            }

            // Jalur 2: Tulis antrean perintah via Shizuku non-root ke folder game
            val svc = ShizukuBridge.getService()
            if (svc != null && svc.writeText(ShizukuBridge.TRAINER_CMD_FILE, json)) {
                "Tersimpan ke antrean Shizuku ($action). Membutuhkan bridge/hook di game untuk eksekusi real-time."
            } else {
                "Gagal kirim perintah: pastikan Shizuku aktif."
            }
        }

    private fun trySendLocalSocket(json: String): Boolean {
        return try {
            LocalSocket().use { socket ->
                socket.connect(LocalSocketAddress(SOCKET_NAME, LocalSocketAddress.Namespace.ABSTRACT))
                socket.outputStream.write((json + "\n").toByteArray(Charsets.UTF_8))
                socket.outputStream.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
