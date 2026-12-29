package com.maker.sankalp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/** Website blocking through Android's Private DNS (DNS-over-TLS). No VPN, no INTERNET permission. */
object PrivateDns {

    val PRESETS = listOf(
        "Cloudflare Family" to "family-dns.cloudflare.com",
        "CleanBrowsing Adult Filter" to "adult-filter-dns.cleanbrowsing.org"
    )

    const val ADB_CMD = "pm grant com.maker.sankalp android.permission.WRITE_SECURE_SETTINGS"

    private val HOST = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

    /** Returns a clean hostname, or "" if the text is not a valid hostname. */
    fun clean(raw: String): String {
        var s = raw.trim().lowercase()
        s = s.removePrefix("https://").removePrefix("http://").substringBefore('/').trim('.')
        return if (HOST.matches(s)) s else ""
    }

    fun mode(c: Context): String =
        try { Settings.Global.getString(c.contentResolver, "private_dns_mode") ?: "" } catch (e: Exception) { "" }

    fun host(c: Context): String =
        try { Settings.Global.getString(c.contentResolver, "private_dns_specifier") ?: "" } catch (e: Exception) { "" }

    fun isActive(c: Context, wanted: String): Boolean =
        mode(c) == "hostname" && host(c).equals(wanted, ignoreCase = true)

    fun describe(c: Context): String {
        val m = mode(c)
        return when (m) {
            "hostname" -> "Provider hostname: " + host(c)
            "opportunistic" -> "Automatic"
            "off" -> "Off"
            else -> "pata nahi (" + m + ")"
        }
    }

    fun canWrite(c: Context): Boolean =
        c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    /** Only works after the one-time adb grant (full edition). */
    fun apply(c: Context, wanted: String): Boolean {
        if (!canWrite(c)) return false
        return try {
            Settings.Global.putString(c.contentResolver, "private_dns_specifier", wanted)
            Settings.Global.putString(c.contentResolver, "private_dns_mode", "hostname")
            true
        } catch (e: Exception) {
            false
        }
    }

    fun copy(c: Context, label: String, text: String) {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
