/*
 * Copyright (c) 2026 Banjarmadu. All rights reserved.
 */

package com.dbx.poc

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.log10
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private lateinit var tv: TextView
    private lateinit var tvJudul: TextView
    private lateinit var btnPower: Button
    private var isRunning = false
    private val hotReloadTask = Runnable { if (isRunning && remote != null) { minta(3); ui.postDelayed({ mulai() }, 250L) } }
    private lateinit var tvStat: TextView
    private lateinit var spMic: Spinner
    private lateinit var spApp: Spinner
    private lateinit var sbInt: SeekBar
    private val eq1Vals = FloatArray(16)
    private val eq2Vals = FloatArray(16)
    private lateinit var sbLoud: SeekBar; private lateinit var tvLoud: TextView
    private lateinit var sbClar: SeekBar; private lateinit var tvClar: TextView
    private lateinit var sbWide: SeekBar; private lateinit var tvWide: TextView
    private lateinit var spVerb: Spinner
    private lateinit var sbRevMix: SeekBar; private lateinit var tvRevMix: TextView
    private lateinit var sbRevDec: SeekBar; private lateinit var tvRevDec: TextView
    private lateinit var sbAdv: SeekBar
    private lateinit var tvAdv: TextView
    private lateinit var cbAdv: Switch
    private lateinit var spAdvMode: Spinner
    private lateinit var sbMic: SeekBar
    private lateinit var tvInt: TextView
    private lateinit var tvMic: TextView
    private lateinit var cbLim: Switch
    private lateinit var cbMic: Switch
    private lateinit var cbAll: Switch
    private lateinit var cbJaga: Switch
    private lateinit var cbPemicu: Switch
    private var sejakBerhenti = 0L
    private lateinit var spCap: Spinner
    private lateinit var spMicSrc: Spinner
    private lateinit var spMon: Spinner
    private lateinit var sbMon: SeekBar
    private lateinit var tvMon: TextView
    private lateinit var sbRet: SeekBar
    private lateinit var tvRet: TextView
    // (label, id perangkat keluaran, kunci tipe:nama)  id 0 = pilih otomatis
    private var monOpsi: List<Triple<String, Int, String>> = emptyList()
    private var micActive: Boolean
        get() = Bersama.micAktif
        set(v) { Bersama.micAktif = v }
    private lateinit var prefs: SharedPreferences

    // lampu: 0 in1 masuk, 1 in1 setelah volume, 2 in2 masuk, 3 in2 setelah volume,
    //        4 master L, 5 master R, 6 tekanan limiter,
    //        7 audio balik aplikasi siaran (monitor saja), 8 keluaran monitor (ke headset)
    private lateinit var lamps: Array<LedLamp>
    private var pinkReq = false
    private var siapSimpan = false
    private var lastTundaMs = -999
    private var lastMicKey: String = ""

    private fun simpanPrefs() {
        if (!siapSimpan || !::prefs.isInitialized) return
        val ed = prefs.edit()
            .putInt("vi", sbInt.progress).putInt("vadv", sbAdv.progress).putBoolean("advOn", cbAdv.isChecked).putInt("advMode", spAdvMode.selectedItemPosition)
            .putInt("vm", sbMic.progress)
            .putBoolean("lim", cbLim.isChecked)
            .putBoolean("mic", cbMic.isChecked)
            .putBoolean("all", cbAll.isChecked)
            .putBoolean("jaga2", cbJaga.isChecked)
            .putBoolean("pemicu", cbPemicu.isChecked)
            .putInt("cap", spCap.selectedItemPosition)
            .putInt("msrc", spMicSrc.selectedItemPosition)
            .putInt("vmon", sbMon.progress)
            .putInt("vret", sbRet.progress).putInt("loud", sbLoud.progress).putInt("clar", sbClar.progress).putInt("wide", sbWide.progress).putInt("vpreset", spVerb.selectedItemPosition).putInt("vmix", sbRevMix.progress).putInt("vdec", sbRevDec.progress).putString("eq1", eq1Vals.joinToString(",")).putString("eq2", eq2Vals.joinToString(","))
            .putString("bc", appOpsi.getOrNull(spApp.selectedItemPosition)?.second)
        val monSel = monOpsi.getOrNull(spMon.selectedItemPosition)
        if (monSel != null) {
            if (monSel.third.isNotEmpty() || spMon.selectedItemPosition == 0) {
                ed.putString("mon", monSel.third)
            }
        }
        val micPos = spMic.selectedItemPosition
        if (micPos == 0) {
            lastMicKey = ""
            ed.putString("mic_key", "")
        } else {
            val lbl = opsi.getOrNull(micPos)?.first ?: ""
            val key = lbl.substringBeforeLast(" #")
            if (key.isNotEmpty()) { lastMicKey = key; ed.putString("mic_key", key) }
        }
        for (i in 0 until 7) {
            ed.putBoolean("fold_$i", kartuTerlipat[i])
            ed.putBoolean("ind_$i", kartuIndAktif[i])
        }
        ed.apply()
    }

    private fun pasangAutoSimpanSpinner(sp: Spinner) {
        sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val mulaiSimpan = siapSimpan
                simpanPrefs()
                if (mulaiSimpan && isRunning) {
                    ui.removeCallbacks(hotReloadTask)
                    ui.postDelayed(hotReloadTask, 350L)
                }
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
    }
    private val kartuTerlipat = BooleanArray(7)
    private val kartuIndAktif = BooleanArray(7) { true }
    private val kartuList = arrayOfNulls<LinearLayout>(7)
    private val kartuHeader = arrayOfNulls<View>(7)
    private val kartuIkon = arrayOfNulls<View>(7)
    private val miniLamps = Array(7) { mutableListOf<LedLamp>() }
    private val miniLampIdx = arrayOf(intArrayOf(1), intArrayOf(10), intArrayOf(3), intArrayOf(8), intArrayOf(4, 5), intArrayOf(), intArrayOf())

    private fun pasangKetuk3x(v: View, aksi: () -> Unit) {
        var tap = 0
        var lastT = 0L
        v.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            tap = if (now - lastT <= 650L) tap + 1 else 1
            lastT = now
            if (tap >= 3) { tap = 0; aksi() }
        }
    }

    private fun aturLipatKartu(idx: Int, lipat: Boolean, indOn: Boolean) {
        val kt = kartuList[idx] ?: return
        val hdr = kartuHeader[idx] ?: return
        kartuTerlipat[idx] = lipat
        kartuIndAktif[idx] = if (lipat) indOn else true
        for (i in 0 until kt.childCount) {
            val ch = kt.getChildAt(i)
            if (ch !== hdr) ch.visibility = if (lipat) View.GONE else View.VISIBLE
        }
        kartuIkon[idx]?.alpha = if (lipat) 0.55f else 1.0f
        val showMini = lipat && kartuIndAktif[idx]
        for (ml in miniLamps[idx]) ml.visibility = if (showMini) View.VISIBLE else View.GONE
        simpanPrefs()
        if (!lipat && idx == 5 && !isRunning) {
            val mati = arrayOf("Internal: —", "Balik broadcast: —", "Mic: —", "Hasil siaran & monitor: —", "Tunda: —")
            for (i in 0 until 5) warnai(tvSehat[i], mati[i], cIdle)
        }
    }

    private fun daftarkanKartu(idx: Int, kt: LinearLayout, hdr: View) {
        kartuList[idx] = kt
        kartuHeader[idx] = hdr
        val row = (hdr as? LinearLayout) ?: (hdr as? ViewGroup)?.getChildAt(0) as? LinearLayout
        val ico = row?.getChildAt(0)
        kartuIkon[idx] = ico
        if (row != null && miniLampIdx[idx].isNotEmpty()) {
            for (k in miniLampIdx[idx].indices) {
                val ml = LedLamp(this).apply { visibility = View.GONE }
                val lp = LinearLayout.LayoutParams(dp(14), dp(14)).apply { leftMargin = dp(6) }
                row.addView(ml, lp)
                miniLamps[idx].add(ml)
            }
        }
        if (ico != null) pasangKetuk3x(ico) { aturLipatKartu(idx, !kartuTerlipat[idx], if (!kartuTerlipat[idx]) kartuIndAktif[idx] else true) }
    }
    private lateinit var lampTv: Array<TextView>
    private val hold = FloatArray(11) { -100f }

    // Panel kesehatan sinyal: 0 internal, 1 balik broadcast, 2 mic, 3 hasil siaran, 4 tunda
    private lateinit var tvSehat: Array<TextView>
    private lateinit var tvA11y: TextView
    private var snapT = 0L
    private var snapSt: IntArray? = null
    private var snapMicBlok = 0L
    private var snapMicNol = 0L
    private var snapMicGagal = 0

    private val cOk = 0xFF35F05A.toInt()
    private val cWarn = 0xFFFF8A00.toInt()
    private val cBad = 0xFFFF4D4D.toInt()
    private val cIdle = 0xFF9E9E9E.toInt()

    private val reqCode = 100
    @Volatile private var remote: IBinder? = null
    @Volatile private var pending: Int? = null
    @Volatile private var binding = false
    @Volatile private var inflight = false
    @Volatile private var onScreen = false

    private val ui = Handler(Looper.getMainLooper())
    private val cmdExec = Executors.newSingleThreadExecutor()
    private val pollExec = Executors.newSingleThreadExecutor()

    // (label, id perangkat)  id 0 = mic default
    private var opsi: List<Pair<String, Int>> = emptyList()

    // (label, nama paket)  paket null = tidak ada aplikasi siaran
    private var appOpsi: List<Pair<String, String?>> = emptyList()

    // dikirim ke service saat code 2: parameter routing/audio, UID aplikasi DBX, dan volume khusus return monitor.
    @Volatile private var cfg = intArrayOf(0, 100, 100, -1, 1, 1, 1, 0, 0, 0, 50, 0, 100, 0, 1)

    private val permListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == reqCode) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    say("Izin penghubung Shizuku diberikan. Service tetap wajib berjalan sebagai UID 0 (Magisk Root).")
                    bind()
                } else {
                    say("Izin Shizuku ditolak.")
                }
            }
        }

    private val receivedListener = Shizuku.OnBinderReceivedListener { autoConnect() }

    private val deadListener = Shizuku.OnBinderDeadListener {
        remote = null
        binding = false
        say("Shizuku berhenti. Hidupkan lagi lalu buka ulang app ini.")
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            binding = false
            if (binder == null || !binder.pingBinder()) {
                say("Binder tidak valid.")
                return
            }
            remote = binder
            val p = pending
            pending = null
            if (p != null) panggil(p)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            binding = false
            say("Service terputus.")
        }

        override fun onBindingDied(name: ComponentName?) {
            remote = null
            binding = false
            say("Service mati. Tekan salah satu tombol untuk menyambung lagi.")
        }
    }

    private fun namaTipe(t: Int): String = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "mic HP"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB aksesori"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "headset kabel"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bluetooth"
        else -> "tipe $t"
    }

    private fun muatOpsi(posMic: Int) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val l = mutableListOf(Pair("Default (sistem memilih)", 0))
        // bukan mikrofon sungguhan: tidak ditampilkan supaya tidak salah pilih
        val bukanMic = setOf(
            AudioDeviceInfo.TYPE_FM_TUNER, AudioDeviceInfo.TYPE_TV_TUNER,
            AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_BUS,
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX
        )
        for (d in am.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
            if (d.type in bukanMic) continue
            l.add(Pair("${d.productName} [${namaTipe(d.type)}] #${d.id}", d.id))
        }
        opsi = l
        val adapter = adapterKecil(l.map { it.first })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spMic.adapter = adapter
        val targetKey = if (lastMicKey.isNotEmpty()) lastMicKey else (prefs.getString("mic_key", "") ?: "")
        val posKey = if (targetKey.isNotEmpty()) l.indexOfFirst { it.first.substringBeforeLast(" #") == targetKey } else -1
        val finalPos = if (posKey >= 0) posKey else posMic.coerceIn(0, l.size - 1)
        spMic.setSelection(finalPos)
    }

    private fun namaTipeKeluar(t: Int): String = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "speaker HP"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "headset kabel"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "bluetooth"
        else -> "tipe $t"
    }

    private fun muatMon(pilihKey: String?) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val l = mutableListOf(Triple("Otomatis (headset / USB / speaker)", 0, ""))
        val bukan = setOf(
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX, AudioDeviceInfo.TYPE_BUS,
            AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_FM
        )
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (d.type in bukan) continue
            l.add(
                Triple(
                    "${d.productName} [${namaTipeKeluar(d.type)}] #${d.id}",
                    d.id, "${d.type}:${d.productName}"
                )
            )
        }
        monOpsi = l
        val adapter = adapterKecil(l.map { it.first })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spMon.adapter = adapter
        val pos = l.indexOfFirst { it.third == pilihKey && pilihKey != null }
        spMon.setSelection(if (pos >= 0) pos else 0)
    }

    private fun muatApp(pilihPkg: String?) {
        val pm = packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val daftar = pm.queryIntentActivities(i, 0)
            .map { Pair(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.second != packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
        val l = mutableListOf<Pair<String, String?>>(Pair("Tidak ada (master ke semua aplikasi)", null))
        l.addAll(daftar)
        appOpsi = l
        val adapter = adapterKecil(l.map { it.first })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spApp.adapter = adapter
        val pos = l.indexOfFirst { it.second == pilihPkg }
        spApp.setSelection(if (pos >= 0) pos else 0)
    }

    private fun pasangVolume(sb: SeekBar, tvLabel: TextView, nama: String, awal: Int) {
        sb.max = 200
        sb.progress = awal
        tvLabel.text = "$nama: $awal%"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                tvLabel.text = "$nama: $progress%"
                kirimLive()
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { simpanPrefs() }
        })
    }

    private fun versiApp(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Throwable) {
        "?"
    }

    @Suppress("DEPRECATION")
    private fun kodeVersi(): Int = try {
        val pi = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else pi.versionCode
    } catch (e: Throwable) {
        1
    }

    // ------------------------------------------------------------ tampilan (helper)

    // Palet v0.19: gelap, tenang, satu warna aksen (hijau-tosca).
    private val cLatar = 0xFF0B0F14.toInt()
    private val cKartu = 0xFF334155.toInt()
    private val cJudul = 0xFFE8EDF5.toInt()
    private val cTeks = 0xFFB4BECD.toInt()
    private val cRedup = 0xFF7C8798.toInt()
    private val cInfo = 0xFF6FA8FF.toInt()
    private val cAksen = 0xFF2DD4A7.toInt()
    private val cGaris = 0xFF232C38.toInt()
    private val cIsiKotak = 0xFF475569.toInt()

    private lateinit var tvTunda: TextView

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    private fun infoDialog(judul: String, isi: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle(judul)
            .setMessage(isi)
            .setPositiveButton("Tutup", null)
            .show()
    }

    /** Simbol "i" bulat; ketuk untuk membaca penjelasan. */
    private fun ikonInfo(judul: String, isi: String): TextView = TextView(this).apply {
        text = "i"
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(cInfo)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(1), cInfo)
        }
        contentDescription = "Info: $judul"
        layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            leftMargin = dp(10)
            gravity = Gravity.CENTER_VERTICAL
        }
        setOnClickListener { infoDialog(judul, isi) }
    }

    private fun denganInfo(v: View, judul: String, isi: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(ikonInfo(judul, isi))
    }

    private fun bulat(warna: Int, radius: Int, garis: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(warna)
            cornerRadius = dp(radius).toFloat()
            if (garis != null) setStroke(dp(1), garis)
        }

    /** Latar dengan efek tekan (riak) supaya tombol terasa responsif di jari. */
    private fun riak(isi: Drawable, radius: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), isi, bulat(0xFFFFFFFF.toInt(), radius))

    /** Ikon bulat kecil di depan judul bagian (dipilih dari awal judul). */
    private fun lencana(teks: String): TextView? {
        val glyph = when {
            teks.startsWith("SUARA APLIKASI") -> "🎵"
            teks.startsWith("ADVANCE") -> "🎛️"
            teks.startsWith("MIKROFON") -> "🎤"
            teks.startsWith("SIARAN") -> "🎧"
            teks.startsWith("MASTER") -> "🎚"
            teks.startsWith("KESEHATAN") -> "📶"
            teks.startsWith("CATATAN") -> "📝"
            else -> return null
        }
        return TextView(this).apply {
            text = glyph
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt()); setShadowLayer(8f, 0f, 0f, 0xCCFFFFFF.toInt()); background = bulat(0x382DD4A7, 10, 0x662DD4A7)
        }
    }

    private fun judulBagian(teks: String, isi: String? = null): View {
        val t = TextView(this).apply {
            text = teks
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cJudul)
        }
        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lencana(teks)?.let {
            baris.addView(it, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(10) })
        }
        baris.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (isi != null) baris.addView(ikonInfo(teks, isi))
        return baris
    }

    private fun kartu(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = bulat(cKartu, 18, cGaris)
    }

    private fun LinearLayout.tambah(v: View, atas: Int = 8) {
        addView(
            v,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(atas) }
        )
    }

    private fun tombol(teks: String, aksi: () -> Unit) = Button(this).apply {
        text = teks
        isAllCaps = false
        textSize = 13f
        setTextColor(cJudul)
        minHeight = dp(46)
        minimumHeight = dp(46)
        stateListAnimator = null
        background = riak(bulat(cIsiKotak, 12, cGaris), 12)
        setOnClickListener { aksi() }
    }

    private fun tombolBesar(teks: String, warna: Int, aksi: () -> Unit) = Button(this).apply {
        text = teks
        isAllCaps = false
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(0xFFFFFFFF.toInt())
        minHeight = dp(56)
        minimumHeight = dp(56)
        stateListAnimator = null
        background = riak(bulat(warna, 16), 16)
        setOnClickListener { aksi() }
    }

    private fun aksiTeks(teks: String, aksi: () -> Unit) = TextView(this).apply {
        text = teks
        textSize = 13f
        setTextColor(cInfo)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setOnClickListener { aksi() }
    }

    private fun kecil(teks: String = ""): TextView = TextView(this).apply {
        text = teks
        textSize = 11.5f
        setTextColor(cRedup)
    }

    /** Bagian yang bisa dilipat (tertutup bila tidak diperlukan sehari-hari). */
    private fun lipat(judul: String, isi: LinearLayout, terbuka: Boolean = false): LinearLayout {
        val kt = kartu()
        val head = TextView(this).apply {
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cJudul)
            setPadding(0, dp(8), 0, dp(8))
        }
        fun atur(b: Boolean) {
            isi.visibility = if (b) View.VISIBLE else View.GONE
            head.text = (if (b) "▾  " else "▸  ") + judul
        }
        head.setOnClickListener { atur(isi.visibility != View.VISIBLE) }
        atur(terbuka)
        kt.addView(head)
        kt.tambah(isi, 4)
        return kt
    }

    /** Slider volume: aksen hijau-tosca, area sentuh 40 dp supaya mudah digeser dengan jempol. */
    private fun gayaSeek(sb: SeekBar) {
        sb.progressTintList = ColorStateList.valueOf(cAksen)
        sb.progressBackgroundTintList = ColorStateList.valueOf(0xFF2A3441.toInt())
        sb.thumbTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
        sb.setPadding(dp(14), 0, dp(14), 0)
    }

    private fun volumeBaris(tvLabel: TextView, sb: SeekBar): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        tvLabel.setTextColor(cTeks)
        tvLabel.textSize = 13f
        gayaSeek(sb)
        addView(tvLabel)
        addView(sb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))
    }

    /** Saklar: tinggi 48 dp, aksen saat hidup, teks kecil rapi. */
    private fun gayaSwitch(sw: Switch) {
        sw.textSize = 13.5f
        sw.setTextColor(cTeks)
        sw.minHeight = dp(48)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(states, intArrayOf(cAksen, 0xFF8A94A4.toInt()))
        sw.trackTintList = ColorStateList(states, intArrayOf(0x662DD4A7, 0xFF2A3441.toInt()))
    }

    /** Pilihan (spinner) dibungkus kotak bulat dengan panah, teks 13,5 sp. */
    private fun kotak(sp: Spinner): View {
        sp.background = null
        sp.setPadding(dp(12), 0, dp(32), 0)
        return FrameLayout(this).apply {
            background = bulat(cIsiKotak, 12, cGaris)
            addView(sp, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
            addView(
                TextView(this@MainActivity).apply {
                    text = "▾"
                    textSize = 14f
                    setTextColor(cRedup)
                },
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    rightMargin = dp(12)
                }
            )
        }
    }

    /** Adapter pilihan dengan teks kecil dan rapi (item terpilih dan daftar buka). */
    private fun adapterKecil(daftar: List<String>): ArrayAdapter<String> =
        object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, daftar) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.textSize = 13.5f
                v.setTextColor(cJudul)
                v.maxLines = 1
                v.ellipsize = android.text.TextUtils.TruncateAt.END
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.textSize = 13.5f
                v.setPadding(dp(14), dp(12), dp(14), dp(12))
                return v
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("dbx", Context.MODE_PRIVATE)

        lamps = Array(11) { LedLamp(this) }
        lampTv = Array(11) {
            TextView(this).apply {
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(cTeks)
                text = "—"
            }
        }

        fun baris(vararg item: Pair<Int, String>): LinearLayout {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((idx, cap) in item) {
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                box.addView(lamps[idx])
                box.addView(lampTv[idx])
                box.addView(kecil(cap).apply { gravity = Gravity.CENTER })
                row.addView(box, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            return row
        }

        fun pilihan(daftar: List<String>, pos: Int): Spinner = Spinner(this).apply {
            val a = adapterKecil(daftar)
            a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            adapter = a
            setSelection(pos.coerceIn(0, daftar.size - 1))
        }

        spMic = Spinner(this)
        spApp = Spinner(this)
        sbInt = SeekBar(this)
        sbAdv = SeekBar(this)
        tvAdv = TextView(this)
        cbAdv = Switch(this).apply { text = "AKTIFKAN JALUR ADVANCE"; isChecked = prefs.getBoolean("advOn", true); setOnCheckedChangeListener { _, _ -> kirimLive(); simpanPrefs() } }
        gayaSwitch(cbAdv)
        spAdvMode = pilihan(listOf("OTOMATIS · SEMUA SUARA SELAIN INPUT 1 & SIARAN", "HANYA GAME & PANGGILAN (VOIP)"), prefs.getInt("advMode", 0))
        sbMic = SeekBar(this)
        tvInt = TextView(this)
        tvMic = TextView(this)
        cbLim = Switch(this).apply {
            text = "Limiter (cegah suara pecah)"
            isChecked = prefs.getBoolean("lim", true)
            setOnCheckedChangeListener { _, _ -> kirimLive(); simpanPrefs() }
        }
        cbMic = Switch(this).apply {
            text = "MIC AKTIF"
            isChecked = prefs.getBoolean("mic", true)
            setOnCheckedChangeListener { _, _ -> simpanPrefs(); if (siapSimpan && isRunning) { ui.removeCallbacks(hotReloadTask); ui.postDelayed(hotReloadTask, 300L) } }
        }
        cbAll = Switch(this).apply {
            text = "Semua jenis suara"
            isChecked = prefs.getBoolean("all", true)
            setOnCheckedChangeListener { _, _ -> simpanPrefs() }
        }
        cbJaga = Switch(this).apply {
            text = "Cadangan: jendela kecil"
            isChecked = prefs.getBoolean("jaga2", false)
            setOnCheckedChangeListener { _, _ -> simpanPrefs() }
        }
        cbPemicu = Switch(this).apply {
            text = "Pemicu siar/rekam"
            isChecked = prefs.getBoolean("pemicu", true)
            setOnCheckedChangeListener { _, _ -> simpanPrefs() }
        }
        listOf(cbLim, cbMic, cbAll, cbJaga, cbPemicu).forEach { gayaSwitch(it) }
        spCap = pilihan(
            listOf("Policy · bisa kecualikan app siaran", "Submix · hampir semua aplikasi"),
            prefs.getInt("cap", 0)
        )
        spMicSrc = pilihan(
            listOf("Di aplikasi ini (disarankan)", "Di proses Shizuku (lama, biasanya senyap)"),
            prefs.getInt("msrc", 0)
        )
        spMon = Spinner(this)
        sbMon = SeekBar(this)
        tvMon = TextView(this)
        sbRet = SeekBar(this)
        tvRet = TextView(this)
        muatOpsi(0)
        muatApp(prefs.getString("bc", null))
        muatMon(prefs.getString("mon", null))
        pasangVolume(sbInt, tvInt, "VOLUME INTERNAL", prefs.getInt("vi", 100))
        pasangVolume(sbAdv, tvAdv, "VOLUME ADVANCE", prefs.getInt("vadv", 100))
        pasangVolume(sbMic, tvMic, "Volume mic", prefs.getInt("vm", 100))
        pasangVolume(sbMon, tvMon, "Volume monitor", prefs.getInt("vmon", 50))
        pasangVolume(sbRet, tvRet, "Volume balik siaran", prefs.getInt("vret", 100))
        fun buatKotakEq(ch: Int, arr: FloatArray): LinearLayout {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(10)); background = bulat(0xFF1E293B.toInt(), 12, cGaris) }
            val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            hdr.addView(TextView(this).apply { text = "EQUALIZER 16-PITA (INPUT $ch)"; textSize = 12f; setTypeface(typeface, Typeface.BOLD); setTextColor(cAksen) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val btnF = aksiTeks("FLAT") {}; hdr.addView(btnF); box.addView(hdr)
            val hsv = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val sbs = arrayOfNulls<SeekBar>(16); val tvs = arrayOfNulls<TextView>(16); val sv = prefs.getString("eq$ch", null)?.split(",")
            for (i in 0 until 16) {
                val idb = sv?.getOrNull(i)?.toFloatOrNull()?.coerceIn(-12f, 12f) ?: 0f; arr[i] = idb
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(4), dp(4), dp(4), dp(2)) }
                val tvV = kecil(if (idb == 0f) "0" else String.format(Locale.US, "%+.1f", idb)).apply { textSize = 10f }
                val sb = SeekBar(this).apply { max = 48; progress = ((idb + 12f) * 2f).toInt().coerceIn(0, 48); gayaSeek(this)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, pr: Int, u: Boolean) { val db = (pr - 24) / 2f; arr[i] = db; tvV.text = if (db == 0f) "0" else String.format(Locale.US, "%+.1f", db); kirimDspLive() }
                        override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) { simpanPrefs() }
                    })
                }
                sbs[i] = sb; tvs[i] = tvV; col.addView(tvV); col.addView(sb, LinearLayout.LayoutParams(dp(84), dp(32))); col.addView(kecil(EQ16_LABELS[i]).apply { textSize = 10f; setTypeface(typeface, Typeface.BOLD) }); row.addView(col)
            }
            btnF.setOnClickListener { for (i in 0 until 16) { arr[i] = 0f; sbs[i]?.progress = 24; tvs[i]?.text = "0" }; kirimDspLive(); simpanPrefs() }
            hsv.addView(row); box.tambah(hsv, 4); return box
        }
        fun pasangFx(sb: SeekBar, tvL: TextView, nm: String, aw: Int) { sb.max = 100; sb.progress = aw; tvL.text = "$nm: $aw%"; sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar?, pr: Int, u: Boolean) { tvL.text = "$nm: $pr%"; kirimDspLive() }; override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) { simpanPrefs() } }) }
        sbLoud = SeekBar(this); tvLoud = TextView(this); sbClar = SeekBar(this); tvClar = TextView(this); sbWide = SeekBar(this); tvWide = TextView(this)
        pasangFx(sbLoud, tvLoud, "LOUDNESS", prefs.getInt("loud", 0)); pasangFx(sbClar, tvClar, "CLARITY", prefs.getInt("clar", 0)); pasangFx(sbWide, tvWide, "STEREO WIDENER", prefs.getInt("wide", 0))
        spVerb = pilihan(listOf("01 · LARGE HALL (2.6s)", "02 · VOCAL PLATE (1.8s)", "03 · WARM ROOM (1.1s)", "04 · STEREO CHORUS + VERB"), prefs.getInt("vpreset", 1))
        sbRevMix = SeekBar(this); tvRevMix = TextView(this); sbRevDec = SeekBar(this); tvRevDec = TextView(this)
        pasangFx(sbRevMix, tvRevMix, "MIDIVERB MIX (DRY/WET)", prefs.getInt("vmix", 25)); pasangFx(sbRevDec, tvRevDec, "MIDIVERB DECAY", prefs.getInt("vdec", 55))


        tvTunda = TextView(this).apply {
            textSize = 13f
            setTextColor(cIdle)
            text = "Tunda mic → headset: —"
        }
        tvStat = kecil()
        tvSehat = Array(5) {
            TextView(this).apply {
                textSize = 12.5f
                setTextColor(cIdle)
                text = "—"
            }
        }
        tvA11y = TextView(this).apply { textSize = 13f }
        tv = TextView(this).apply {
            setTextIsSelectable(true)
            textSize = 12f
            setTextColor(cTeks)
            maxLines = 6
            ellipsize = android.text.TextUtils.TruncateAt.END
            text = "Jalankan Shizuku dengan backend Root Magisk (UID 0), izinkan DBX, lalu tekan MULAI."
        }

        // ---- panel atas (selalu terlihat): status, tunda, MULAI / STOP
        val atas = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(0xFF0F141B.toInt())
        }
        val judulRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tvJudul = TextView(this).apply {
            text = "DBX PoC"
            pasangKetuk3x(this) { pinkReq = !pinkReq; if (isRunning) minta(9) else if (pinkReq) mulai() }
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cJudul)
        }
        btnPower = Button(this).apply {
            text = "OFF"
            isAllCaps = false
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(cIdle)
            minHeight = dp(34)
            minimumHeight = dp(34)
            setPadding(dp(14), 0, dp(14), 0)
            stateListAnimator = null
            background = riak(bulat(cIsiKotak, 10, cGaris), 10)
            setOnClickListener { if (isRunning) minta(3) else mulai() }
        }
        judulRow.addView(tvJudul)
        judulRow.addView(kecil("  v${versiApp()}"))
        judulRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        judulRow.addView(btnPower)
        judulRow.addView(
            ikonInfo(
                "Hak akses audio",
                "Hak akses audio: Magisk Root lewat backend Shizuku. UID 0 wajib; mode ADB/shell tidak dipakai.\n\n© 2026 Banjarmadu"
            )
        )
        atas.addView(judulRow)
        atas.tambah(
            denganInfo(
                tvTunda, "Tunda mic",
                "Perkiraan waktu dari mic sampai terdengar di headset (monitor), dihitung dari isi antrean dan buffer.\n\n" +
                    "Belum termasuk bawaan perangkat keras HP. Headset Bluetooth biasanya menambah 100 ms atau lebih; " +
                    "kabel atau USB jauh lebih cepat.\n\n" +
                    "Di bawah 40 ms terasa nyaris langsung. Hijau ≤ 40 ms, jingga ≤ 80 ms, merah di atasnya."
            ), 4
        )


        // ---- isi yang bisa digulir
        val isi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }

        // 1. Input 1
        val k1 = kartu()
        val h1 = judulBagian(
                "SUARA APLIKASI (INPUT 1)",
                "Audio internal stereo dari aplikasi yang sedang diputar (musik, video, game). Ditangkap lalu diolah."
            )
        k1.addView(h1)
        daftarkanKartu(0, k1, h1)
        k1.tambah(
            denganInfo(
                kotak(spCap), "Cara tangkap",
                "Policy: bisa mengecualikan aplikasi siaran dari tangkapan, tetapi hanya sebagian aplikasi yang tertangkap; suara headset tetap normal.\n\n" +
                    "Submix: menangkap hampir semua aplikasi (cara DbxComp), tetapi aplikasi siaran tidak bisa dikecualikan dan suara ke headset bisa mati selama DBX jalan."
            ), 10
        )
        k1.tambah(
            denganInfo(
                cbAll, "Semua jenis suara",
                "Hidup: semua jenis suara ditangkap (musik, game, video, nada lain).\nMati: hanya musik/game."
            )
        )
        k1.tambah(baris(Pair(0, "masuk"), Pair(1, "setelah volume")), 10)
        k1.tambah(buatKotakEq(1, eq1Vals), 8)
        val fx1 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(10)); background = bulat(0xFF1E293B.toInt(), 12, cGaris) }
        fx1.addView(TextView(this).apply { text = "PROSESOR AUDIO INPUT 1"; textSize = 12f; setTypeface(typeface, Typeface.BOLD); setTextColor(cAksen) })
        fx1.tambah(volumeBaris(tvLoud, sbLoud), 6); fx1.tambah(volumeBaris(tvClar, sbClar), 4); fx1.tambah(volumeBaris(tvWide, sbWide), 4); k1.tambah(fx1, 8)
        k1.tambah(volumeBaris(tvInt, sbInt), 4)
        isi.tambah(k1, 10)

        // 1B. ADVANCE
        val kAdv = kartu()
        val hAdv = judulBagian("ADVANCE", "Menangkap sisa suara aplikasi/sistem selain Input 1 & selain Aplikasi Siaran, masuk ke Master L/R.")
        kAdv.addView(hAdv)
        daftarkanKartu(1, kAdv, hAdv)
        kAdv.tambah(kotak(spAdvMode), 10)
        kAdv.tambah(cbAdv, 8)
        kAdv.tambah(baris(Pair(9, "MASUK"), Pair(10, "SETELAH VOLUME")), 10)
        kAdv.tambah(volumeBaris(tvAdv, sbAdv), 4)
        isi.tambah(kAdv, 10)

        // 2. Input 2
        val k2 = kartu()
        val h2 = judulBagian(
                "MIKROFON (INPUT 2)",
                "Mikrofon HP, headset, atau USB. Suaranya dicampur ke master bersama Input 1."
            )
        k2.addView(h2)
        daftarkanKartu(2, k2, h2)
        k2.tambah(
            denganInfo(
                cbMic, "Mic aktif",
                "Matikan hanya untuk uji: master hanya berisi Input 1. Jika Input 2 dicurigai menggagalkan jalur lain, matikan dulu di sini."
            ), 10
        )
        k2.tambah(
            denganInfo(
                cbJaga, "Cadangan: jendela kecil",
                "Cadangan bila Pemicu belum cukup. Saat aplikasi siar/rekam mulai, sistem bisa membisukan mic dan internal DBX karena DBX tidak tampil di layar. " +
                    "Bila mic terdeteksi mati atau dibisukan, DBX otomatis membuka jendela kecil mengambang dan mengaktifkan ulang mic + internal.\n\n" +
                    "Biarkan jendela kecil itu tetap tampil selama siaran supaya DBX tetap dianggap aplikasi di layar.\n\n" +
                    "Memakai Root untuk membuka jendela. Bila HP tidak mendukung jendela mengambang, jendela tampil sebagai kotak kecil biasa. " +
                    "Hanya bekerja bila sumber mic = \"Di aplikasi ini\"."
            )
        )
        k2.tambah(kotak(spMic), 8)
        k2.tambah(baris(Pair(2, "masuk"), Pair(3, "setelah volume")), 10)
        k2.tambah(buatKotakEq(2, eq2Vals), 8)
        val fx2 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(10)); background = bulat(0xFF1E293B.toInt(), 12, cGaris) }
        fx2.addView(TextView(this).apply { text = "REVERB ALESIS MIDIVERB 4 (INPUT 2)"; textSize = 12f; setTypeface(typeface, Typeface.BOLD); setTextColor(cAksen) })
        fx2.tambah(kotak(spVerb), 6); fx2.tambah(volumeBaris(tvRevMix, sbRevMix), 6); fx2.tambah(volumeBaris(tvRevDec, sbRevDec), 4); k2.tambah(fx2, 8)
        k2.tambah(volumeBaris(tvMic, sbMic), 4)
        val a11yRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        a11yRow.addView(tvA11y, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        a11yRow.addView(
            aksiTeks("Buka") {
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Throwable) {
                    say("Tidak bisa membuka pengaturan aksesibilitas: $e")
                }
            }
        )
        a11yRow.addView(
            ikonInfo(
                "Layanan aksesibilitas",
                "Agar mic tetap hidup saat aplikasi siaran merekam.\n\n" +
                    "Buka: Aksesibilitas > Aplikasi terinstal (atau Layanan terunduh) > \"DBX PoC (mic bersamaan)\" > hidupkan.\n\n" +
                    "Layanan ini kosong: tidak membaca layar dan tidak mengirim data apa pun.\n\n" +
                    "Jika tombolnya abu-abu / muncul \"Pengaturan dibatasi\" (Android 13 ke atas): Info aplikasi DBX PoC > menu ⋮ > " +
                    "Izinkan pengaturan terbatas, lalu ulangi."
            )
        )
        k2.tambah(a11yRow, 10)
        isi.tambah(k2, 10)

        // 3. Siaran & monitor
        val k3 = kartu()
        val h3 = judulBagian(
                "SIARAN & MONITOR",
                "Aplikasi siaran = aplikasi tempat suara hasil DBX dipakai (mis. Smule). Monitor = dengar hasilnya di headset."
            )
        k3.addView(h3)
        daftarkanKartu(3, k3, h3)
        k3.tambah(
            denganInfo(
                kecil("Aplikasi siaran").apply { setTextColor(cTeks) }, "Aplikasi siaran",
                "Suara aplikasi ini dicegah masuk ke master, tetapi ia tetap menerima master lewat jalur mic."
            ), 10
        )
        k3.tambah(kotak(spApp), 4)
        k3.tambah(
            denganInfo(
                cbPemicu, "Pemicu siar/rekam",
                "Begitu aplikasi siaran di atas mulai live/rekam, DBX otomatis menjalankan urutan di dapur (service Root), tanpa jendela:\n\n" +
                    "Posisi 1 (sedang jalan): stop lalu start = 1 > 0 > 1.\n" +
                    "Posisi 0 (sedang berhenti): start, stop, start = 0 > 1 > 0 > 1.\n\n" +
                    "Hasil akhir selalu START. Ada jeda ±0,6 detik supaya aplikasi siar selesai memulai dulu.\n\n" +
                    "Wajib memilih Aplikasi siaran. Pemicu aktif setelah MULAI ditekan satu kali. " +
                    "Hasilnya ditulis di status atas (\"pemicu siar/rekam: ...\")."
            ), 8
        )
        k3.tambah(
            denganInfo(
                volumeBaris(tvRet, sbRet), "Volume balik siaran",
                "Volume balik hanya mengatur suara Smule/YouTube di monitor; tidak masuk master atau siaran."
            ), 8
        )
        k3.tambah(baris(Pair(7, "balik dari app siaran")), 6)
        k3.tambah(
            denganInfo(
                kecil("Monitor (dengar di headset)").apply { setTextColor(cTeks) }, "Monitor",
                "Monitor wajib untuk routing virtual eksklusif: audio sumber dialihkan ke jalur virtual, hasil olahan saja yang keluar ke headset."
            ), 14
        )
        k3.tambah(kotak(spMon), 4)
        k3.tambah(volumeBaris(tvMon, sbMon), 8)
        k3.tambah(baris(Pair(8, "keluar ke monitor")), 6)
        isi.tambah(k3, 10)

        // 4. Master
        val k4 = kartu()
        val h4 = judulBagian(
                "MASTER (STEREO L/R)",
                "Hasil gabungan Input 1 + Input 2 yang dikirim ke siaran dan monitor. Limiter mencegah suara pecah; lampu limiter menunjukkan berapa dB suara ditekan."
            )
        k4.addView(h4)
        daftarkanKartu(4, k4, h4)
        k4.tambah(cbLim, 10)
        k4.tambah(baris(Pair(4, "master L"), Pair(5, "master R"), Pair(6, "limiter (dB)")), 10)
        isi.tambah(k4, 10)

        // 5. Kesehatan sinyal
        val k5 = kartu()
        val h5 = judulBagian(
                "KESEHATAN SINYAL",
                "Diperbarui tiap ±1 detik.\nHijau = lancar, jingga = gangguan ringan, merah = putus/gangguan, abu-abu = sepi atau belum jalan."
            )
        k5.addView(h5)
        daftarkanKartu(5, k5, h5)
        for (t in tvSehat) k5.tambah(t, 6)
        isi.tambah(k5, 10)

        // Catatan hasil (hasil tombol / pesan kesalahan muncul di sini)
        val kCatatan = kartu()
        val catHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        catHead.addView(judulBagian("CATATAN"), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        var lebar = false
        val btnLebar = aksiTeks("Lebar") {}
        btnLebar.setOnClickListener {
            lebar = !lebar
            tv.maxLines = if (lebar) Int.MAX_VALUE else 6
            btnLebar.text = if (lebar) "Ringkas" else "Lebar"
        }
        catHead.addView(btnLebar)
        catHead.addView(
            aksiTeks("Salin") {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("catatan DBX", tv.text))
                Toast.makeText(this, "Catatan disalin", Toast.LENGTH_SHORT).show()
            }
        )
        kCatatan.addView(catHead)
        kCatatan.tambah(tv, 4)
        daftarkanKartu(6, kCatatan, catHead)
        isi.tambah(kCatatan, 0)

        // 6. Alat uji (tertutup)
        val alat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        alat.tambah(
            denganInfo(
                kotak(spMicSrc), "Sumber mic",
                "Di aplikasi ini: mic diambil oleh aplikasi lalu dikirim ke mixer (disarankan).\nDi proses Shizuku: cara lama, biasanya senyap."
            ), 4
        )
        alat.tambah(
            denganInfo(
                tombol("Segarkan daftar input & aplikasi") {
                    muatOpsi(spMic.selectedItemPosition)
                    muatApp(appOpsi.getOrNull(spApp.selectedItemPosition)?.second)
                    muatMon(monOpsi.getOrNull(spMon.selectedItemPosition)?.third)
                    say("Daftar diperbarui (${opsi.size - 1} perangkat input, ${appOpsi.size - 1} aplikasi).")
                }, "Segarkan daftar",
                "Muat ulang daftar mic, aplikasi, dan keluaran monitor (mis. setelah mencolok headset atau USB)."
            )
        )
        alat.tambah(
            denganInfo(
                tombol("Cek (tahap 1)") { minta(1) }, "Cek",
                "Memeriksa apakah jalur audio bisa dibuat, tanpa menjalankan mix."
            )
        )
        alat.tambah(
            denganInfo(
                tombol("Tes mic (tekan Stop dulu)") { tesMic() }, "Tes mic",
                "Tes mic tanpa policy/mix. Bicara atau tepuk keras selama tes. Tekan STOP dulu."
            )
        )
        alat.tambah(
            denganInfo(
                tombol("Diagnosa: pemutar & perekam aktif") { minta(6) }, "Diagnosa",
                "Menampilkan siapa yang sedang memutar dan merekam, dan siapa yang lolos atau disenyapkan."
            )
        )
        alat.tambah(
            denganInfo(
                tombol("Diagnosa tertunda 12 detik") {
                    say("Pindah ke aplikasi yang diuji dan putar suaranya. Hasil muncul di sini setelah 12 detik.")
                    ui.postDelayed({ minta(6) }, 12000)
                }, "Diagnosa tertunda",
                "Sama dengan Diagnosa, tetapi menunggu 12 detik supaya sempat pindah ke aplikasi yang diuji."
            )
        )
        alat.tambah(
            denganInfo(
                tombol("Uji jendela pengaktif") { startActivity(Intent(this, PopupActivity::class.java)) },
                "Jendela pengaktif",
                "Membuka jendela kecil yang sama dengan yang dibuka otomatis oleh penjaga. Tombol \"Aktifkan ulang\" di dalamnya melakukan STOP lalu MULAI."
            )
        )
        alat.tambah(tvStat, 10)
        isi.tambah(lipat("Alat uji & detail teknis", alat), 10)

        isi.tambah(kecil("© 2026 Banjarmadu").apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(6)); pasangKetuk3x(this) { for (i in 0 until 7) aturLipatKartu(i, true, i == 4); say("Mode Ringkas: Semua kotak dilipat, indikator padam (kecuali Master L/R).") } }, 14)

        val sv = ScrollView(this)
        sv.addView(isi)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cLatar)
        }
        root.addView(atas, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        spVerb.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener { override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) { kirimDspLive(); simpanPrefs() }; override fun onNothingSelected(p: android.widget.AdapterView<*>?) {} }; listOf(spCap, spMicSrc, spMic, spApp, spMon, spAdvMode).forEach { pasangAutoSimpanSpinner(it) }
        for (i in 0 until 7) {
            val f = prefs.getBoolean("fold_$i", false)
            val ind = prefs.getBoolean("ind_$i", true)
            if (f) aturLipatKartu(i, true, ind)
        }
        siapSimpan = true

        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListenerSticky(receivedListener)
        Shizuku.addBinderDeadListener(deadListener)
        tampilLampu(false, IntArray(11))
        tampilA11y()
    }

    override fun onResume() {
        super.onResume()
        onScreen = true
        tampilA11y()
        autoConnect()
        ui.post(pollTask)
    }

    override fun onPause() {
        onScreen = false
        ui.removeCallbacks(pollTask)
        simpanPrefs()
        super.onPause()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        Shizuku.removeBinderReceivedListener(receivedListener)
        Shizuku.removeBinderDeadListener(deadListener)
        // service privileged tetap dikelola oleh Shizuku; mix dilepas melalui tombol Stop.
        cmdExec.shutdown()
        pollExec.shutdown()
        super.onDestroy()
    }

    private fun say(s: String) {
        runOnUiThread { tv.text = s }
    }

    private fun autoConnect() {
        try {
            if (Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED &&
                remote == null && !binding
            ) bind()
        } catch (e: Throwable) {
            // Shizuku belum siap
        }
    }

    // ------------------------------------------------------------ lampu & status

    private val pollTask = object : Runnable {
        override fun run() {
            if (!onScreen) return
            val b = remote
            if (b != null && !inflight) {
                inflight = true
                pollExec.execute {
                    try {
                        ambilStatus(b)
                    } finally {
                        inflight = false
                    }
                }
            }
            ui.postDelayed(this, 40)
        }
    }

    private fun ambilStatus(b: IBinder) {
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        try {
            b.transact(5, d, r, 0)
            r.readException()
            val running = r.readInt() != 0
            // 6 puncak + balik broadcast + keluaran monitor + gain limiter terendah (x1000)
            val lv = IntArray(11) { r.readInt() }
            // underrun, int kosong, mic kosong, dibuang, gagal int, gagal mic, buffer track,
            // blok internal, nol internal, blok mic, nol mic, monitor drop, virtual drop,
            // blok audio balik broadcast, nol audio balik, read gagal audio balik
            // lalu (0.15): balik broadcast kosong, antrean ms: internal, mic, balik, monitor, virtual, lalu buffer monitor ms
            val st = IntArray(23) { r.readInt() }
            val msg = r.readString() ?: ""
            runOnUiThread {
                tampilLampu(running, lv)
                tampilStatus(running, st, msg)
            }
        } catch (e: Throwable) {
            // service belum siap / terputus; ditangani listener
        } finally {
            d.recycle()
            r.recycle()
        }
    }

    private fun tampilLampu(running: Boolean, lv: IntArray) {
        // lv dari service: 0..5 puncak, 6 balik broadcast, 7 keluaran monitor, 8 gain limiter terendah
        val peta = intArrayOf(0, 1, 2, 3, 4, 5, 7, 8, 9, 10) // lv[i] -> nomor lampu
        val lampKeKartu = intArrayOf(0, 0, 2, 2, 4, 4, 4, 3, 3, 1, 1)
        for (i in 0 until 10) {
            val lamp = peta[i]
            val cIdx = lampKeKartu[lamp]
            val lipat = kartuTerlipat[cIdx]
            val adaMini = lipat && kartuIndAktif[cIdx] && miniLampIdx[cIdx].contains(lamp)
            if (lipat && !adaMini) continue
            val nv = if (running) peakToDb(lv[i]) else -100f
            hold[lamp] = if (nv >= hold[lamp]) nv else maxOf(nv, hold[lamp] - 1.2f)
            val col = ledColorPeak(hold[lamp])
            if (!lipat) {
                lamps[lamp].set(col, ledGlowPeak(hold[lamp]))
                lampTv[lamp].text = if (hold[lamp] <= -90f) "—" else String.format(Locale.US, "%.1f dB", hold[lamp])
            } else {
                val posMini = miniLampIdx[cIdx].indexOf(lamp)
                if (posMini >= 0) miniLamps[cIdx][posMini].set(col, 0f)
            }
        }
        if (!kartuTerlipat[4]) {
            val g = lv[10].coerceIn(1, 1000) / 1000f
            val gr = if (running) -20f * log10(g) else 0f
            hold[6] = if (gr >= hold[6]) gr else maxOf(gr, hold[6] - 0.25f)
            if (hold[6] < 0f) hold[6] = 0f
            lamps[6].set(ledColorGr(hold[6]), (hold[6] / 6f).coerceIn(0f, 1f))
            lampTv[6].text = if (hold[6] < 0.05f) "0.0" else String.format(Locale.US, "%.1f", hold[6])
        }
    }

    private fun stopMicService() {
        micActive = false
        runOnUiThread { stopService(Intent(this, MicService::class.java)) }
    }

    private fun tampilStatus(running: Boolean, st: IntArray, msg: String) {
        // jangan matikan layanan mic hanya karena jeda singkat (pemicu stop/start berlangsung ±1 detik)
        val tNow = SystemClock.elapsedRealtime()
        if (running) {
            sejakBerhenti = 0L
        } else {
            if (sejakBerhenti == 0L) sejakBerhenti = tNow
            if (micActive && tNow - sejakBerhenti > 3000L) stopMicService()
        }
        isRunning = running
        if (running) {
            tvJudul.textSize = 21f
            tvJudul.setTextColor(cAksen)
            tvJudul.setShadowLayer(14f, 0f, 0f, cAksen)
            btnPower.text = "ON"
            btnPower.setTextColor(0xFFFFFFFF.toInt())
            btnPower.background = riak(bulat(0xFF1E8E3E.toInt(), 10), 10)
        } else {
            tvJudul.textSize = 18f
            tvJudul.setTextColor(cJudul)
            tvJudul.setShadowLayer(0f, 0f, 0f, 0)
            btnPower.text = "OFF"
            btnPower.setTextColor(cIdle)
            btnPower.background = riak(bulat(cIsiKotak, 10, cGaris), 10)
        }
        if (msg.isNotBlank()) say(msg)
        val ms = if (st[6] > 0) st[6] * 1000 / SR else 0
        tvStat.text = "underrun track: ${st[0]}  ·  internal putus: ${st[1]}  ·  mic putus: ${st[2]}" +
            "  ·  dibuang: ${st[3]}  ·  read gagal: ${st[4]}/${st[5]}  ·  buffer track: $ms ms" +
            "\nmic: blok ${st[9]} (nol-murni ${st[10]})  ·  internal: blok ${st[7]} (nol-murni ${st[8]})" +
            "  ·  monitor drop: ${st[11]}  ·  virtual drop: ${st[12]}" +
            "\nbalik broadcast: blok ${st[13]} (nol-murni ${st[14]}) · read gagal ${st[15]}" +
            (if (MicService.info.isNotEmpty()) "\nmic aplikasi: ${MicService.info}" else "")
        tampilA11y()
        perbaruiKesehatan(running, st)
    }

    private fun tampilA11y() {
        if (DbxA11yService.aktif) {
            tvA11y.text = "Aksesibilitas DBX: AKTIF"
            tvA11y.setTextColor(cOk)
        } else {
            tvA11y.text = "Aksesibilitas DBX: MATI (mic bisa dibisukan saat siaran)"
            tvA11y.setTextColor(cWarn)
        }
    }

    private fun warnai(t: TextView, teks: String, warna: Int) {
        t.text = teks
        t.setTextColor(warna)
    }

    /**
     * Ringkasan sehat/tidaknya tiap jalur, dihitung dari selisih penghitung tiap ±1 detik.
     * Jalur yang bisa sepi (internal, balik broadcast) hanya dianggap putus bila aliran sedang berjalan.
     * Angka tunda adalah PERKIRAAN dari isi antrean; belum termasuk buffer perangkat keras/sistem.
     */
    private fun perbaruiKesehatan(running: Boolean, st: IntArray) {
        if (!running) {
            snapSt = null
            if (lastTundaMs != -1) {
                lastTundaMs = -1
                warnai(tvTunda, "Tunda mic → headset: —", cIdle)
            }
            if (!kartuTerlipat[5]) {
                val mati = arrayOf("Internal: —", "Balik broadcast: —", "Mic: —", "Hasil siaran & monitor: —", "Tunda: —")
                for (i in 0 until 5) warnai(tvSehat[i], mati[i], cIdle)
            }
            return
        }
        val keMonCepat = st[18] + 2 * BLOK_MS + st[20] + st[22]
        if (keMonCepat != lastTundaMs) {
            lastTundaMs = keMonCepat
            val wTunda = if (keMonCepat <= 40) cOk else if (keMonCepat <= 80) cWarn else cBad
            warnai(tvTunda, "Tunda mic → headset ≈ ${keMonCepat} ms", wTunda)
        }
        if (kartuTerlipat[5]) return
        val now = SystemClock.elapsedRealtime()
        val prev = snapSt
        if (prev == null) {
            snapSt = st.copyOf()
            snapT = now
            snapMicBlok = MicService.blok
            snapMicNol = MicService.blokNol
            snapMicGagal = MicService.gagalKirim
            for (i in 0 until 5) warnai(tvSehat[i], "mengukur...", cIdle)
            return
        }
        val dt = now - snapT
        if (dt < 1000L) return

        fun d(i: Int): Int = (st[i] - prev[i]).coerceAtLeast(0)
        fun perDetik(n: Int): Int = (n * 1000L / dt).toInt()

        // --- Internal (Input 1)
        val aliranInt = perDetik(d(7))
        val kosongInt = d(1)
        val gagalInt = d(4)
        if (aliranInt < 20) {
            warnai(tvSehat[0], "Internal: sepi (tidak ada aliran suara)", cIdle)
        } else if (kosongInt > 0 || gagalInt > 0) {
            warnai(tvSehat[0], "Internal: PUTUS-PUTUS (kosong ${kosongInt}×, read gagal ${gagalInt}× per ±1 dtk)", cBad)
        } else {
            val sepi = d(8) * 100L >= d(7) * 95L
            warnai(tvSehat[0], "Internal: lancar (${aliranInt} blok/dtk)" + (if (sepi) " · tidak ada suara diputar" else ""), cOk)
        }

        // --- Audio balik dari aplikasi siaran (hanya ke monitor)
        val aliranRet = perDetik(d(13))
        val kosongRet = d(16)
        val gagalRet = d(15)
        if (st[13] == 0) {
            warnai(tvSehat[1], "Balik broadcast: tidak tersedia / belum ada suara dari aplikasi siaran", cIdle)
        } else if (aliranRet < 20) {
            warnai(tvSehat[1], "Balik broadcast: sepi", cIdle)
        } else if (kosongRet > 0 || gagalRet > 0) {
            warnai(tvSehat[1], "Balik broadcast: PUTUS-PUTUS (kosong ${kosongRet}×, read gagal ${gagalRet}×)", cBad)
        } else {
            warnai(tvSehat[1], "Balik broadcast: lancar (${aliranRet} blok/dtk)", cOk)
        }

        // --- Mic (Input 2)
        val c = cfg
        val micOn = c[5] != 0
        val micDiApp = c[8] == 0
        if (!micOn) {
            warnai(tvSehat[2], "Mic: dimatikan (mode uji)", cIdle)
        } else if (micDiApp) {
            val blok = MicService.blok
            val nol = MicService.blokNol
            val gagal = MicService.gagalKirim
            val dBlok = (blok - snapMicBlok).coerceAtLeast(0L)
            val dNol = (nol - snapMicNol).coerceAtLeast(0L)
            val dGagal = (gagal - snapMicGagal).coerceAtLeast(0)
            val aliranMic = (dBlok * 1000L / dt).toInt()
            val kosongMic = d(2)
            if (!micActive) {
                warnai(tvSehat[2], "Mic: belum berjalan", cIdle)
            } else if (MicService.dibisukan == 1) {
                val saran = if (DbxA11yService.aktif) "aksesibilitas sudah aktif tetapi tetap dibisukan"
                else "coba aktifkan layanan aksesibilitas DBX"
                warnai(tvSehat[2], "Mic: DIBISUKAN sistem (aplikasi lain merekam di depan) · $saran", cBad)
            } else if (aliranMic < 160) {
                warnai(tvSehat[2], "Mic: TERSENDAT (${aliranMic} blok/dtk, normal ${1000 / BLOK_MS})", cWarn)
            } else if (dBlok > 0L && dNol * 100L >= dBlok * 95L) {
                warnai(tvSehat[2], "Mic: senyap total (nol-murni) · mic tertutup atau diblokir sistem", cBad)
            } else if (dGagal > 0 || kosongMic > 0) {
                warnai(tvSehat[2], "Mic: ada gangguan (gagal kirim ${dGagal}×, mixer kekurangan ${kosongMic}×)", cWarn)
            } else {
                warnai(tvSehat[2], "Mic: lancar (${aliranMic} blok/dtk)", cOk)
            }
            snapMicBlok = blok
            snapMicNol = nol
            snapMicGagal = gagal
        } else {
            val aliranMic = perDetik(d(9))
            val kosongMic = d(2)
            if (aliranMic < 160) {
                warnai(tvSehat[2], "Mic (proses Shizuku): TERSENDAT (${aliranMic} blok/dtk)", cWarn)
            } else if (d(9) > 0 && d(10) * 100L >= d(9) * 95L) {
                warnai(tvSehat[2], "Mic (proses Shizuku): senyap total · biasanya dibisukan sistem", cBad)
            } else if (kosongMic > 0) {
                warnai(tvSehat[2], "Mic (proses Shizuku): mixer kekurangan ${kosongMic}×", cWarn)
            } else {
                warnai(tvSehat[2], "Mic (proses Shizuku): lancar", cOk)
            }
        }

        // --- Hasil olahan yang disiarkan + monitor
        val under = d(0)
        val virtualDrop = d(12)
        val monitorDrop = d(11)
        if (under > 0 || virtualDrop > 0) {
            warnai(tvSehat[3], "Hasil siaran: GANGGUAN (underrun ${under}×, virtual dibuang ${virtualDrop}×)", cBad)
        } else if (monitorDrop > 0) {
            warnai(tvSehat[3], "Hasil siaran lancar · monitor membuang ${monitorDrop}× (headset lambat)", cWarn)
        } else {
            warnai(tvSehat[3], "Hasil siaran & monitor: lancar", cOk)
        }

        // --- Tunda (perkiraan dari isi antrean)
        val trackMs = if (st[6] > 0) st[6] * 1000 / SR else 0
        val qInt = st[17]
        val qMic = st[18]
        val qRet = st[19]
        val qMon = st[20]
        val qVir = st[21]
        val monBufMs = st[22]
        // Jalur mic: tunggu 1 blok rekam + antrean mic + ~1 blok mixer + antrean tujuan + buffer track.
        val keSiaran = qMic + 2 * BLOK_MS + qVir + trackMs
        val keMonitor = qMic + 2 * BLOK_MS + qMon + monBufMs
        val warnaTunda = if (keMonitor <= 40) cOk else if (keMonitor <= 80) cWarn else cBad
        val warnaSiaran = if (keSiaran <= 40) cOk else if (keSiaran <= 80) cWarn else cBad
        warnai(
            tvSehat[4],
            "Tunda mic ≈ ke siaran ${keSiaran} ms · ke monitor ${keMonitor} ms\n" +
                "(antre mic ${qMic} · monitor ${qMon} · virtual ${qVir} · track ${trackMs} ms · buffer monitor ${monBufMs} ms; perkiraan, belum termasuk perangkat keras)",
            if (warnaTunda == cBad || warnaSiaran == cBad) cBad
            else if (warnaTunda == cWarn || warnaSiaran == cWarn) cWarn else cOk
        )
        warnai(tvTunda, "Tunda mic → headset ≈ ${keMonitor} ms", warnaTunda)

        snapSt = st.copyOf()
        snapT = now
    }

    // ------------------------------------------------------------ perintah

    private fun bangunCfg(): Boolean {
        val m = opsi.getOrNull(spMic.selectedItemPosition)
        if (m == null) {
            say("Pilihan belum siap.")
            return false
        }
        var uid = -1
        val pkg = appOpsi.getOrNull(spApp.selectedItemPosition)?.second
        if (pkg != null) {
            uid = try {
                packageManager.getApplicationInfo(pkg, 0).uid
            } catch (e: Throwable) {
                say("Aplikasi siaran tidak ditemukan: $pkg")
                return false
            }
        }
        cfg = intArrayOf(
            m.second, sbInt.progress, sbMic.progress, uid,
            if (cbLim.isChecked) 1 else 0,
            if (cbMic.isChecked) 1 else 0,
            if (cbAll.isChecked) 1 else 0,
            spCap.selectedItemPosition,
            spMicSrc.selectedItemPosition,
            monOpsi.getOrNull(spMon.selectedItemPosition)?.second ?: 0,
            sbMon.progress,
            applicationInfo.uid,
            sbRet.progress,
            if (cbJaga.isChecked) 1 else 0,
            if (cbPemicu.isChecked) 1 else 0,
            sbAdv.progress,
            if (cbAdv.isChecked) 1 else 0,
            spAdvMode.selectedItemPosition
        )
        Bersama.simpanCfg(this, cfg)
        return true
    }

    private fun mulai() {
        if (!bangunCfg()) return
        val c = cfg
        if (c[5] != 0 && c[8] == 0 &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 200)
            say("Izinkan mikrofon untuk DBX PoC, lalu tekan Mulai lagi.")
            return
        }
        minta(2)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 200) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                say("Izin mikrofon diberikan. Tekan Mulai lagi.")
            } else {
                say("Izin mikrofon ditolak. Tanpa izin ini mic tidak bisa dipakai.")
            }
        }
    }

    private fun tesMic() {
        if (bangunCfg()) minta(7)
    }

    /** Ubah volume / limiter saat mix berjalan (tanpa menimpa teks status). */
    private fun kirimDspLive() { val b = remote ?: return; pollExec.execute { val d = Parcel.obtain(); val r = Parcel.obtain(); try { for (v in eq1Vals) d.writeFloat(v); for (v in eq2Vals) d.writeFloat(v); d.writeInt(sbLoud.progress); d.writeInt(sbClar.progress); d.writeInt(sbWide.progress); d.writeInt(spVerb.selectedItemPosition); d.writeInt(sbRevMix.progress); d.writeInt(sbRevDec.progress); b.transact(10, d, r, 0) } catch (_: Throwable) {} finally { d.recycle(); r.recycle() } } }
    private fun kirimLive() {
        val b = remote ?: return
        val vi = sbInt.progress
        val vm = sbMic.progress
        val lim = if (cbLim.isChecked) 1 else 0
        val vmon = sbMon.progress
        val vret = sbRet.progress
        pollExec.execute {
            val d = Parcel.obtain()
            val r = Parcel.obtain()
            try {
                d.writeInt(vi)
                d.writeInt(vm)
                d.writeInt(lim)
                d.writeInt(vmon)
                d.writeInt(vret)
                d.writeInt(sbAdv.progress)
                d.writeInt(if (cbAdv.isChecked) 1 else 0)
                b.transact(4, d, r, 0)
            } catch (e: Throwable) {
                // abaikan: service mungkin belum jalan
            } finally {
                d.recycle()
                r.recycle()
            }
        }
    }

    private fun minta(code: Int) {
        if (!Shizuku.pingBinder()) {
            say("Shizuku belum berjalan. Jalankan backend Root Magisk di aplikasi Shizuku, lalu sambungkan lagi.")
            return
        }
        pending = code
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            say("Meminta izin Shizuku...")
            Shizuku.requestPermission(reqCode)
            return
        }
        if (remote != null) {
            val p = pending
            pending = null
            if (p != null) panggil(p)
        } else {
            bind()
        }
    }

    private fun panggil(code: Int) {
        val b = remote ?: return
        say("Menjalankan...")
        val c = cfg
        cmdExec.execute {
            val d = Parcel.obtain()
            val r = Parcel.obtain()
            try {
                if (code == 2) for (v in c) d.writeInt(v)
                if (code == 7) d.writeInt(c[0])
                if (code == 9) d.writeInt(if (pinkReq) 1 else 0)
                if (code == 3) pinkReq = false
                b.transact(code, d, r, 0)
                r.readException()
                val hasil = r.readString() ?: "(kosong)"
                say(hasil)
                if (code == 2 && hasil.contains("MASTER stereo berjalan")) { kirimDspLive(); if (pinkReq) panggil(9) }
                if (code == 2 && c[5] != 0 && c[8] == 0 && hasil.contains("MASTER stereo berjalan")) {
                    MicService.target = b
                    MicService.info = ""
                    val i = Intent(this, MicService::class.java).putExtra(MicService.EXTRA_DEVICE, c[0])
                    micActive = true
                    runOnUiThread { startForegroundService(i) }
                }
                if (code == 3) stopMicService()
            } catch (e: Throwable) {
                say("Error transact: $e")
            } finally {
                d.recycle()
                r.recycle()
            }
        }
    }

    private fun bind() {
        if (binding) return
        binding = true
        say("Menyambung ke service privileged (UID 0 melalui Magisk Root)...")
        // Backend Shizuku hanya sebagai jembatan IPC; proses service harus UID 0 dari Magisk Root.
        val args = Shizuku.UserServiceArgs(
            ComponentName(packageName, ProbeService::class.java.name)
        )
            .daemon(true)
            .processNameSuffix("probe")
            .debuggable(false)
            .version(kodeVersi())
        try {
            Shizuku.bindUserService(args, conn)
        } catch (e: Throwable) {
            binding = false
            say("Gagal bind: $e")
        }
    }
}
