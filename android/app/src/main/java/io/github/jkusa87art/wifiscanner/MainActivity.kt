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
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WiFi Scanner by Paker — znajdzie każdą sieć. */
class MainActivity : Activity() {

    data class Net(
        val ssid: String, val bssid: String, val dbm: Int, val freq: Int, val channel: Int,
        val band: String, val security: String, val secLevel: Int, val width: Int, val std: String,
    )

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
    private var selected: String? = null
    private var finder = false
    private var tone: ToneGenerator? = null
    private var receiverOn = false

    private lateinit var list: ListView
    private lateinit var adapter: NetAdapter
    private lateinit var chart: ChartView
    private lateinit var status: TextView
    private lateinit var rec: TextView
    private lateinit var meterBox: LinearLayout
    private lateinit var meterValue: TextView
    private lateinit var meterHint: TextView
    private lateinit var finderBtn: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- cykl życia
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        buildUi()
        ensurePermissions()
    }

    override fun onResume() {
        super.onResume()
        if (!receiverOn) {
            registerReceiver(scanReceiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
            receiverOn = true
        }
        if (hasPermission()) startLoop()
    }

    override fun onPause() {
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
        val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.NEARBY_WIFI_DEVICES
        requestPermissions(p.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (hasPermission()) startLoop()
        else status.text = "Bez zgody na lokalizację Android nie pozwala skanować Wi-Fi."
    }

    private fun locationEnabled(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    // ---------------------------------------------------------------- skanowanie
    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = readResults()
    }

    private val loop = object : Runnable {
        override fun run() {
            doScan()
            ui.postDelayed(this, if (finder) 3000 else 6000)
        }
    }

    private fun startLoop() {
        ui.removeCallbacks(loop); ui.post(loop)
    }

    @Suppress("DEPRECATION")
    private fun doScan() {
        if (!wifi.isWifiEnabled) { status.text = "Wi-Fi jest wyłączone. Włącz je w ustawieniach."; return }
        if (!locationEnabled()) {
            status.text = "Włącz Lokalizację w ustawieniach telefonu — Android jej wymaga do skanowania."
            return
        }
        val started = try { wifi.startScan() } catch (e: SecurityException) { false }
        if (!started) status.text = "Android ogranicza częstotliwość skanów — pokazuję ostatnie wyniki."
        readResults()
    }

    @Suppress("DEPRECATION")
    private fun readResults() {
        val raw: List<ScanResult> = try { wifi.scanResults } catch (e: SecurityException) { emptyList() }
        if (raw.isEmpty()) return
        nets = raw.map { toNet(it) }.sortedByDescending { it.dbm }
        if (selected != null && nets.none { it.bssid == selected }) selected = null
        status.text = "Sieci: ${nets.size} · ${java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())}"
        refresh()
    }

    // ---------------------------------------------------------------- model
    private fun channelOf(f: Int): Int = when {
        f == 2484 -> 14
        f in 2412..2472 -> (f - 2407) / 5
        f in 5000..5924 -> (f - 5000) / 5
        f in 5925..7115 -> (f - 5950) / 5
        else -> 0
    }

    private fun toNet(r: ScanResult): Net {
        val cap = r.capabilities.uppercase()
        val (sec, lvl) = when {
            cap.contains("WEP") -> "WEP" to 0
            cap.contains("SAE") -> (if (cap.contains("RSN") || cap.contains("WPA2")) "WPA2/WPA3" else "WPA3") to 3
            cap.contains("OWE") -> "Enhanced Open" to 2
            cap.contains("RSN") || cap.contains("WPA2") -> "WPA2" to (if (cap.contains("TKIP") && !cap.contains("CCMP")) 1 else 2)
            cap.contains("WPA") -> "WPA" to 1
            else -> "Otwarta" to 0
        }
        val width = when (r.channelWidth) { 0 -> 20; 1 -> 40; 2 -> 80; 3 -> 160; 4 -> 160; else -> 20 }
        val std = if (Build.VERSION.SDK_INT >= 30) when (r.wifiStandard) {
            4 -> "Wi-Fi 4 (n)"; 5 -> "Wi-Fi 5 (ac)"; 6 -> "Wi-Fi 6 (ax)"; 7 -> "Wi-Fi 7 (be)"; 1 -> "legacy"; else -> ""
        } else ""
        @Suppress("DEPRECATION") val name = r.SSID.orEmpty().ifBlank { "(ukryta)" }
        val band = when { r.frequency >= 5925 -> "6 GHz"; r.frequency >= 4900 -> "5 GHz"; else -> "2.4 GHz" }
        return Net(name, r.BSSID.lowercase(), r.level, r.frequency, channelOf(r.frequency), band, sec, lvl, width, std)
    }

    private fun colorOf(dbm: Int) = if (dbm >= -67) OK else if (dbm >= -78) WARN else BAD
    private fun secColor(l: Int) = when (l) { 0 -> BAD; 1 -> WARN; 2 -> OK; else -> ACC }

    /** Najmniej zatłoczony kanał (2.4 GHz: tylko 1/6/11). */
    private fun bestChannel(band: String): Int? {
        val l = nets.filter { it.band == band }
        if (l.isEmpty()) return null
        val cand = if (band == "2.4 GHz") listOf(1, 6, 11) else l.map { it.channel }.distinct()
        return cand.minByOrNull { ch ->
            l.sumOf { n ->
                val w = 10.0.pow((n.dbm + 100) / 20.0)
                val ov = if (band == "2.4 GHz") max(0.0, 1 - abs(ch - n.channel) / 5.0) else if (ch == n.channel) 1.0 else 0.0
                ov * w
            }
        }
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
        finderBtn = btn("Szukaj routera") { toggleFinder() }
        bar.addView(finderBtn)
        bar.addView(btn("Eksport") { export() })
        root.addView(bar)

        status = TextView(this).apply { setTextColor(MUT); textSize = 12f; setPadding(dp(16), 0, dp(16), dp(4)); text = "Gotowy." }
        root.addView(status)

        meterBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        meterValue = TextView(this).apply { textSize = 56f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(OK) }
        meterHint = TextView(this).apply { textSize = 13f; setTextColor(MUT); gravity = Gravity.CENTER }
        meterBox.addView(meterValue); meterBox.addView(meterHint)
        root.addView(meterBox)

        adapter = NetAdapter()
        list = ListView(this).apply {
            this.adapter = this@MainActivity.adapter; divider = null
            setOnItemClickListener { _, _, pos, _ -> selected = nets[pos].bssid; refresh() }
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        rec = TextView(this).apply { setTextColor(Color.WHITE); textSize = 13f; setPadding(dp(16), dp(8), dp(16), dp(2)); setBackgroundColor(PANEL) }
        root.addView(rec)
        chart = ChartView(this)
        root.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)))
        setContentView(root)
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        val parts = mutableListOf<String>()
        for (b in listOf("2.4 GHz", "5 GHz", "6 GHz")) bestChannel(b)?.let { parts += "najlepszy kanał $b: $it" }
        val weak = nets.count { it.secLevel == 0 }
        rec.text = (if (parts.isEmpty()) "Brak danych." else parts.joinToString("  ·  ")) +
            (if (weak > 0) "\nUwaga: $weak sieci bez ochrony lub z WEP." else "")
        chart.update(nets, selected)
        val n = nets.find { it.bssid == selected }
        if (finder && n != null) {
            meterValue.text = "${n.dbm} dBm"; meterValue.setTextColor(colorOf(n.dbm))
            meterHint.text = "${n.ssid} — idź tam, gdzie liczba jest bliżej zera"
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

    private fun toggleFinder() {
        finder = !finder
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
                .put("channel", it.channel).put("band", it.band).put("security", it.security).put("radio", it.std))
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
            left.addView(TextView(this@MainActivity).apply { text = n.ssid; textSize = 16f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
            val sub = TextView(this@MainActivity).apply {
                textSize = 12f; setTextColor(MUT)
                text = buildString {
                    append("kanał ${n.channel} · ${n.band} · ${n.width} MHz")
                    if (n.std.isNotEmpty()) append(" · ${n.std}")
                    append("\n${n.bssid}")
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
        private val colors = intArrayOf(0xFF3B9EFF.toInt(), 0xFF34C98B.toInt(), 0xFFF5B53D.toInt(), 0xFFF0586B.toInt(), 0xFFB583FF.toInt(), 0xFF4FD1D9.toInt())

        init { setBackgroundColor(PANEL) }
        fun update(n: List<Net>, s: String?) { data = n; sel = s; invalidate() }

        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val selNet = data.find { it.bssid == sel }
            val band = selNet?.band ?: if (data.any { it.band == "2.4 GHz" }) "2.4 GHz" else "5 GHz"
            val l = data.filter { it.band == band }
            p.textSize = dp(11).toFloat(); p.color = MUT; p.style = Paint.Style.FILL
            c.drawText("Zatłoczenie kanałów — $band", dp(10).toFloat(), dp(14).toFloat(), p)
            if (l.isEmpty()) return
            val minC = if (band == "2.4 GHz") -1f else (l.minOf { it.channel } - 4).toFloat()
            val maxC = if (band == "2.4 GHz") 15f else (l.maxOf { it.channel } + 4).toFloat()
            fun x(ch: Float) = dp(10) + (ch - minC) / (maxC - minC) * (w - dp(20))
            fun y(d: Int) = dp(22) + (1 - (d.coerceIn(-100, -30) + 100) / 70f) * (h - dp(44))
            val base = h - dp(18)
            l.forEachIndexed { i, n ->
                val col = colors[i % colors.size]; val xm = x(n.channel.toFloat()); val x0 = x(n.channel - 2f); val x1 = x(n.channel + 2f); val yy = y(n.dbm)
                val path = Path().apply { moveTo(x0, base); quadTo(x0 + (xm - x0) * .2f, yy, xm, yy); quadTo(x1 - (x1 - xm) * .2f, yy, x1, base) }
                p.style = Paint.Style.FILL; p.color = (col and 0x00FFFFFF) or (if (n.bssid == sel) 0x88000000.toInt() else 0x33000000)
                c.drawPath(path, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = if (n.bssid == sel) dp(2).toFloat() else dp(1).toFloat(); p.color = col
                c.drawPath(path, p)
            }
            p.style = Paint.Style.FILL; p.color = MUT; p.textAlign = Paint.Align.CENTER
            val ticks = if (band == "2.4 GHz") (1..13).toList() else l.map { it.channel }.distinct()
            ticks.forEach { c.drawText("$it", x(it.toFloat()), h - dp(4), p) }
            p.textAlign = Paint.Align.LEFT
        }
    }
}
