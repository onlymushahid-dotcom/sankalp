package com.maker.sankalp

import android.content.Context
import android.content.Intent

/** LITE edition: no Device admin, no Accessibility service (nothing for Play Protect to block). */
object Edition {
    const val FULL = false
    const val NAME = "Lite"

    fun adminActive(c: Context): Boolean = false
    fun adminIntent(c: Context): Intent? = null
    fun guardEnabled(c: Context): Boolean = false
}
