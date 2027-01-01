package io.github.jkusa87art.wifiscanner

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Standardowe okno ustawień Paker: tryb, język i odnośniki programu. Otwiera je jedyna ikona w prawym górnym rogu. */
internal class PakerSettings(private val a: Activity, private val dark: Boolean) {
    private val d = a.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private val bg = if (dark) Color.parseColor("#141B2A") else Color.WHITE
    private val ink = if (dark) Color.parseColor("#F3F6FB") else Color.parseColor("#101828")
    private val soft = if (dark) Color.parseColor("#B3BFD3") else Color.parseColor("#4B5870")
    private val edge = if (dark) Color.parseColor("#263147") else Color.parseColor("#E1E6EE")
    private val on = if (dark) Color.parseColor("#3A2A20") else Color.parseColor("#FFF1E6")
    private val acc = Color.parseColor("#F97316")
    private val dialog = Dialog(a)

    private fun box(fill: Int, line: Int, r: Int) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(fill); if (line != 0) setStroke(dp(1), line) }
    private fun label(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(a).apply { text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }

    private fun option(icon: android.graphics.Bitmap, name: String, chosen: Boolean, center: Boolean, act: () -> Unit) = LinearLayout(a).apply {
        gravity = if (center) Gravity.CENTER else Gravity.CENTER_VERTICAL
        background = box(if (chosen) on else Color.TRANSPARENT, if (chosen) acc else edge, 8)
        setPadding(dp(9), dp(4), dp(7), dp(4)); isClickable = true; isFocusable = true; isSelected = chosen
        setOnFocusChangeListener { v, f -> v.background = box(if (chosen) on else Color.TRANSPARENT, if (f || chosen) acc else edge, 8) }
        addView(ImageView(a).apply { setImageBitmap(icon) }, LinearLayout.LayoutParams(dp(24), dp(24)))
        addView(label(name, 14f, ink, chosen).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(8), 0, 0, 0) })
        setOnClickListener { dialog.dismiss(); act() }
    }

    /** themes: nazwy w kolejności jak w systemie, jasny, ciemny; language: null = język systemu. */
    fun show(title: String, close: String, themes: List<String>, theme: Int, languageTitle: String, system: String, languages: List<Pair<String, String>>, language: String?,
             links: List<Pair<String, () -> Unit>>, onTheme: (Int) -> Unit, onLanguage: (String?) -> Unit) {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(14)) }
        col.addView(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title, 19f, ink, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(label("✕", 20f, ink).apply { gravity = Gravity.CENTER; contentDescription = close; isFocusable = true; setOnClickListener { dialog.dismiss() } }, LinearLayout.LayoutParams(dp(44), dp(44)))
        })
        val seg = LinearLayout(a)
        listOf("auto", "light", "dark").forEachIndexed { i, m ->
            seg.addView(option(PakerIcons.theme(m, dp(24), ink, false), themes[i], i == theme, true) { onTheme(i) }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { if (i > 0) marginStart = dp(6) })
        }
        col.addView(seg)
        col.addView(label(languageTitle, 15f, soft, true).apply { setPadding(0, dp(14), 0, dp(8)) })
        val all = listOf<Pair<String?, String>>(null to system) + languages.map { it.first to it.second }
        val per = if (a.resources.configuration.screenWidthDp >= 600) 3 else 2
        for (part in all.chunked(per)) {
            val row = LinearLayout(a)
            for (i in 0 until per) {
                val lp = LinearLayout.LayoutParams(0, dp(40), 1f).apply { if (i > 0) marginStart = dp(6) }
                val x = part.getOrNull(i)
                row.addView(if (x == null) View(a) else option(PakerIcons.flag(x.first ?: "", dp(24), ink), x.second, x.first == language, false) { onLanguage(x.first) }, lp)
            }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        for ((name, act) in links) col.addView(label(name, 15f, Color.parseColor(if (dark) "#FDBA74" else "#9A3412")).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(40); isFocusable = true; setOnClickListener { dialog.dismiss(); act() } })
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(ScrollView(a).apply { background = box(bg, edge, 16); clipToOutline = true; addView(col) })
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setDimAmount(0.55f); addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val w = a.resources.displayMetrics.widthPixels
            setLayout(minOf(w - dp(24), dp(560)), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show(); PakerPilot.attach(dialog.window)
    }
}
