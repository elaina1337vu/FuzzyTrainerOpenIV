package com.fuzzy.traineropeniv.openiv

import com.fuzzy.traineropeniv.data.AddonRegistry
import com.fuzzy.traineropeniv.data.SkinItem
import com.fuzzy.traineropeniv.data.VehicleItem
import com.fuzzy.traineropeniv.shizuku.ShizukuBridge
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object OpenIvManager {

    private val gson = Gson()

    suspend fun ensureGameFolderReady(): Boolean = withContext(Dispatchers.IO) {
        val svc = ShizukuBridge.getService() ?: return@withContext false
        svc.exists(ShizukuBridge.GAME_ROOT)
    }

    /**
     * Backup file asli sebelum melakukan replace ala OpenIV.
     */
    suspend fun backupFile(targetGameFilePath: String): Boolean = withContext(Dispatchers.IO) {
        val svc = ShizukuBridge.getService() ?: return@withContext false
        if (!svc.exists(targetGameFilePath)) return@withContext false
        val relName = targetGameFilePath.removePrefix(ShizukuBridge.GAME_ROOT).trimStart('/')
        val backupPath = "${ShizukuBridge.MODS_BACKUP_DIR}/$relName.bak"
        if (svc.exists(backupPath)) return@withContext true // Jangan timpa backup asli pertama
        svc.copyFile(targetGameFilePath, backupPath)
    }

    /**
     * Replace langsung file aset (mobil/skin/rpf/meta) di direktori game dengan backup otomatis.
     */
    suspend fun replaceGameFile(localModFilePath: String, targetGameFilePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val svc = ShizukuBridge.getService()
                ?: return@withContext Result.failure(IllegalStateException("Shizuku belum terhubung."))
            backupFile(targetGameFilePath)
            val ok = svc.copyFile(localModFilePath, targetGameFilePath)
            if (ok) {
                Result.success("Replace sukses (backup tersimpan): ${File(targetGameFilePath).name}")
            } else {
                Result.failure(RuntimeException("Gagal menyalin file ke $targetGameFilePath"))
            }
        }

    /**
     * Restore file asli dari folder backup OpenIV.
     */
    suspend fun restoreFromBackup(targetGameFilePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val svc = ShizukuBridge.getService()
                ?: return@withContext Result.failure(IllegalStateException("Shizuku belum terhubung."))
            val relName = targetGameFilePath.removePrefix(ShizukuBridge.GAME_ROOT).trimStart('/')
            val backupPath = "${ShizukuBridge.MODS_BACKUP_DIR}/$relName.bak"
            if (!svc.exists(backupPath)) {
                return@withContext Result.failure(IllegalStateException("Backup tidak ditemukan untuk file ini."))
            }
            val ok = svc.copyFile(backupPath, targetGameFilePath)
            if (ok) Result.success("File asli berhasil direstore.")
            else Result.failure(RuntimeException("Gagal restore backup."))
        }

    /**
     * Install Add-on Vehicle atau Add-on Skin:
     * 1. Salin dlc.rpf ke update/x64/dlcpacks/<dlcName>/dlc.rpf
     * 2. Tambahkan entri ke dlclist.xml (jika tersedia sebagai file terbuka di update/common/data/dlclist.xml)
     * 3. Daftarkan spawnName ke registry Add-on agar langsung muncul di Floating Trainer!
     */
    suspend fun installAddonDlc(
        dlcFolderName: String,
        localDlcRpfPath: String,
        spawnName: String,
        displayName: String,
        isSkinAddon: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val svc = ShizukuBridge.getService()
            ?: return@withContext Result.failure(IllegalStateException("Shizuku belum terhubung."))

        val cleanDlc = dlcFolderName.trim().lowercase().replace(" ", "_")
        val cleanSpawn = spawnName.trim().lowercase()
        val dstDir = "${ShizukuBridge.GAME_ROOT}/update/x64/dlcpacks/$cleanDlc"
        val dstRpf = "$dstDir/dlc.rpf"

        svc.mkdirs(dstDir)
        if (!svc.copyFile(localDlcRpfPath, dstRpf)) {
            return@withContext Result.failure(RuntimeException("Gagal menyalin dlc.rpf ke $dstRpf"))
        }

        // Update dlclist.xml jika folder update/common/data/dlclist.xml terbuka
        val dlcListPath = "${ShizukuBridge.GAME_ROOT}/update/common/data/dlclist.xml"
        val xmlNote = if (svc.exists(dlcListPath)) {
            backupFile(dlcListPath)
            val xml = svc.readText(dlcListPath) ?: ""
            val itemTag = "<Item>dlcpacks:/$cleanDlc/</Item>"
            if (!xml.contains(itemTag, ignoreCase = true)) {
                val updated = xml.replace("</Paths>", "    $itemTag\n</Paths>")
                svc.writeText(dlcListPath, updated)
                "dlclist.xml diperbarui otomatis."
            } else {
                "Entri sudah ada di dlclist.xml."
            }
        } else {
            "dlc.rpf terpasang; tambahkan <Item>dlcpacks:/$cleanDlc/</Item> di update.rpf -> dlclist.xml."
        }

        // Simpan ke registry Add-on Trainer
        val registry = loadAddonRegistry()
        if (!registry.dlcNames.contains(cleanDlc)) registry.dlcNames.add(cleanDlc)
        if (isSkinAddon) {
            if (registry.addonSkins.none { it.modelName == cleanSpawn }) {
                registry.addonSkins.add(SkinItem(displayName, cleanSpawn, "Add-on", isAddon = true))
            }
        } else {
            if (registry.addonVehicles.none { it.spawnName == cleanSpawn }) {
                registry.addonVehicles.add(VehicleItem(displayName, cleanSpawn, "Add-on", isAddon = true))
            }
        }
        saveAddonRegistry(registry)

        Result.success("Add-on '$displayName' ($cleanSpawn) terpasang! $xmlNote")
    }

    suspend fun loadAddonRegistry(): AddonRegistry = withContext(Dispatchers.IO) {
        val svc = ShizukuBridge.getService() ?: return@withContext AddonRegistry()
        val raw = svc.readText(ShizukuBridge.ADDON_REGISTRY_FILE)
        if (raw.isNullOrBlank()) AddonRegistry()
        else try {
            gson.fromJson(raw, AddonRegistry::class.java) ?: AddonRegistry()
        } catch (_: Exception) {
            AddonRegistry()
        }
    }

    suspend fun saveAddonRegistry(registry: AddonRegistry): Boolean = withContext(Dispatchers.IO) {
        val svc = ShizukuBridge.getService() ?: return@withContext false
        svc.writeText(ShizukuBridge.ADDON_REGISTRY_FILE, gson.toJson(registry))
    }
}
