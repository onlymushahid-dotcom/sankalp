package com.maker.sankalp

import android.accessibilityservice.AccessibilityService
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * While protection is "armed" (and the wait-window is not open) this service
 * 1) sends the user HOME from Settings / installer screens that show Sankalp together with
 *    uninstall, force-stop, deactivate, accessibility or VPN-disconnect controls, and
 * 2) sends the user HOME from browsers / social / video apps when Sankalp is not the default keyboard.
 */
class GuardService : AccessibilityService() {

    private val SETTINGS_PKGS = setOf(
        "com.android.settings", "com.miui.securitycenter", "com.google.android.packageinstaller",
        "com.android.packageinstaller", "com.miui.packageinstaller", "com.samsung.android.packageinstaller"
    )

    private val DANGER = listOf(
        "uninstall", "force stop", "deactivate", "clear data", "clear storage", "disconnect", "forget",
        "accessibility", "अनइंस्टॉल", "निष्क्रिय", "फ़ोर्स स्टॉप", "सुलभता", "एक्सेसिबिलिटी"
    )

    private var lastAct = 0L

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null) return
        val pkg = e.packageName?.toString() ?: return
        try {
            if (!Store.armed(this) || Store.guardOpen(this)) return
            val now = System.currentTimeMillis()
            if (now - lastAct < 1500L) return
            if (SETTINGS_PKGS.contains(pkg)) {
                val txt = screenText()
                if (txt.contains("sankalp") && DANGER.any { txt.contains(it) }) {
                    punish("Sankalp protection ON hai. Band karne ki request app mein karo.")
                } else if (txt.contains("private dns") && txt.contains("hostname")) {
                    punish("Private DNS badalna band hai. Pehle app mein protection OFF ka wait poora karo.")
                }
            } else if (Usage.APPS.containsKey(pkg)) {
                if (!defaultIsOurs()) punish("Pehle Sankalp keyboard default karo.")
            }
        } catch (ex: Exception) { }
    }

    override fun onInterrupt() { }

    private fun punish(msg: String) {
        lastAct = System.currentTimeMillis()
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    private fun defaultIsOurs(): Boolean {
        val cur = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        return cur.startsWith("$packageName/")
    }

    private fun screenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        collect(root, sb, 0)
        return sb.toString().lowercase()
    }

    private fun collect(n: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (n == null || depth > 25 || sb.length > 6000) return
        val t = n.text
        if (t != null) sb.append(t).append(' ')
        val c = n.contentDescription
        if (c != null) sb.append(c).append(' ')
        for (i in 0 until n.childCount) collect(n.getChild(i), sb, depth + 1)
    }
}
