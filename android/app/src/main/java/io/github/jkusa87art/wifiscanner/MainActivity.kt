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

    data class Net(
        val ssid: String, val bssid: String, val dbm: Int, val freq: Int, val channel: Int,
        val band: String, val security: String, val secLevel: Int, val width: Int, val std: String,
        val hidden: Boolean = false, val ap: String = "", val vendor: String = "", val guess: String = "",
        val distance: Int = 0, val connected: Boolean = false, val rate: Int = 0, val centerFreq: Int = 0,
    )

    /** Obciążenie kanału: 0–100 % (szacunek z mocy i liczby nakładających się sieci). */
    data class Load(val ch: Int, val load: Int, val count: Int)

    private val BG = Color.parseColor("#0F1420")
    private val PANEL = Color.parseColor("#171E2E")
    private val ACC = Color.parseColor("#3B9EFF")
    private val MUT = Color.parseColor("#8B97B3")
    private val OK = Color.parseColor("#34C98B")
    private val WARN = Color.parseColor("#F5B53D")
    private val BAD = Color.parseColor("#F0586B")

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
    private lateinit var connLine: TextView
    private lateinit var tabNets: Button
    private lateinit var tabChan: Button
    private lateinit var chanView: LinearLayout
    private lateinit var bandRow: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- cykl życia
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        buildUi()
        loadOui()
        ensurePermissions()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (!receiverOn) {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
            receiverOn = true
        }
        if (hasPermission()) startLoop()
    }

    override fun onPause() {
        resumed = false
        pendingScan = false
        super.onPause()
        ui.removeCallbacksAndMessages(null)
        if (receiverOn) { unregisterReceiver(scanReceiver); receiverOn = false }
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
        if (hasPermission() && resumed) startLoop()
        else if (!hasPermission()) status.text = "Bez zgody na lokalizację Android nie pozwala skanować Wi-Fi."
    }

    private fun locationEnabled(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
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
        if (!wifi.isWifiEnabled) { status.text = "Wi-Fi jest wyłączone. Włącz je w ustawieniach."; return }
        if (!locationEnabled()) {
            status.text = "Włącz Lokalizację w ustawieniach telefonu — Android jej wymaga do skanowania."
            return
        }
        if (!hasPermission()) { status.text = "Brak zgody na dokładną lokalizację."; return }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRequest < 31000L) { readResults(false); return }
        lastRequest = now
        pendingScan = try { wifi.startScan() } catch (e: SecurityException) { false }
        if (pendingScan) status.text = "Skanowanie… / Scanning…"
        else readResults(false)
    }

    @Suppress("DEPRECATION")
    private fun readResults(fresh: Boolean) {
        val raw: List<ScanResult> = try { wifi.scanResults } catch (e: SecurityException) { status.text = "Brak uprawnień / Permission denied"; return }
        rawNets = raw
        try {
            val ci = wifi.connectionInfo
            val b = ci?.bssid
            if (ci != null && b != null && b != "02:00:00:00:00:00") { connBssid = b.lowercase(); connRate = ci.linkSpeed } else connBssid = null
        } catch (e: Exception) { connBssid = null }
        rebuild()
        val newest = raw.maxOfOrNull { it.timestamp } ?: 0L
        val age = if (newest > 0) ((SystemClock.elapsedRealtimeNanos() / 1000 - newest) / 1000000).coerceAtLeast(0) else null
        if (age != null) status.text = "Sieci: ${nets.size} · ${if (fresh) "nowe" else "z pamięci"} · ${age}s"
        else status.text = "Sieci: ${nets.size} · ${if (fresh) "nowe" else "z pamięci"}"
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
            else -> "Otwarta" to 0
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
            if (hidden) "(ukryta)" else rawName, bssid, r.level, r.frequency, channelOf(r.frequency), band, sec, lvl, width, std,
            hidden = hidden, ap = bssid.split(":").take(5).joinToString(":"), distance = distanceOf(r.level, r.frequency), centerFreq = r.centerFreq0,
        )
    }

    private fun colorOf(dbm: Int) = if (dbm >= -67) OK else if (dbm >= -78) WARN else BAD
    private fun secColor(l: Int) = when (l) { 0 -> BAD; 1 -> WARN; 2 -> OK; else -> ACC }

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
    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG) }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(PANEL); setPadding(dp(16), dp(36), dp(16), dp(10))
        }
        head.addView(TextView(this).apply { text = "WiFi Scanner by Paker"; textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
        head.addView(TextView(this).apply { text = "znajdzie każdą sieć"; textSize = 12f; setTextColor(MUT) })
        root.addView(head)

        val bar = LinearLayout(this).apply { setPadding(dp(8), dp(6), dp(8), dp(6)); gravity = Gravity.CENTER_VERTICAL }
        fun btn(t: String, f: () -> Unit) = Button(this).apply {
            text = t; isAllCaps = false; textSize = 13f; setOnClickListener { f() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        bar.addView(btn("Skanuj") { doScan() })
        pauseBtn = btn("Pauza") { togglePause() }
        bar.addView(pauseBtn)
        finderBtn = btn("Szukaj routera") { toggleFinder() }
        bar.addView(finderBtn)
        bar.addView(btn("Eksport") { export() })
        root.addView(bar)

        status = TextView(this).apply { setTextColor(MUT); textSize = 12f; setPadding(dp(16), 0, dp(16), dp(4)); text = "Gotowy." }
        root.addView(status)
        connLine = TextView(this).apply { setTextColor(OK); textSize = 12f; setPadding(dp(16), 0, dp(16), dp(6)); visibility = View.GONE }
        root.addView(connLine)

        meterBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        meterValue = TextView(this).apply { textSize = 56f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(OK) }
        meterHint = TextView(this).apply { textSize = 13f; setTextColor(MUT); gravity = Gravity.CENTER }
        meterBox.addView(meterValue); meterBox.addView(meterHint)
        root.addView(meterBox)

        // zakładki: Sieci (lista) | Kanały (wykres zatłoczenia i rekomendacje) – jedno i drugie naraz się nie mieści
        val tabs = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), dp(6)) }
        fun tab(t: String, f: () -> Unit) = Button(this).apply {
            text = t; isAllCaps = false; textSize = 14f; setOnClickListener { f() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, dp(4), 0) }
        }
        tabNets = tab("Sieci") { showView(false) }
        tabChan = tab("Kanały") { showView(true) }
        tabs.addView(tabNets); tabs.addView(tabChan)
        root.addView(tabs)

        adapter = NetAdapter()
        list = ListView(this).apply {
            this.adapter = this@MainActivity.adapter; divider = null
            setOnItemClickListener { _, _, pos, _ -> selected = nets[pos].bssid; refresh() }
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        chanView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        rec = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f; setPadding(dp(16), dp(8), dp(16), dp(6)); setBackgroundColor(PANEL) }
        chanView.addView(rec)
        bandRow = LinearLayout(this).apply { setPadding(dp(8), dp(4), dp(8), dp(4)) }
        chanView.addView(bandRow)
        chart = ChartView(this)
        chanView.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(chanView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(PakerAds.view(this, "wifi-scanner"))
        showView(false)
        setContentView(root)
    }

    private fun showView(chan: Boolean) {
        list.visibility = if (chan) View.GONE else View.VISIBLE
        chanView.visibility = if (chan) View.VISIBLE else View.GONE
        meterBox.visibility = if (!chan && finder) View.VISIBLE else View.GONE
        tabNets.setBackgroundColor(if (!chan) ACC else PANEL); tabNets.setTextColor(if (!chan) Color.BLACK else Color.WHITE)
        tabChan.setBackgroundColor(if (chan) ACC else PANEL); tabChan.setTextColor(if (chan) Color.BLACK else Color.WHITE)
        if (chan) chart.invalidate()
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        val parts = mutableListOf<String>()
        for (b in listOf("2.4 GHz", "5 GHz", "6 GHz")) bestChannel(b)?.let { parts += "kanał 20 MHz $b: ${it.ch} (${it.load}%)" }
        val weak = nets.count { it.secLevel == 0 }
        rec.text = (if (parts.isEmpty()) "Brak danych." else parts.joinToString("  ·  ") + "\nSprawdź dozwolone kanały routera.") +
            (if (weak > 0) "\nUwaga: $weak sieci bez ochrony lub z WEP." else "")
        chart.update(nets, selected)
        val bandsNow = listOf("2.4 GHz", "5 GHz", "6 GHz").filter { b -> nets.any { it.band == b } }
        val curBand = chart.shownBand()
        bandRow.removeAllViews()
        for (b in bandsNow) bandRow.addView(Button(this).apply {
            text = b; isAllCaps = false; textSize = 12f
            setBackgroundColor(if (b == curBand) ACC else PANEL); setTextColor(if (b == curBand) Color.BLACK else Color.WHITE)
            setOnClickListener { chartBand = b; refresh() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, dp(4), 0) }
        })
        val cur = nets.firstOrNull { it.connected }
        if (cur != null) {
            connLine.visibility = View.VISIBLE
            connLine.text = buildString {
                append("Połączono: ${cur.ssid} · ${cur.band}, kanał ${cur.channel}")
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
            meterHint.text = "${n.ssid}${if (n.distance > 0) " · ok. ${n.distance} m (szac.)" else ""} — idź tam, gdzie liczba jest bliżej zera"
        } else if (finder) { meterValue.text = "—"; meterHint.text = "Dotknij sieci na liście, aby ją namierzać" }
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
        pauseBtn.text = if (paused) "Wznów" else "Pauza"
        status.text = if (paused) "Pauza — automatyczne skanowanie zatrzymane (przycisk „Skanuj” działa)" else "Wznowiono skanowanie."
        if (!paused) doScan()
    }

    private fun toggleFinder() {
        finder = !finder
        if (finder) showView(false) else meterBox.visibility = View.GONE
        meterBox.visibility = if (finder) View.VISIBLE else View.GONE
        finderBtn.text = if (finder) "Zakończ szukanie" else "Szukaj routera"
        if (finder) {
            if (selected == null) selected = nets.firstOrNull()?.bssid
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            ui.post(beeper)
        }
        startLoop(); refresh()
    }

    // ---------------------------------------------------------------- eksport (JSON do wczytania na stronie)
    private fun export() {
        if (nets.isEmpty()) { Toast.makeText(this, "Brak wyników do eksportu", Toast.LENGTH_SHORT).show(); return }
        val arr = JSONArray()
        nets.forEach {
            arr.put(JSONObject().put("ssid", it.ssid).put("bssid", it.bssid).put("dbm", it.dbm).put("freq", it.freq)
                .put("centerFreq", it.centerFreq).put("hidden", it.hidden).put("channel", it.channel).put("band", it.band).put("security", it.security).put("standard", it.std)
                .put("width", it.width).put("connected", it.connected))
        }
        val json = JSONObject().put("app", "WiFi Scanner by Paker").put("time", java.util.Date().toString()).put("networks", arr).toString(2)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "wifi-scan.json"); putExtra(Intent.EXTRA_TEXT, json)
        }, "Udostępnij wynik skanowania"))
    }

    // ---------------------------------------------------------------- lista
    inner class NetAdapter : BaseAdapter() {
        override fun getCount() = nets.size
        override fun getItem(p: Int) = nets[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, v: View?, parent: ViewGroup): View {
            val n = nets[p]
            val row = LinearLayout(this@MainActivity).apply {
                setPadding(dp(16), dp(10), dp(16), dp(10)); gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(if (n.bssid == selected) Color.parseColor("#1B2C4A") else BG)
            }
            val left = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            left.addView(TextView(this@MainActivity).apply {
                text = n.ssid + (if (n.guess.isNotEmpty()) "  ≈ ${n.guess}" else "") + (if (n.connected) "  ● połączono" else "")
                textSize = 16f; setTextColor(if (n.connected) OK else Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            })
            val sub = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(MUT)
                text = buildString {
                    append("kanał ${n.channel} · ${n.band} · ${n.width} MHz")
                    if (n.std.isNotEmpty()) append(" · ${n.std}")
                    if (n.distance > 0) append(" · ok. ${n.distance} m")
                    append("\n${n.bssid}")
                    if (n.vendor.isNotEmpty()) append(" · ${n.vendor}")
                }
            }
            left.addView(sub)
            left.addView(TextView(this@MainActivity).apply { text = n.security; textSize = 12f; setTextColor(secColor(n.secLevel)) })
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this@MainActivity).apply { text = "${n.dbm}\ndBm"; gravity = Gravity.CENTER; textSize = 17f; setTextColor(colorOf(n.dbm)); typeface = Typeface.DEFAULT_BOLD })
            return row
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

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val band = currentBand()
            val l = data.filter { it.band == band }.sortedByDescending { it.dbm }
            p.textSize = dp(11).toFloat(); p.color = MUT; p.style = Paint.Style.FILL; p.textAlign = Paint.Align.LEFT
            c.drawText("Zatłoczenie kanałów — $band (dotknij, aby zmienić pasmo)", dp(10).toFloat(), dp(14).toFloat(), p)
            if (l.isEmpty()) return
            val minC = if (band == "2.4 GHz") -1f else (l.minOf { it.channel } - 4).toFloat()
            val maxC = if (band == "2.4 GHz") 15f else (l.maxOf { it.channel } + 4).toFloat()
            fun x(ch: Float) = dp(10) + (ch - minC) / (maxC - minC) * (w - dp(20))
            val base = h - dp(34)
            fun y(d: Int) = dp(24) + (1 - (d.coerceIn(-100, -30) + 100) / 70f) * (base - dp(24))
            // słabsze rysujemy pierwsze, żeby silne były na wierzchu
            for (n in l.reversed()) {
                val half = (n.width / 20f) * 2f
                val col = colorFor(n); val xm = x(n.channel.toFloat()); val x0 = x(n.channel - half); val x1 = x(n.channel + half); val yy = y(n.dbm)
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
                val cx = x(n.channel.toFloat()); var ty = y(n.dbm) - dp(3)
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
            val ticks = if (band == "2.4 GHz") (1..13).toList() else l.map { it.channel }.distinct()
            for (t in ticks) {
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
