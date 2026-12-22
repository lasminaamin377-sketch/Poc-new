/*
 * Copyright (c) 2026 Banjarmadu. All rights reserved.
 */

package com.dbx.poc

import android.content.Context

/** Keadaan yang dipakai bersama oleh layar utama dan jendela pengaktif (satu proses aplikasi). */
object Bersama {
    @Volatile var micAktif: Boolean = false
    @Volatile var cfg: IntArray? = null

    fun simpanCfg(ctx: Context, c: IntArray) {
        cfg = c
        ctx.getSharedPreferences("dbx", Context.MODE_PRIVATE)
            .edit().putString("cfgLast", c.joinToString(",")).apply()
    }

    /** Pengaturan terakhir saat MULAI; bila proses sempat dimatikan, dibaca dari penyimpanan. */
    fun ambilCfg(ctx: Context): IntArray? {
        cfg?.let { return it }
        val s = ctx.getSharedPreferences("dbx", Context.MODE_PRIVATE).getString("cfgLast", null) ?: return null
        return runCatching { s.split(",").map { it.trim().toInt() }.toIntArray() }.getOrNull()
    }
}
