package com.fuzzy.traineropeniv.trainer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.fuzzy.traineropeniv.R
import com.fuzzy.traineropeniv.data.AddonRegistry
import com.fuzzy.traineropeniv.data.TrainerCatalog
import com.fuzzy.traineropeniv.openiv.OpenIvManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FloatingTrainerService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var menuView: View? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var addonRegistry = AddonRegistry()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        showFloatingBubble()
        scope.launch {
            addonRegistry = OpenIvManager.loadAddonRegistry()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "fuzzy_trainer_overlay"
        val channel = NotificationChannel(
            channelId,
            "GTA V Fuzzy Trainer Overlay",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Fuzzy GTA V Trainer Aktif")
            .setContentText("Ketuk ikon melayang di dalam game com.thegwchr.fuzzy")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .build()
        startForeground(101, notification)
    }

    private fun showFloatingBubble() {
        val inflater = LayoutInflater.from(this)
        bubbleView = inflater.inflate(R.layout.overlay_bubble, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 220
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        bubbleView?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(bubbleView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(event.rawX - touchX) < 12 &&
                        kotlin.math.abs(event.rawY - touchY) < 12
                    ) {
                        toggleMenu()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(bubbleView, params)
    }

    private fun toggleMenu() {
        if (menuView != null) {
            windowManager.removeView(menuView)
            menuView = null
            return
        }

        val inflater = LayoutInflater.from(this)
        val root = inflater.inflate(R.layout.overlay_trainer_menu, null)
        menuView = root

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        setupTrainerControls(root)
        windowManager.addView(root, params)
    }

    private fun setupTrainerControls(root: View) {
        val tvStatus = root.findViewById<TextView>(R.id.tvOverlayStatus)
        val container = root.findViewById<LinearLayout>(R.id.tabContentContainer)

        root.findViewById<Button>(R.id.btnCloseMenu).setOnClickListener { toggleMenu() }

        fun send(action: String, payload: Map<String, Any>) {
            scope.launch {
                val msg = TrainerCommandBridge.sendCommand(action, payload)
                tvStatus.text = msg
                Toast.makeText(this@FloatingTrainerService, msg, Toast.LENGTH_SHORT).show()
            }
        }

        fun renderPlayerTab() {
            container.removeAllViews()
            val moneyInput = EditText(this).apply {
                hint = "Jumlah Uang (contoh: 1000000)"
                setText("1000000")
                setTextColor(0xFFFFFFFF.toInt())
                setHintTextColor(0xFFAAAAAA.toInt())
            }
            val btnAddMoney = Button(this).apply {
                text = "+ Tambah Uang"
                setOnClickListener {
                    val amt = moneyInput.text.toString().toLongOrNull() ?: 1000000L
                    send("add_money", mapOf("amount" to amt))
                }
            }
            val btnMaxHealth = Button(this).apply {
                text = "Isi Nyawa & Armor Penuh"
                setOnClickListener { send("heal_full", mapOf("health" to 200, "armor" to 100)) }
            }
            val swGodMode = Switch(this).apply {
                text = "God Mode (Kebal)"
                setTextColor(0xFFFFFFFF.toInt())
                setOnCheckedChangeListener { _, checked ->
                    send("god_mode", mapOf("enabled" to checked))
                }
            }
            val swNeverWanted = Switch(this).apply {
                text = "Never Wanted (Anti Polisi)"
                setTextColor(0xFFFFFFFF.toInt())
                setOnCheckedChangeListener { _, checked ->
                    send("never_wanted", mapOf("enabled" to checked))
                }
            }
            container.addView(moneyInput)
            container.addView(btnAddMoney)
            container.addView(btnMaxHealth)
            container.addView(swGodMode)
            container.addView(swNeverWanted)
        }

        fun renderVehicleTab() {
            container.removeAllViews()
            val spCategory = Spinner(this)
            spCategory.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                TrainerCatalog.vehicleCategories
            )
            val spVehicle = Spinner(this)
            val etAddonSpawn = EditText(this).apply {
                hint = "Nama Spawn Add-on manual (mis: gtr35)"
                setTextColor(0xFFFFFFFF.toInt())
                setHintTextColor(0xFFAAAAAA.toInt())
            }

            fun refreshVehicleList(category: String) {
                val list = if (category == "Add-on") {
                    addonRegistry.addonVehicles
                } else {
                    TrainerCatalog.defaultVehicles.filter { it.category == category }
                }
                val labels = if (list.isEmpty()) listOf("(Belum ada add-on terdaftar)")
                else list.map { "${it.displayName} [${it.spawnName}]" }
                spVehicle.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    labels
                )
                spVehicle.tag = list
            }

            spCategory.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    refreshVehicleList(TrainerCatalog.vehicleCategories[position])
                }
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }

            val btnSpawn = Button(this).apply {
                text = "Spawn Kendaraan Terpilih"
                setOnClickListener {
                    val manual = etAddonSpawn.text.toString().trim()
                    if (manual.isNotEmpty()) {
                        send("spawn_vehicle", mapOf("model" to manual, "addon" to true))
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        val items = spVehicle.tag as? List<com.fuzzy.traineropeniv.data.VehicleItem>
                        val chosen = items?.getOrNull(spVehicle.selectedItemPosition)
                        if (chosen != null) {
                            send("spawn_vehicle", mapOf("model" to chosen.spawnName, "addon" to chosen.isAddon))
                        }
                    }
                }
            }

            container.addView(spCategory)
            container.addView(spVehicle)
            container.addView(etAddonSpawn)
            container.addView(btnSpawn)
        }

        fun renderWeatherTab() {
            container.removeAllViews()
            val spWeather = Spinner(this)
            spWeather.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                TrainerCatalog.weathers
            )
            val btnApply = Button(this).apply {
                text = "Terapkan Cuaca"
                setOnClickListener {
                    val w = TrainerCatalog.weathers[spWeather.selectedItemPosition]
                    send("set_weather", mapOf("weather" to w))
                }
            }
            container.addView(spWeather)
            container.addView(btnApply)
        }

        fun renderTeleportTab() {
            container.removeAllViews()
            val spSpot = Spinner(this)
            spSpot.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                TrainerCatalog.teleportSpots.map { it.name }
            )
            val btnTpPreset = Button(this).apply {
                text = "Teleport ke Lokasi Preset"
                setOnClickListener {
                    val s = TrainerCatalog.teleportSpots[spSpot.selectedItemPosition]
                    send("teleport", mapOf("x" to s.x, "y" to s.y, "z" to s.z, "name" to s.name))
                }
            }
            val btnTpWaypoint = Button(this).apply {
                text = "Teleport ke Waypoint Peta"
                setOnClickListener { send("teleport_waypoint", mapOf("waypoint" to true)) }
            }
            container.addView(spSpot)
            container.addView(btnTpPreset)
            container.addView(btnTpWaypoint)
        }

        fun renderSkinTab() {
            container.removeAllViews()
            val allSkins = TrainerCatalog.defaultSkins + addonRegistry.addonSkins
            val spSkin = Spinner(this)
            spSkin.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                allSkins.map { "${it.displayName} (${it.category}) [${it.modelName}]" }
            )
            val etAddonSkin = EditText(this).apply {
                hint = "Nama Model Skin Add-on manual"
                setTextColor(0xFFFFFFFF.toInt())
                setHintTextColor(0xFFAAAAAA.toInt())
            }
            val btnApplySkin = Button(this).apply {
                text = "Ganti Skin Karakter"
                setOnClickListener {
                    val manual = etAddonSkin.text.toString().trim()
                    if (manual.isNotEmpty()) {
                        send("set_skin", mapOf("model" to manual, "addon" to true))
                    } else {
                        val chosen = allSkins[spSkin.selectedItemPosition]
                        send("set_skin", mapOf("model" to chosen.modelName, "addon" to chosen.isAddon))
                    }
                }
            }
            container.addView(spSkin)
            container.addView(etAddonSkin)
            container.addView(btnApplySkin)
        }

        root.findViewById<Button>(R.id.tabPlayer).setOnClickListener { renderPlayerTab() }
        root.findViewById<Button>(R.id.tabVehicle).setOnClickListener { renderVehicleTab() }
        root.findViewById<Button>(R.id.tabWeather).setOnClickListener { renderWeatherTab() }
        root.findViewById<Button>(R.id.tabTeleport).setOnClickListener { renderTeleportTab() }
        root.findViewById<Button>(R.id.tabSkin).setOnClickListener { renderSkinTab() }

        renderPlayerTab()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        bubbleView?.let { windowManager.removeView(it) }
        menuView?.let { windowManager.removeView(it) }
    }
}
