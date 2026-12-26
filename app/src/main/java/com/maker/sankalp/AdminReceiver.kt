package com.maker.sankalp

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Active device admin: Android will not let the app be uninstalled until admin is deactivated. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Sankalp protection band ho rahi hai. Pehle app mein Protection OFF ka wait poora karo."
}
