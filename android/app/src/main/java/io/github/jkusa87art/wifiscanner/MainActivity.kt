package io.github.jkusa87art.wifiscanner

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.*
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** WiFi Scanner by Paker — znajdzie każdą sieć. */
class MainActivity : Activity() {
    /** Pilot telewizora i klawiatura: strzałki chodzą po przyciskach. */
    override fun dispatchKeyEvent(e: android.view.KeyEvent) = PakerPilot.key(this, e, if (PakerAds.wide(this) && need.visibility != View.VISIBLE) scanBtn else null) || super.dispatchKeyEvent(e)


    data class Net(
        val ssid: String, val bssid: String, val dbm: Int, val freq: Int, val channel: Int,
        val band: String, val security: String, val secLevel: Int, val width: Int, val std: String,
        val hidden: Boolean = false, val ap: String = "", val vendor: String = "", val guess: String = "",
        val distance: Int = 0, val connected: Boolean = false, val rate: Int = 0, val centerFreq: Int = 0,
    )

    /** Obciążenie kanału: 0–100 % (szacunek z mocy i liczby nakładających się sieci). */
    data class Load(val ch: Int, val load: Int, val count: Int)

    private var dark = true
    private val BG get() = Color.parseColor(if (dark) "#0B101B" else "#F6F7FA")
    private val PANEL get() = Color.parseColor(if (dark) "#141B2A" else "#FFFFFF")
    private val CARD get() = Color.parseColor(if (dark) "#141B2A" else "#FFFFFF")
    private val LINE get() = Color.parseColor(if (dark) "#263147" else "#E1E6EE")
    private val INK get() = Color.parseColor(if (dark) "#F3F6FB" else "#101828")
    private val ACC = Color.parseColor("#F97316")
    private val NAJ get() = Color.parseColor(if (dark) "#3B9EFF" else "#1556A5") // najlepsze zabezpieczenie
    private val MUT get() = Color.parseColor(if (dark) "#B3BFD3" else "#4B5870")
    private val OK get() = Color.parseColor(if (dark) "#34C98B" else "#0E8F5B")
    private val WARN get() = Color.parseColor(if (dark) "#F5B53D" else "#A86A00")
    private val BAD get() = Color.parseColor(if (dark) "#F0586B" else "#C9283E")

    private lateinit var wifi: WifiManager
    private val ui = Handler(Looper.getMainLooper())
    private var nets: List<Net> = emptyList()
    private var rawNets: List<ScanResult> = emptyList()
    private var connBssid: String? = null
    private var connRate = 0
    private var oui: Map<String, String> = emptyMap()
    private var paused = false
    private var chartBand: String? = null
    private var selected: String? = null
    private var finder = false
    private var tone: ToneGenerator? = null
    private var receiverOn = false
    private var lastRequest = -31000L
    private var pendingScan = false
    private var resumed = false

    private lateinit var list: ListView
    private lateinit var adapter: NetAdapter
    private lateinit var chart: ChartView
    private lateinit var status: TextView
    private lateinit var rec: TextView
    private lateinit var meterBox: LinearLayout
    private lateinit var meterValue: TextView
    private lateinit var meterHint: TextView
    private lateinit var finderBtn: Button
    private lateinit var pauseBtn: Button
    private lateinit var scanBtn: Button
    private lateinit var connLine: TextView
    private lateinit var tabNets: Button
    private lateinit var tabChan: Button
    private lateinit var chanView: LinearLayout
    private lateinit var bandRow: LinearLayout
    private lateinit var tabs: LinearLayout
    private var chanOpen = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- cykl życia
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        T.init(this); dark = T.dark(this)
        wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        buildUi()
        loadOui()
        ensurePermissions()
        PakerWersja.check(this, "wifi-scanner", T.lang(this))
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (!receiverOn) {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
            val f = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION).apply { addAction(WifiManager.WIFI_STATE_CHANGED_ACTION) }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(switched, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(switched, f)
            receiverOn = true
        }
        startLoop()
    }

    override fun onPause() {
        resumed = false
        pendingScan = false
        super.onPause()
        ui.removeCallbacksAndMessages(null)
        if (receiverOn) { unregisterReceiver(scanReceiver); unregisterReceiver(switched); receiverOn = false }
    }

    override fun onDestroy() { tone?.release(); super.onDestroy() }

    // ---------------------------------------------------------------- uprawnienia
    private fun hasPermission(): Boolean {
        val loc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return loc
    }

    private fun ensurePermissions() {
        if (hasPermission()) return
        val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.NEARBY_WIFI_DEVICES
        requestPermissions(p.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        getSharedPreferences("paker", MODE_PRIVATE).edit().putBoolean("asked", true).apply()
        if (resumed) startLoop()
    }

    private fun locationEnabled(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    // ---------------------------------------------------------------- czego brakuje do skanowania: duża karta i okno
    private lateinit var need: LinearLayout
    private lateinit var right: LinearLayout
    private lateinit var needTitle: TextView
    private lateinit var needButton: Button
    private lateinit var needText: TextView
    private var needAsked = ""

    /** true = nie da się skanować; na środku ekranu dużymi literami jest napisane, co włączyć. */
    private fun blocked(): Boolean {
        val (key, info) = when {
            !hasPermission() -> "needPerm" to "needText"
            !locationEnabled() -> "needLoc" to "needText"
            !wifi.isWifiEnabled -> "needWifi" to "wifiOff"
            else -> "" to ""
        }
        need.visibility = if (key.isEmpty()) View.GONE else View.VISIBLE
        if (key.isEmpty()) { needAsked = ""; return false }
        status.text = T(when (key) { "needPerm" -> "locPerm"; "needLoc" -> "locOn"; else -> "wifiOff" })
        needTitle.text = T(key); needText.text = T(info)
        if (PakerAds.wide(this) && !needButton.isInTouchMode && right.findFocus() == null) needButton.requestFocus()
        if (needAsked != key && resumed && key != "needPerm") { // samo wyskakuje, raz dla każdego powodu
            needAsked = key
            android.app.AlertDialog.Builder(this, if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle(T(key)).setMessage(T(info)).setPositiveButton(T("turnOn")) { _, _ -> openNeed() }.setNegativeButton(T("later"), null).show()
        }
        return true
    }

    private fun openNeed() {
        if (!hasPermission()) {
            // po dwóch odmowach Android nie pokazuje już pytania, więc prowadzimy do ustawień programu
            if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) && getSharedPreferences("paker", MODE_PRIVATE).getBoolean("asked", false))
                open(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
            else ensurePermissions()
        } else if (!locationEnabled()) open(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        else open(Intent(if (Build.VERSION.SDK_INT >= 29) android.provider.Settings.Panel.ACTION_WIFI else android.provider.Settings.ACTION_WIFI_SETTINGS))
    }

    /** Telewizory nie mają wszystkich okien ustawień, wtedy otwieramy ustawienia ogólne. */
    private fun open(i: Intent) { for (x in listOf(i, Intent(android.provider.Settings.ACTION_SETTINGS))) try { startActivity(x); return } catch (_: Exception) { } }

    /** GPS albo Wi-Fi włączone z paska szybkich ustawień: skanujemy od razu. */
    private val switched = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { if (resumed) startLoop() }
    }

    // ---------------------------------------------------------------- skanowanie
    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (!resumed || (!pendingScan && paused)) return
            pendingScan = false
            readResults(i?.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false) == true)
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!paused) doScan()
            ui.postDelayed(this, 31000)
        }
    }

    private fun startLoop() {
        if (resumed) { ui.removeCallbacks(loop); ui.post(loop) }
    }

    @Suppress("DEPRECATION")
    private fun doScan() {
        if (blocked()) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastRequest < 31000L) { readResults(false); return }
        lastRequest = now
        pendingScan = try { wifi.startScan() } catch (e: SecurityException) { false }
        if (pendingScan) status.text = T("scanning")
        else readResults(false)
    }

    @Suppress("DEPRECATION")
    private fun readResults(fresh: Boolean) {
        val raw: List<ScanResult> = try { wifi.scanResults } catch (e: SecurityException) { status.text = T("locPerm"); return }
        rawNets = raw
        try {
            val ci = wifi.connectionInfo
            val b = ci?.bssid
            if (ci != null && b != null && b != "02:00:00:00:00:00") { connBssid = b.lowercase(); connRate = ci.linkSpeed } else connBssid = null
        } catch (e: Exception) { connBssid = null }
        rebuild()
        val newest = raw.maxOfOrNull { it.timestamp } ?: 0L
        val age = if (newest > 0) ((SystemClock.elapsedRealtimeNanos() / 1000 - newest) / 1000000).coerceAtLeast(0) else null
        status.text = "${T("nets")}: ${nets.size} · ${T(if (fresh) "fresh" else "cached")}" + (if (age != null) " · ${age}s" else "")
        refresh()
    }

    /** Przelicza listę z ostatnich wyników (też po załadowaniu tabeli producentów). */
    private fun rebuild() {
        val base = rawNets.filter { it.BSSID?.matches(Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")) == true }.map { toNet(it) }.distinctBy { it.bssid }
        val visible = base.filter { !it.hidden }.groupBy { it.ap }.mapValues { (_, rows) -> rows.firstOrNull()?.takeIf { rows.map { r -> r.ssid }.distinct().size == 1 } }
        nets = base.map { n ->
            val sib = visible[n.ap]?.takeIf { it !== n }
            val own = vendorOf(n.bssid)
            val v = own
            val isConn = n.bssid == connBssid
            n.copy(
                vendor = v, guess = if (n.hidden && sib != null) sib.ssid else "", connected = isConn,
                rate = if (isConn) connRate else 0,
                std = n.std,
            )
        }.sortedByDescending { it.dbm }
        if (selected != null && nets.none { it.bssid == selected }) selected = null
    }

    // ---------------------------------------------------------------- producent z adresu BSSID (tabela IEEE w assets/oui.txt)
    private fun loadOui() {
        Thread {
            try {
                val m = HashMap<String, String>(70000)
                assets.open("oui.txt").bufferedReader().useLines { seq ->
                    seq.forEach { line -> if (line.length > 7 && line[6] == ';') m[line.substring(0, 6)] = line.substring(7) }
                }
                oui = m
                ui.post { if (rawNets.isNotEmpty()) { rebuild(); refresh() } }
            } catch (_: Exception) { }
        }.start()
    }

    private fun vendorOf(bssid: String): String {
        val hex = bssid.replace(":", "").uppercase()
        if (hex.length < 6) return ""
        val first = hex.substring(0, 2).toIntOrNull(16) ?: return ""
        if ((first and 3) != 0) return ""
        return oui[hex.substring(0, 6)] ?: ""
    }

    /** Przybliżona odległość (swobodna propagacja) — tylko szacunek, ściany tłumią sygnał. */
    private fun distanceOf(dbm: Int, f: Int): Int {
        if (f == 0) return 0
        val d = 10.0.pow((27.55 - 20 * log10(f.toDouble()) + abs(dbm)) / 20.0)
        return if (d < 1) 1 else d.roundToInt()
    }

    // ---------------------------------------------------------------- model
    private fun channelOf(f: Int): Int = when {
        f == 2484 -> 14
        f == 5935 -> 2
        f in 2412..2472 && (f - 2407) % 5 == 0 -> (f - 2407) / 5
        f in 5005..5895 && f % 5 == 0 -> (f - 5000) / 5
        f in 5955..7115 && (f - 5950) % 5 == 0 -> (f - 5950) / 5
        else -> 0
    }

    private fun toNet(r: ScanResult): Net {
        val cap = r.capabilities.uppercase()
        val (sec, lvl) = when {
            cap.contains("WEP") -> "WEP" to 0
            cap.contains("SAE") -> (if (cap.contains("PSK") || cap.contains("WPA2")) "WPA2/WPA3" else "WPA3") to 3
            cap.contains("OWE") -> "Enhanced Open (OWE)" to 2
            cap.contains("RSN") || cap.contains("WPA2") -> "WPA2" to (if (cap.contains("TKIP") && !cap.contains("CCMP")) 1 else 2)
            cap.contains("WPA") -> "WPA" to 1
            else -> T("open") to 0
        }
        val width = when (r.channelWidth) { 0 -> 20; 1 -> 40; 2 -> 80; 3 -> 160; 4 -> 80; 5 -> 320; else -> 0 }
        val band = when { r.frequency == 5935 || r.frequency in 5955..7115 -> "6 GHz"; r.frequency in 5005..5895 -> "5 GHz"; r.frequency in 2412..2484 -> "2.4 GHz"; else -> "" }
        val std = if (Build.VERSION.SDK_INT >= 30) when (r.wifiStandard) {
            4 -> "Wi-Fi 4"; 5 -> "Wi-Fi 5"; 6 -> if (band == "6 GHz") "Wi-Fi 6E" else "Wi-Fi 6"
            7 -> "802.11ad"; 8 -> "Wi-Fi 7"; 1 -> "802.11a/b/g"; else -> ""
        } else ""
        @Suppress("DEPRECATION") val rawName = r.SSID.orEmpty()
        val hidden = rawName.isBlank()
        val bssid = r.BSSID.lowercase()
        return Net(
            if (hidden) T("hidden") else rawName, bssid, r.level, r.frequency, channelOf(r.frequency), band, sec, lvl, width, std,
            hidden = hidden, ap = bssid.split(":").take(5).joinToString(":"), distance = distanceOf(r.level, r.frequency), centerFreq = r.centerFreq0,
        )
    }

    private fun colorOf(dbm: Int) = if (dbm >= -67) OK else if (dbm >= -78) WARN else BAD
    private fun secColor(l: Int) = when (l) { 0 -> BAD; 1 -> WARN; 2 -> OK; else -> NAJ }

    private fun blockOf(ch: Int, width: Int, band: String): Int {
        val step = max(1, width / 20) * 4
        val base = if (band == "6 GHz") 1 else if (ch >= 149) 149 else if (ch >= 100) 100 else if (ch in 36..99) 36 else 1
        return base + (ch - base) / step * step
    }

    private fun loads(band: String): List<Load> {
        val l = nets.filter { it.band == band && it.channel > 0 }
        val chans: List<Int> = when (band) {
            "2.4 GHz" -> (1..13).toList()
            "5 GHz" -> (l.map { it.channel } + listOf(36, 40, 44, 48, 149, 153, 157, 161)).distinct().sorted()
            else -> l.map { it.channel }.distinct().sorted()
        }
        return chans.map { ch ->
            var sum = 0.0; var cnt = 0
            for (n in l) {
                val pressure = ((n.dbm + 95) / 50.0).coerceIn(0.0, 1.0)
                val wide = n.width >= 40
                val ov = if (band == "2.4 GHz") {
                    val d = abs(ch - n.channel)
                    if (d >= (if (wide) 6 else 4)) 0.0 else 1 - d / (if (wide) 7.0 else 5.0)
                } else if (n.centerFreq > 0 && n.width > 0) {
                    val f = if (band == "6 GHz") (if (ch == 2) 5935 else 5950 + ch * 5) else 5000 + ch * 5
                    if (abs(f - n.centerFreq) < n.width / 2.0) 1.0 else 0.0
                } else if (blockOf(ch, n.width, band) == blockOf(n.channel, n.width, band)) 1.0 else 0.0
                if (ov > 0 && pressure > 0) { sum += ov * pressure; cnt++ }
            }
            Load(ch, (100 * (1 - exp(-sum / 1.2))).roundToInt(), cnt)
        }
    }

    /** Środek zajętego pasma w numerach kanałów: 80 MHz na kanale 36 zajmuje kanały 36–48, więc środek to 42. */
    private fun center(n: Net): Float {
        val w = n.width.coerceAtLeast(20)
        if (n.centerFreq > 0) {
            val c = when (n.band) { "2.4 GHz" -> (n.centerFreq - 2407) / 5f; "6 GHz" -> (n.centerFreq - 5950) / 5f; else -> (n.centerFreq - 5000) / 5f }
            if (abs(c - n.channel) <= w / 10f) return c
        }
        if (w == 20 || n.band == "2.4 GHz") return n.channel.toFloat()
        val first = if (n.band == "6 GHz") 1 else if (n.channel >= 149) 149 else 36
        val count = w / 20
        return first + (n.channel - first) / 4 / count * count * 4 + (count - 1) * 2f
    }

    /** Najmniej obciążony kanał (2.4 GHz: tylko 1/6/11; 5 GHz: bez kanałów DFS). */
    private fun bestChannel(band: String): Load? {
        if (nets.none { it.band == band }) return null
        var cand = loads(band)
        if (band == "2.4 GHz") cand = cand.filter { it.ch == 1 || it.ch == 6 || it.ch == 11 }
        if (band == "5 GHz") {
            cand = cand.filter { it.ch in listOf(36, 40, 44, 48) }
        }
        return cand.minWithOrNull(compareBy<Load>({ it.load }, { it.count }, { it.ch }))
    }

    // ---------------------------------------------------------------- interfejs
    private var arrange: () -> Unit = {}
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); arrange() }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG) }

        // standardowy nagłówek Paker: ikona, nazwa i na prawo od niej ustawienia
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(PANEL); minimumHeight = dp(52) }
        head.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher) }, LinearLayout.LayoutParams(dp(32), dp(32)))
        head.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(8), 0)
            addView(TextView(this@MainActivity).apply { text = PakerIcons.named(T("app")); textSize = 16f; setTextColor(INK); typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(this@MainActivity).apply { text = T("sub"); textSize = 12f; setTextColor(MUT) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(ImageView(this).apply {
            setImageBitmap(PakerIcons.gear(dp(36), INK)); contentDescription = T("settings"); isClickable = true; isFocusable = true; setOnClickListener { showSettings() }
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        root.addView(head)
        root.addView(View(this).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))

        // cztery główne przyciski w dwóch rzędach, żeby nazwy mieściły się w każdym języku
        val bar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(4)) }
        scanBtn = pill(T("scan"), 14f) { doScan() }.also { mark(it, true) }
        pauseBtn = pill(T("pause"), 14f) { togglePause() }
        finderBtn = pill(T("finder"), 14f) { toggleFinder() }
        val rows = mutableListOf<LinearLayout>()
        for (pair in listOf(listOf(scanBtn, pauseBtn), listOf(finderBtn, pill(T("export"), 14f) { export() }))) {
            bar.addView(LinearLayout(this).apply { pair.forEach { addView(it, cell(40)) }; rows += this }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        need = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(18), dp(18), dp(18), dp(18))
            background = shape(CARD, WARN, 14)
        }
        needTitle = TextView(this).apply { textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(INK); gravity = Gravity.CENTER }
        needText = TextView(this).apply { textSize = 16f; setTextColor(INK); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(14)) }
        need.addView(needTitle); need.addView(needText)
        needButton = pill(T("turnOn"), 17f) { openNeed() }.also { mark(it, true) }
        need.addView(needButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)))
        right.addView(need, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(12), dp(10), dp(12), dp(10)) })
        left.addView(bar)

        status = TextView(this).apply { setTextColor(MUT); textSize = 12f; setPadding(dp(16), 0, dp(16), dp(4)); text = T("ready") }
        left.addView(status)
        connLine = TextView(this).apply { setTextColor(OK); textSize = 12f; setPadding(dp(16), 0, dp(16), dp(6)); visibility = View.GONE }
        left.addView(connLine)

        meterBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        meterValue = TextView(this).apply { textSize = 56f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(OK) }
        meterHint = TextView(this).apply { textSize = 13f; setTextColor(MUT); gravity = Gravity.CENTER }
        meterBox.addView(meterValue); meterBox.addView(meterHint)
        left.addView(meterBox)

        // zakładki: Sieci (lista) | Kanały (wykres zatłoczenia i rekomendacje) – jedno i drugie naraz się nie mieści
        tabs = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), dp(8)) }
        tabNets = pill(T("nets"), 14f) { showView(false) }
        tabChan = pill(T("chans"), 14f) { showView(true) }
        tabs.addView(tabNets, cell(38)); tabs.addView(tabChan, cell(38))
        left.addView(tabs)

        adapter = NetAdapter()
        list = ListView(this).apply {
            this.adapter = this@MainActivity.adapter; divider = null; selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            setOnItemClickListener { _, _, pos, _ -> selected = nets[pos].bssid; refresh() }
            // na telewizorze wykres obok od razu wyróżnia sieć, na której stoi ramka pilota
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(l: AdapterView<*>?, v: View?, pos: Int, id: Long) { if (PakerAds.wide(this@MainActivity) && hasFocus()) nets.getOrNull(pos)?.let { chart.update(nets, it.bssid); markBand() } }
                override fun onNothingSelected(l: AdapterView<*>?) {}
            }
        }
        val panes = LinearLayout(this)
        panes.addView(list)

        chanView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        rec = TextView(this).apply { setTextColor(INK); textSize = 13f; setPadding(dp(16), dp(8), dp(16), dp(6)) }
        chanView.addView(rec)
        bandRow = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), dp(4)) }
        chanView.addView(bandRow)
        chart = ChartView(this)
        chanView.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        panes.addView(chanView)
        right.addView(panes, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val body = LinearLayout(this).apply { addView(left); addView(this@MainActivity.right) }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val ads = PakerAds.view(this, "wifi-scanner").apply { setBackgroundColor(BG) }
        root.addView(ads)
        // pionowo: przyciski nad listą; bokiem: cienka belka, po lewej przyciski, po prawej sieci albo wykres;
        // telewizor: trzy kolumny naraz – przyciski jeden pod drugim, lista sieci i wykres kanałów, bez zakładek
        arrange = {
            val wide = PakerAds.wide(this)
            val side = wide || PakerAds.sideways(this)
            val match = ViewGroup.LayoutParams.MATCH_PARENT
            head.minimumHeight = dp(if (side && !wide) 44 else 52)
            head.setPadding(dp(if (wide) 28 else 12), dp(2), dp(if (wide) 28 else 12), dp(2)) // telewizory obcinają krawędzie obrazu
            body.setPadding(dp(if (wide) 16 else 0), 0, dp(if (wide) 16 else 0), 0)
            ads.setPadding(dp(if (wide) 16 else 0), 0, dp(if (wide) 20 else 0), dp(if (wide) 6 else 0))
            body.orientation = if (side) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            left.layoutParams = if (side) LinearLayout.LayoutParams(0, match, if (wide) 0.34f else 0.8f) else LinearLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT)
            right.layoutParams = if (side) LinearLayout.LayoutParams(0, match, 1f) else LinearLayout.LayoutParams(match, 0, 1f)
            right.setPadding(0, dp(if (side) 8 else 0), 0, 0)
            meterValue.textSize = if (side) 38f else 56f
            meterBox.setPadding(dp(8), dp(if (wide) 2 else 10), dp(8), dp(if (wide) 2 else 10))
            for (r in rows) {
                r.orientation = if (wide) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                for (i in 0 until r.childCount) r.getChildAt(i).layoutParams = if (wide) LinearLayout.LayoutParams(match, dp(46)).apply { setMargins(dp(4), if (i > 0) dp(8) else 0, dp(4), 0) } else cell(40)
            }
            panes.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            for (p in listOf(list, chanView)) p.layoutParams = if (wide) LinearLayout.LayoutParams(0, match, 1f) else LinearLayout.LayoutParams(match, 0, 1f)
            if (Build.VERSION.SDK_INT >= 26) scanBtn.isFocusedByDefault = wide // przystawka z myszką: pierwsza strzałka też zaczyna od „Skanuj”
            showView(chanOpen)
        }
        arrange()
        // na Androidzie 9 i nowszym rysujemy też obok wycięcia aparatu, a treść odsuwamy od niego
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            root.clipToPadding = false
            root.setOnApplyWindowInsetsListener { v, ins ->
                val cut = ins.displayCutout
                val l = maxOf(0, (cut?.safeInsetLeft ?: 0)); val r = maxOf(0, (cut?.safeInsetRight ?: 0))
                v.setPadding(l, v.paddingTop, r, v.paddingBottom); PakerAds.edge(ads, l, r); ins
            }
        }
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(BG)) // pas przy aparacie w kolorze programu
        window.statusBarColor = PANEL; window.navigationBarColor = PANEL
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        setContentView(root)
        PakerPilot.attach(window)
        if (PakerAds.wide(this)) root.post { if (!root.isInTouchMode && need.visibility != View.VISIBLE) scanBtn.requestFocus() } // inaczej system zaczyna od koła zębatego
    }

    private fun shape(fill: Int, line: Int, r: Int) = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(1), line) }
    private fun cell(h: Int) = LinearLayout.LayoutParams(0, dp(h), 1f).apply { setMargins(dp(4), 0, dp(4), 0) }

    /** Standardowy przycisk Paker: zaokrąglony, z cienką ramką; aktywny jest pomarańczowy. */
    private fun pill(t: String, size: Float, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = size; maxLines = 2; stateListAnimator = null; minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        setPadding(dp(8), 0, dp(8), 0); setOnClickListener { f() }; mark(this, false)
    }
    private fun mark(b: Button, on: Boolean) {
        b.background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33808080), shape(if (on) ACC else CARD, if (on) ACC else LINE, 10), null)
        b.setTextColor(if (on) Color.parseColor("#101828") else INK)
    }

    private fun showSettings() {
        val modes = listOf("auto", "light", "dark")
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        PakerSettings(this, dark, T.lang(this) ?: "").show(T("settings"), T("close"), modes.map { T(it) }, modes.indexOf(T.theme(this)), T("language"), T("system"), T.CODES.zip(T.NAMES), T.lang(this),
            listOf<Pair<String, () -> Unit>>(T("how") to { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://pakersoft.com/pomoc/?app=wifi-scanner&lang=${T.lang(this) ?: java.util.Locale.getDefault().language}"))) } catch (_: Exception) { } }, "${T("site")} · v$version" to { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://pakersoft.com/?app=wifi-scanner"))) } catch (_: Exception) { } }),
            onTheme = { T.setTheme(this, modes[it]); recreate() }, onLanguage = { T.setLang(this, it); recreate() })
    }

    /** Zakładki przesuwane palcem: w lewo następna, w prawo poprzednia, jak w pozostałych programach Paker. */
    private var swipeX = -1f; private var swipeY = 0f
    override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { swipeX = if (e.x < dp(24) || e.x > window.decorView.width - dp(24)) -1f else e.x; swipeY = e.y } // przy krawędzi Android ma swój gest Wstecz
            android.view.MotionEvent.ACTION_POINTER_DOWN -> swipeX = -1f
            android.view.MotionEvent.ACTION_UP -> if (swipeX >= 0 && tabs.visibility == View.VISIBLE) {
                val x = e.x - swipeX; val y = e.y - swipeY; swipeX = -1f
                if (kotlin.math.abs(x) >= dp(60) && kotlin.math.abs(x) >= 2 * kotlin.math.abs(y) && e.eventTime - e.downTime <= 800 && (x < 0) != chanOpen) {
                    val stop = android.view.MotionEvent.obtain(e).apply { action = android.view.MotionEvent.ACTION_CANCEL }; super.dispatchTouchEvent(stop); stop.recycle() // ruch nie jest kliknięciem w sieć
                    showView(x < 0); return true
                }
            }
        }
        return super.dispatchTouchEvent(e)
    }

    private fun showView(chan: Boolean) {
        chanOpen = chan
        val both = PakerAds.wide(this) // lista i wykres obok siebie
        tabs.visibility = if (both) View.GONE else View.VISIBLE
        list.visibility = if (chan && !both) View.GONE else View.VISIBLE
        chanView.visibility = if (chan || both) View.VISIBLE else View.GONE
        meterBox.visibility = if ((!chan || both) && finder) View.VISIBLE else View.GONE
        mark(tabNets, !chan); mark(tabChan, chan)
        if (chan || both) chart.invalidate()
    }

    private fun markBand() {
        val now = chart.shownBand()
        for (i in 0 until bandRow.childCount) (bandRow.getChildAt(i) as Button).let { mark(it, it.text.toString() == now) }
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        val parts = mutableListOf<String>()
        for (b in listOf("2.4 GHz", "5 GHz", "6 GHz")) bestChannel(b)?.let { parts += "$b: ${it.ch} (${it.load}%)".replace(' ', '\u00A0') }
        val weak = nets.count { it.secLevel == 0 }
        rec.text = (if (parts.isEmpty()) T("noData") else T("best") + " (20 MHz)  " + parts.joinToString("  ·  ") + "\n" + T("allowed")) +
            (if (weak > 0) "\n" + T("weak", weak) else "")
        val framed = if (PakerAds.wide(this) && list.hasFocus()) nets.getOrNull(list.selectedItemPosition)?.bssid else null
        chart.update(nets, framed ?: selected)
        val bandsNow = listOf("2.4 GHz", "5 GHz", "6 GHz").filter { b -> nets.any { it.band == b } }
        // przyciski pasm tworzymy od nowa tylko wtedy, gdy zmienił się ich zestaw – inaczej pilot gubiłby zaznaczenie po każdym skanie
        if ((0 until bandRow.childCount).map { (bandRow.getChildAt(it) as Button).text.toString() } != bandsNow) {
            bandRow.removeAllViews()
            for (b in bandsNow) bandRow.addView(pill(b, 13f) { chartBand = b; refresh() }, cell(34))
        }
        markBand()
        val cur = nets.firstOrNull { it.connected }
        if (cur != null && !(finder && PakerAds.wide(this))) { // na telewizorze to miejsce zajmuje duża liczba z siłą sygnału
            connLine.visibility = View.VISIBLE
            connLine.text = buildString {
                append("${T("connected")}: ${cur.ssid} · ${cur.band}, ${T("channel")} ${cur.channel}")
                if (cur.width > 20) append(" (${cur.width} MHz)")
                append(" · ${cur.dbm} dBm")
                if (cur.rate > 0) append(" · ${cur.rate} Mb/s")
                if (cur.std.isNotEmpty()) append(" · ${cur.std}")
                if (cur.vendor.isNotEmpty()) append(" · ${cur.vendor}")
            }
        } else connLine.visibility = View.GONE
        val n = nets.find { it.bssid == selected }
        if (finder && n != null) {
            meterValue.text = "${n.dbm} dBm"; meterValue.setTextColor(colorOf(n.dbm))
            meterHint.text = "${n.ssid}${if (n.distance > 0) " · " + T("approx", n.distance) else ""}\n${T("meterHint")}"
        } else if (finder) { meterValue.text = "—"; meterHint.text = T("meterPick") }
    }

    // ---------------------------------------------------------------- tryb „szukaj routera”
    private val beeper = object : Runnable {
        override fun run() {
            if (!finder) return
            val n = nets.find { it.bssid == selected }
            if (n != null) {
                try { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 70) } catch (_: Exception) { }
                // im silniejszy sygnał, tym częstsze piknięcia (jak licznik Geigera)
                val strength = max(0, min(70, n.dbm + 100))
                ui.postDelayed(this, (1400 - strength * 17).toLong().coerceAtLeast(150))
            } else ui.postDelayed(this, 600)
        }
    }

    private fun togglePause() {
        paused = !paused
        pauseBtn.text = T(if (paused) "resume" else "pause")
        status.text = T(if (paused) "paused" else "ready")
        if (!paused) doScan()
    }

    private fun toggleFinder() {
        finder = !finder
        if (finder) showView(false) else meterBox.visibility = View.GONE
        meterBox.visibility = if (finder) View.VISIBLE else View.GONE
        finderBtn.text = T(if (finder) "finderEnd" else "finder"); mark(finderBtn, finder)
        if (finder) {
            if (selected == null) selected = nets.firstOrNull()?.bssid
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            ui.post(beeper)
        }
        startLoop(); refresh()
    }

    // ---------------------------------------------------------------- eksport (JSON do wczytania na stronie)
    private fun export() {
        if (nets.isEmpty()) { Toast.makeText(this, T("noExport"), Toast.LENGTH_SHORT).show(); return }
        val arr = JSONArray()
        nets.forEach {
            arr.put(JSONObject().put("ssid", it.ssid).put("bssid", it.bssid).put("dbm", it.dbm).put("freq", it.freq)
                .put("centerFreq", it.centerFreq).put("hidden", it.hidden).put("channel", it.channel).put("band", it.band).put("security", it.security).put("standard", it.std)
                .put("width", it.width).put("connected", it.connected))
        }
        val json = JSONObject().put("app", "WiFi Scanner by Paker").put("time", java.util.Date().toString()).put("networks", arr).toString(2)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "wifi-scan.json"); putExtra(Intent.EXTRA_TEXT, json)
        }, T("share")))
    }

    // ---------------------------------------------------------------- lista
    inner class NetAdapter : BaseAdapter() {
        override fun getCount() = nets.size
        override fun getItem(p: Int) = nets[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, v: View?, parent: ViewGroup): View {
            val n = nets[p]
            val row = LinearLayout(this@MainActivity).apply {
                setPadding(dp(14), dp(9), dp(14), dp(9)); gravity = Gravity.CENTER_VERTICAL
                background = shape(if (n.bssid == selected) Color.parseColor(if (dark) "#3A2A20" else "#FFF1E6") else CARD, if (n.bssid == selected) ACC else LINE, 12)
            }
            val left = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            left.addView(TextView(this@MainActivity).apply {
                text = n.ssid + (if (n.guess.isNotEmpty()) "  ≈ ${n.guess}" else "") + (if (n.connected) "  ● " + T("connected") else "")
                textSize = 16f; setTextColor(if (n.connected) OK else INK); typeface = Typeface.DEFAULT_BOLD
            })
            val sub = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(MUT)
                text = buildString {
                    append("${T("channel")} ${n.channel} · ${n.band} · ${n.width} MHz")
                    if (n.std.isNotEmpty()) append(" · ${n.std}")
                    if (n.distance > 0) append(" · " + T("approx", n.distance).replace(' ', '\u00A0'))
                    append("\n${n.bssid}")
                    if (n.vendor.isNotEmpty()) append(" · ${n.vendor}")
                }
            }
            left.addView(sub)
            left.addView(TextView(this@MainActivity).apply { text = n.security; textSize = 12f; setTextColor(secColor(n.secLevel)) })
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this@MainActivity).apply { text = "${n.dbm}\ndBm"; gravity = Gravity.CENTER; textSize = 17f; setTextColor(colorOf(n.dbm)); typeface = Typeface.DEFAULT_BOLD })
            return FrameLayout(this@MainActivity).apply { setPadding(dp(12), 0, dp(12), dp(8)); addView(row) }
        }
    }

    // ---------------------------------------------------------------- wykres kanałów
    inner class ChartView(c: Context) : View(c) {
        private var data: List<Net> = emptyList()
        private var sel: String? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val colors = intArrayOf(
            0xFF3B9EFF.toInt(), 0xFF34C98B.toInt(), 0xFFF5B53D.toInt(), 0xFFF0586B.toInt(), 0xFFB583FF.toInt(),
            0xFF4FD1D9.toInt(), 0xFFFF8F5A.toInt(), 0xFF9AD94A.toInt(), 0xFFFF6FB5.toInt(), 0xFFC9B27A.toInt(),
        )

        init {
            setBackgroundColor(PANEL)
            // dotknięcie wykresu przełącza pasmo (2.4 → 5 → 6 GHz)
            setOnClickListener {
                val bands = listOf("2.4 GHz", "5 GHz", "6 GHz").filter { b -> data.any { it.band == b } }
                if (bands.isNotEmpty()) {
                    val cur = currentBand()
                    chartBand = bands[(bands.indexOf(cur) + 1) % bands.size]
                    invalidate()
                }
            }
        }

        fun update(n: List<Net>, s: String?) { data = n; sel = s; invalidate() }
        fun shownBand(): String = currentBand()

        private fun currentBand(): String {
            val selNet = data.find { it.bssid == sel }
            val bands = listOf("2.4 GHz", "5 GHz", "6 GHz").filter { b -> data.any { it.band == b } }
            return chartBand?.takeIf { it in bands } ?: selNet?.band ?: bands.firstOrNull() ?: "2.4 GHz"
        }

        private fun colorFor(n: Net): Int {
            val i = data.map { it.bssid }.sorted().indexOf(n.bssid)
            return colors[(if (i < 0) 0 else i) % colors.size]
        }

        /** Połowa szerokości sieci w numerach kanałów (kanał co 5 MHz). */
        private fun half(n: Net) = n.width.coerceAtLeast(20) / 10f

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val band = currentBand()
            val l = data.filter { it.band == band }.sortedByDescending { it.dbm }
            p.textSize = dp(11).toFloat(); p.color = MUT; p.style = Paint.Style.FILL; p.textAlign = Paint.Align.LEFT
            c.drawText("${T("chart")} · $band", dp(10).toFloat(), dp(14).toFloat(), p)
            if (l.isEmpty()) return
            val minC = if (band == "2.4 GHz") -1f else l.minOf { minOf(center(it) - half(it), it.channel - 10f) } - 2f
            val maxC = if (band == "2.4 GHz") 15f else l.maxOf { maxOf(center(it) + half(it), it.channel + 10f) } + 2f
            fun x(ch: Float) = dp(10) + (ch - minC) / (maxC - minC) * (w - dp(20))
            val base = h - dp(34)
            fun y(d: Int) = dp(24) + (1 - (d.coerceIn(-100, -30) + 100) / 70f) * (base - dp(24))
            // słabsze rysujemy pierwsze, żeby silne były na wierzchu
            for (n in l.reversed()) {
                val col = colorFor(n); val m = center(n); val xm = x(m); val x0 = x(m - half(n)); val x1 = x(m + half(n)); val yy = y(n.dbm)
                val path = Path().apply { moveTo(x0, base); quadTo(x0 + (xm - x0) * .2f, yy, xm, yy); quadTo(x1 - (x1 - xm) * .2f, yy, x1, base) }
                p.style = Paint.Style.FILL; p.color = (col and 0x00FFFFFF) or (if (n.bssid == sel) 0x88000000.toInt() else 0x33000000)
                c.drawPath(path, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = if (n.bssid == sel) dp(2).toFloat() else dp(1).toFloat(); p.color = col
                c.drawPath(path, p)
            }
            // nazwy przy szczytach najsilniejszych sieci (bez nakładania się)
            p.style = Paint.Style.FILL; p.textSize = dp(10).toFloat(); p.textAlign = Paint.Align.CENTER
            val used = ArrayList<RectF>(); var shown = 0
            for (n in l) {
                if (shown >= 6 && n.bssid != sel) continue
                val t = if (n.ssid.length > 12) n.ssid.take(11) + "…" else n.ssid
                val tw = p.measureText(t) + dp(4)
                val cx = x(center(n)).coerceIn(tw / 2, w - tw / 2); var ty = y(n.dbm) - dp(3)
                var ok = false; var k = 0
                while (k < 5 && !ok) {
                    val r = RectF(cx - tw / 2, ty - dp(11), cx + tw / 2, ty + dp(2))
                    if (r.top < dp(16)) break
                    if (used.none { RectF.intersects(it, r) }) { used.add(r); ok = true } else ty -= dp(11)
                    k++
                }
                if (!ok) continue
                p.color = colorFor(n); c.drawText(t, cx, ty, p); shown++
            }
            // pasek obciążenia pod każdym kanałem: zielony wolny, żółty zajęty, czerwony przeciążony
            val ld = loads(band).associateBy { it.ch }
            val ticks = if (band == "2.4 GHz") (1..13).toList() else l.map { it.channel }.distinct() + (if (band == "5 GHz") listOf(36, 40, 44, 48, 52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144, 149, 153, 157, 161, 165) else emptyList()).filter { t -> t > minC && t < maxC && l.none { it.channel == t } }
            val placed = ArrayList<Float>()
            for (t in ticks) {
                if (placed.any { abs(it - x(t.toFloat())) < dp(if (band == "2.4 GHz") 0 else 26) }) continue
                placed.add(x(t.toFloat()))
                val v = ld[t]?.load ?: 0
                val st = dp(7).toFloat()
                p.color = if (v < 25) OK else if (v < 55) WARN else BAD
                val cx = x(t.toFloat())
                c.drawRect(cx - dp(5), base + dp(3), cx + dp(5), base + dp(3) + st, p)
                p.color = MUT; p.textSize = dp(10).toFloat()
                c.drawText("$t", cx, h - dp(12), p)
                c.drawText("$v%", cx, h - dp(2), p)
            }
            p.textAlign = Paint.Align.LEFT
        }
    }
}
