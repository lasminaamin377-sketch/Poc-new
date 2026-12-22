/*
 * Copyright (c) 2026 Banjarmadu. All rights reserved.
 */

package com.dbx.poc

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Jendela kecil "jangkar". Saat DBX tampil di layar, sistem tidak membisukan mic dan internal.
 * Dibuka otomatis oleh penjaga di service root (jendela mengambang) ketika mic mati/dibisukan,
 * lalu mengaktifkan ulang kedua input dengan cara yang sama seperti STOP lalu MULAI.
 * Biarkan jendela ini tetap tampil selama siaran.
 */
class PopupActivity : Activity() {

    private lateinit var tvMic: TextView
    private lateinit var tvInfo: TextView
    private val ui = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    @Volatile private var sibuk = false

    private val tick = object : Runnable {
        override fun run() {
            segarkan()
            ui.postDelayed(this, 500)
        }
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundColor(0xFF1B212C.toInt())
        }
        root.addView(TextView(this).apply {
            text = "DBX PoC siaga"
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFFF1F4FA.toInt())
        })
        tvMic = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFC9D1DE.toInt())
        }
        root.addView(tvMic, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        tvInfo = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF8B95A7.toInt())
            text = "Biarkan jendela ini tetap tampil selama siaran."
        }
        root.addView(tvInfo, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "Aktifkan ulang"
            isAllCaps = false
            setOnClickListener { aktifkanUlang() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Button(this).apply {
            text = "Tutup"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
        setContentView(root)
        if (intent?.getBooleanExtra("auto", false) == true) aktifkanUlang()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getBooleanExtra("auto", false) == true) aktifkanUlang()
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }

    override fun onPause() {
        ui.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        exec.shutdown()
        super.onDestroy()
    }

    private fun segarkan() {
        tvMic.text = when {
            !Bersama.micAktif -> "Mic: belum berjalan"
            MicService.dibisukan == 1 -> "Mic: DIBISUKAN sistem"
            else -> "Mic: aktif (${MicService.blok} blok)"
        }
    }

    private fun transact(b: IBinder, code: Int, c: IntArray?): String {
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        try {
            if (c != null) for (v in c) d.writeInt(v)
            b.transact(code, d, r, 0)
            r.readException()
            return r.readString() ?: ""
        } finally {
            d.recycle()
            r.recycle()
        }
    }

    /** Sama seperti STOP lalu MULAI di layar utama (yang terbukti membuat siaran menerima mic + internal lagi). */
    private fun aktifkanUlang() {
        if (sibuk) return
        val b = MicService.target
        val c = Bersama.ambilCfg(this)
        if (b == null || !b.pingBinder() || c == null) {
            tvInfo.text = "Belum tersambung ke layanan root. Buka aplikasi DBX PoC lalu tekan MULAI."
            return
        }
        sibuk = true
        tvInfo.text = "Mengaktifkan ulang..."
        exec.execute {
            var hasil: String
            try {
                transact(b, 3, null)
                hasil = transact(b, 2, c)
                if (hasil.contains("MASTER stereo berjalan") && c.size > 8 && c[5] != 0 && c[8] == 0) {
                    MicService.info = ""
                    Bersama.micAktif = true
                    val i = Intent(this, MicService::class.java).putExtra(MicService.EXTRA_DEVICE, c[0])
                    runOnUiThread { startForegroundService(i) }
                }
            } catch (e: Throwable) {
                hasil = "Error: $e"
            } finally {
                sibuk = false
            }
            val ok = hasil.contains("MASTER stereo berjalan")
            runOnUiThread {
                tvInfo.text = if (ok) "Aktif lagi. Biarkan jendela ini tetap tampil." else hasil.take(300)
            }
        }
    }
}
