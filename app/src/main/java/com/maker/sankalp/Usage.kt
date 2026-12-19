package com.maker.sankalp

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import java.util.Calendar

class Use(val pkg: String, val name: String, val min: Int)

object Usage {
    val APPS = linkedMapOf(
        "com.instagram.android" to "Instagram",
        "com.facebook.katana" to "Facebook",
        "com.snapchat.android" to "Snapchat",
        "com.twitter.android" to "X (Twitter)",
        "com.reddit.frontpage" to "Reddit",
        "com.pinterest" to "Pinterest",
        "in.mohalla.sharechat" to "ShareChat",
        "com.google.android.youtube" to "YouTube",
        "com.netflix.mediaclient" to "Netflix",
        "in.startv.hotstar" to "Hotstar",
        "com.amazon.avod.thirdpartyclient" to "Prime Video",
        "com.android.chrome" to "Chrome",
        "org.mozilla.firefox" to "Firefox",
        "com.brave.browser" to "Brave",
        "com.microsoft.emmx" to "Edge",
        "com.sec.android.app.sbrowser" to "Samsung Internet",
        "com.mi.globalbrowser" to "Mi Browser"
    )

    fun hasAccess(c: Context): Boolean {
        val ao = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val m = ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName)
        return m == AppOpsManager.MODE_ALLOWED
    }

    fun todayUse(c: Context): List<Use> {
        if (!hasAccess(c)) return emptyList()
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val map = usm.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())
        val out = ArrayList<Use>()
        for ((pkg, name) in APPS) {
            val st = map[pkg] ?: continue
            val min = (st.totalTimeInForeground / 60000L).toInt()
            if (min > 0) out.add(Use(pkg, name, min))
        }
        return out.sortedByDescending { it.min }
    }

    /** Notifies when an app crosses the daily limit (and again at 2x, 3x ...). */
    fun check(c: Context) {
        if (Store.mode(c) != "main" || !Store.usageEnabled(c) || !hasAccess(c)) return
        val limit = Store.usageLimit(c)
        if (limit <= 0) return
        val day = Store.todayKey()
        for (u in todayUse(c)) {
            if (u.min < limit) continue
            val lvl = u.min / limit
            if (lvl > Store.usageNotified(c, day, u.pkg)) {
                Store.setUsageNotified(c, day, u.pkg, lvl)
                notifyUse(c, u)
            }
        }
    }

    private fun notifyUse(c: Context, u: Use) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b: Notification.Builder
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("usage", "Usage alerts", NotificationManager.IMPORTANCE_HIGH))
            b = Notification.Builder(c, "usage")
        } else {
            @Suppress("DEPRECATION")
            b = Notification.Builder(c)
        }
        b.setSmallIcon(android.R.drawable.ic_dialog_alert)
        b.setContentTitle("Aaj ka ho gaya: " + u.name)
        b.setContentText("${u.min} min ho gaye. Ab band karo, kuch healthy karo.")
        b.setAutoCancel(true)
        nm.notify(u.pkg.hashCode(), b.build())
    }

    fun schedule(c: Context) {
        val js = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (js.getPendingJob(4711) != null) return
        val info = JobInfo.Builder(4711, ComponentName(c, UsageJob::class.java))
            .setPeriodic(15L * 60L * 1000L)
            .setPersisted(true)
            .build()
        js.schedule(info)
    }
}

class UsageJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        try {
            Usage.check(applicationContext)
        } catch (e: Exception) { }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
