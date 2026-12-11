package com.voiceludo.app.audio

// ============================================================================
// Pakistan mein aam phones (Xiaomi / Redmi, Vivo, Oppo, Realme, Infinix, Tecno) "battery saver" ke naam par background
// app ka NET aur MIC band kar dete hain — chahe app ki notification chal rahi ho. Nateeja: app peeche gayi aur awaz
// jana band, ya kuch minute baad room ka connection mar gaya. Is app ko "battery optimization" se bahar rakhna wahi
// tareeqa hai jo WhatsApp / call apps karti hain. Room mein ek dafa poochte hain (phir 7 din baad, agar abhi bhi band ho).
// ============================================================================

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

object BatteryHelper {
    private const val PREF = "voice_prefs"
    private const val KEY = "battery_asked_at"

    fun isRestricted(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23) return false
        return try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(ctx.packageName).not()
        } catch (_: Exception) { false }
    }

    fun shouldAsk(ctx: Context): Boolean {
        if (!isRestricted(ctx)) return false
        val last = try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(KEY, 0L) } catch (_: Exception) { 0L }
        return System.currentTimeMillis() - last > 7L * 24 * 3600 * 1000
    }

    fun markAsked(ctx: Context) {
        try { ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putLong(KEY, System.currentTimeMillis()).apply() } catch (_: Exception) {}
    }

    // Seedha Android ka "Allow / Deny" dialog; na khule to battery settings ki list
    fun request(ctx: Context) {
        markAsked(ctx)
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) { }
        }
    }
}
