package com.maker.sankalp

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** FULL edition: Device admin + Accessibility guard are available. */
object Edition {
    const val FULL = true
    const val NAME = "Full"

    fun adminActive(c: Context): Boolean {
        val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(c, AdminReceiver::class.java))
    }

    fun adminIntent(c: Context): Intent? {
        val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(c, AdminReceiver::class.java))
        i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Sankalp ko uninstall hone se bachane ke liye.")
        return i
    }

    fun guardEnabled(c: Context): Boolean {
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return s.contains(c.packageName + "/")
    }
}
