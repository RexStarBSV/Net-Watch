package io.github.rexstarbsv.netwatch

import android.content.Context

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("netwatch", Context.MODE_PRIVATE)
    fun watching(c: Context) = p(c).getBoolean("watching", true)
    fun setWatching(c: Context, v: Boolean) = p(c).edit().putBoolean("watching", v).apply()
    fun graceSec(c: Context) = p(c).getInt("grace", 10)
    fun setGraceSec(c: Context, v: Int) = p(c).edit().putInt("grace", v).apply()
    fun onBoot(c: Context) = p(c).getBoolean("boot", true)
    fun setOnBoot(c: Context, v: Boolean) = p(c).edit().putBoolean("boot", v).apply()
    /** The optional connection test: the only thing in Net Watch that uses the network. Off unless switched on. */
    fun test(c: Context) = p(c).getBoolean("test", false)
    fun setTest(c: Context, v: Boolean) = p(c).edit().putBoolean("test", v).apply()
    fun testEverySec(c: Context) = p(c).getInt("test_every", TestJudge.DEFAULT_SEC)
    fun setTestEverySec(c: Context, v: Int) = p(c).edit().putInt("test_every", v).apply()
    fun testAddress(c: Context): String = p(c).getString("test_address", TestAddress.DEFAULT) ?: TestAddress.DEFAULT
    fun setTestAddress(c: Context, v: String) = p(c).edit().putString("test_address", v).apply()
    /** Whether the current addresses have ever answered. */
    fun testProven(c: Context) = p(c).getString("test_proven", null) == testAddress(c)
    fun setTestProven(c: Context, address: String) = p(c).edit().putString("test_proven", address).apply()
    fun logFirst(c: Context) = p(c).getBoolean("log_first", false)
    fun setLogFirst(c: Context, v: Boolean) = p(c).edit().putBoolean("log_first", v).apply()
}

object AutoPrefs {
    private fun p(c: Context) = c.getSharedPreferences("netwatch", Context.MODE_PRIVATE)
    fun auto(c: Context) = p(c).getBoolean("auto", false)
    fun setAuto(c: Context, v: Boolean) = p(c).edit().putBoolean("auto", v).apply()

    fun method(c: Context): String = p(c).getString("method", FixMethod.DEFAULT) ?: FixMethod.DEFAULT
    fun setMethod(c: Context, v: String) = p(c).edit().putString("method", v).apply()
    fun holdSec(c: Context) = p(c).getInt("hold", 3)
    fun setHoldSec(c: Context, v: Int) = p(c).edit().putInt("hold", v).apply()

    /** Start of an outage that was alerted but not yet seen to end; survives the service stopping. */
    fun openOutage(c: Context): Long? = if (p(c).contains("open_outage")) p(c).getLong("open_outage", 0) else null
    fun setOpenOutage(c: Context, v: Long?) { val e = p(c).edit(); if (v == null) e.remove("open_outage") else e.putLong("open_outage", v); e.commit() }

    fun loadHistory(c: Context): FixHistory {
        val runs = (p(c).getString("runs", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toMutableList()
        return FixHistory(runs, p(c).getInt("failures", 0))
    }
    /** Synchronous: a kill right after a run must not lose the back-off. */
    fun saveHistory(c: Context, h: FixHistory) {
        p(c).edit().putString("runs", h.runs.joinToString(",")).putInt("failures", h.failures).commit()
    }
}
