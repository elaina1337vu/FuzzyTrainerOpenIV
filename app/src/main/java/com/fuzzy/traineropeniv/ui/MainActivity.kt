package com.fuzzy.traineropeniv.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fuzzy.traineropeniv.databinding.ActivityMainBinding
import com.fuzzy.traineropeniv.openiv.OpenIvManager
import com.fuzzy.traineropeniv.openiv.Rpf7Archive
import com.fuzzy.traineropeniv.shizuku.FileOpsUserService
import com.fuzzy.traineropeniv.shizuku.ShizukuBridge
import com.fuzzy.traineropeniv.trainer.FloatingTrainerService
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentDir = ShizukuBridge.GAME_ROOT
    private var currentEntries: List<FileOpsUserService.RemoteFileEntry> = emptyList()
    private var pendingReplaceTargetPath: String? = null
    private var pendingAddonMeta: Quadruple<String, String, String, Boolean>? = null

    data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            ShizukuBridge.bindService()
        } else {
            toast("Izin Shizuku ditolak.")
        }
    }

    private val pickModFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            val cachedFile = copyUriToCache(uri) ?: run {
                toast("Gagal membaca file mod yang dipilih.")
                return@registerForActivityResult
            }
            val replaceTarget = pendingReplaceTargetPath
            val addonMeta = pendingAddonMeta
            if (replaceTarget != null) {
                pendingReplaceTargetPath = null
                lifecycleScope.launch {
                    val res = OpenIvManager.replaceGameFile(cachedFile.absolutePath, replaceTarget)
                    toast(res.getOrElse { "Error: ${it.message}" })
                    loadDirectory(currentDir)
                }
            } else if (addonMeta != null) {
                pendingAddonMeta = null
                lifecycleScope.launch {
                    val res = OpenIvManager.installAddonDlc(
                        dlcFolderName = addonMeta.first,
                        localDlcRpfPath = cachedFile.absolutePath,
                        spawnName = addonMeta.second,
                        displayName = addonMeta.third,
                        isSkinAddon = addonMeta.fourth
                    )
                    toast(res.getOrElse { "Error: ${it.message}" })
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)

        lifecycleScope.launch {
            ShizukuBridge.statusText.collect { binding.tvShizukuStatus.text = it }
        }
        lifecycleScope.launch {
            ShizukuBridge.isConnected.collect { connected ->
                if (connected) loadDirectory(currentDir)
            }
        }

        binding.btnConnectShizuku.setOnClickListener {
            ShizukuBridge.requestPermission()
        }

        binding.btnStartTrainer.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                toast("Aktifkan izin Display over other apps terlebih dahulu.")
                return@setOnClickListener
            }
            startForegroundService(Intent(this, FloatingTrainerService::class.java))
            toast("Floating Trainer aktif! Buka game com.thegwchr.fuzzy.")
        }

        binding.btnLaunchGame.setOnClickListener {
            val launch = packageManager.getLaunchIntentForPackage(ShizukuBridge.TARGET_PACKAGE)
            if (launch != null) startActivity(launch)
            else toast("Game com.thegwchr.fuzzy tidak terpasang di perangkat ini.")
        }

        binding.btnInstallAddon.setOnClickListener { showInstallAddonDialog() }

        binding.btnUpDir.setOnClickListener {
            if (currentDir != ShizukuBridge.GAME_ROOT) {
                val parent = File(currentDir).parent ?: ShizukuBridge.GAME_ROOT
                loadDirectory(parent)
            }
        }

        binding.lvOpenIvFiles.setOnItemClickListener { _, _, position, _ ->
            val item = currentEntries.getOrNull(position) ?: return@setOnItemClickListener
            if (item.isDir) {
                loadDirectory(item.path)
            } else {
                showFileActionsDialog(item)
            }
        }

        if (ShizukuBridge.hasPermission()) {
            ShizukuBridge.bindService()
        }
    }

    private fun loadDirectory(path: String) {
        lifecycleScope.launch {
            currentDir = path
            binding.tvCurrentPath.text = path
            val entries = ShizukuBridge.listDirectory(path)
            currentEntries = entries
            val labels = entries.map {
                val icon = when {
                    it.isDir -> "[DIR]"
                    it.name.endsWith(".rpf", ignoreCase = true) -> "[RPF7]"
                    else -> "[FILE]"
                }
                "$icon ${it.name}"
            }
            binding.lvOpenIvFiles.adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_list_item_1,
                labels
            )
        }
    }

    private fun showFileActionsDialog(entry: FileOpsUserService.RemoteFileEntry) {
        val options = mutableListOf("Replace File Ini (Backup Otomatis)", "Restore dari Backup")
        if (entry.name.endsWith(".rpf", ignoreCase = true)) {
            options.add(0, "Inspect Isi RPF7 (OpenIV)")
        }
        AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    "Inspect Isi RPF7 (OpenIV)" -> inspectRpf7(entry.path)
                    "Replace File Ini (Backup Otomatis)" -> {
                        pendingReplaceTargetPath = entry.path
                        pickModFileLauncher.launch(arrayOf("*/*"))
                    }
                    "Restore dari Backup" -> lifecycleScope.launch {
                        val res = OpenIvManager.restoreFromBackup(entry.path)
                        toast(res.getOrElse { "Error: ${it.message}" })
                    }
                }
            }
            .show()
    }

    private fun inspectRpf7(rpfPath: String) {
        lifecycleScope.launch {
            val parsed = Rpf7Archive.parseHeaderAndToc(rpfPath)
            val headerInfo = parsed.header?.let {
                "Enkripsi: ${it.encryptionName}\nTotal Entri: ${it.entryCount}"
            } ?: "Header tidak terbaca"

            if (parsed.error != null) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("RPF7 Inspector")
                    .setMessage("$headerInfo\n\n${parsed.error}")
                    .setPositiveButton("Tutup", null)
                    .show()
                return@launch
            }

            val names = parsed.entries.take(100).map {
                val tag = if (it.isDirectory) "[DIR]" else "[${it.uncompressedSize} B]"
                "$tag ${it.name}"
            }.toTypedArray()

            AlertDialog.Builder(this@MainActivity)
                .setTitle("Isi RPF7 (${parsed.entries.size} entri)")
                .setItems(names, null)
                .setPositiveButton("Tutup", null)
                .show()
        }
    }

    private fun showInstallAddonDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etDlcName = EditText(this).apply { hint = "Nama folder DLC (contoh: gtr35)" }
        val etSpawnName = EditText(this).apply { hint = "Nama spawn model (contoh: gtr35)" }
        val etDisplayName = EditText(this).apply { hint = "Nama tampilan di Trainer (contoh: Nissan GT-R R35)" }
        val swIsSkin = Switch(this).apply { text = "Tipe Add-on Skin / Ped (Nonaktif = Kendaraan)" }

        layout.addView(etDlcName)
        layout.addView(etSpawnName)
        layout.addView(etDisplayName)
        layout.addView(swIsSkin)

        AlertDialog.Builder(this)
            .setTitle("Install Add-on (OpenIV)")
            .setView(layout)
            .setPositiveButton("Pilih File dlc.rpf") { _, _ ->
                val dlc = etDlcName.text.toString().trim()
                val spawn = etSpawnName.text.toString().trim()
                val display = etDisplayName.text.toString().trim().ifEmpty { spawn }
                if (dlc.isEmpty() || spawn.isEmpty()) {
                    toast("Nama DLC dan nama spawn wajib diisi.")
                    return@setPositiveButton
                }
                pendingAddonMeta = Quadruple(dlc, spawn, display, swIsSkin.isChecked)
                pickModFileLauncher.launch(arrayOf("*/*"))
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun copyUriToCache(uri: Uri): File? {
        return try {
            val outFile = File(cacheDir, "mod_temp_${System.currentTimeMillis()}.bin")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
    }
}
