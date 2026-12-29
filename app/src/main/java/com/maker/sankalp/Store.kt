package com.maker.sankalp

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.UUID

object Store {
    const val DAY = 24L * 60L * 60L * 1000L

    class Kw(val word: String, val removeAt: Long)
    class Goal(val text: String, var done: Boolean, val cat: String = "")
    class Relapse(val ts: Long, val days: Int, val note: String)

    private fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("sankalp", Context.MODE_PRIVATE)

    // ---------- custom keywords (adding is instant, removing waits 24h) ----------

    fun keywords(c: Context): List<Kw> = loadKw(c, "kw")

    private fun loadKw(c: Context, key: String): List<Kw> {
        val now = System.currentTimeMillis()
        val arr = try { JSONArray(p(c).getString(key, "[]")) } catch (e: Exception) { JSONArray() }
        val keep = JSONArray()
        val out = ArrayList<Kw>()
        var dirty = false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val r = o.optLong("r", 0L)
            if (r != 0L && now >= r) {
                dirty = true
                continue
            }
            keep.put(o)
            out.add(Kw(o.optString("w"), r))
        }
        if (dirty) p(c).edit().putString(key, keep.toString()).apply()
        return out
    }

    private fun saveKw(c: Context, list: List<Kw>, key: String = "kw") {
        val arr = JSONArray()
        for (k in list) arr.put(JSONObject().put("w", k.word).put("r", k.removeAt))
        p(c).edit().putString(key, arr.toString()).apply()
    }

    // ---------- custom websites (domains) ----------

    fun sites(c: Context): List<Kw> = loadKw(c, "sites")

    fun customSites(c: Context): List<String> =
        try { sites(c).map { it.word }.filter { it.isNotEmpty() } } catch (e: Exception) { emptyList() }

    fun addSite(c: Context, raw: String): Boolean {
        val w = Blocklist.normalizeSite(raw)
        if (w.isEmpty()) return false
        val list = sites(c).toMutableList()
        val idx = list.indexOfFirst { it.word == w }
        if (idx >= 0) list[idx] = Kw(w, 0L) else list.add(Kw(w, 0L))
        saveKw(c, list, "sites")
        return true
    }

    fun requestRemoveSite(c: Context, w: String) {
        val at = System.currentTimeMillis() + removeDelay(c)
        saveKw(c, sites(c).map { if (it.word == w && it.removeAt == 0L) Kw(w, at) else it }, "sites")
    }

    fun cancelRemoveSite(c: Context, w: String) {
        saveKw(c, sites(c).map { if (it.word == w) Kw(w, 0L) else it }, "sites")
    }

    // ---------- words blocked only inside Instagram ----------

    private fun igLoad(c: Context): List<Kw> {
        if (!p(c).contains("igw")) {
            val seed = listOf("model", "models", "modeling", "modelling").map { Kw(it, 0L) }
            saveKw(c, seed, "igw")
        }
        return loadKw(c, "igw")
    }

    fun igItems(c: Context): List<Kw> = igLoad(c)

    fun igWords(c: Context): List<String> = igLoad(c).map { it.word }.filter { it.isNotEmpty() }

    fun addIgWord(c: Context, raw: String): Boolean {
        val w = Blocklist.normalize(raw)
        if (w.isEmpty()) return false
        val list = igLoad(c).toMutableList()
        val idx = list.indexOfFirst { it.word == w }
        if (idx >= 0) list[idx] = Kw(w, 0L) else list.add(Kw(w, 0L))
        saveKw(c, list, "igw")
        return true
    }

    fun requestRemoveIg(c: Context, w: String) {
        val at = System.currentTimeMillis() + removeDelay(c)
        saveKw(c, igLoad(c).map { if (it.word == w && it.removeAt == 0L) Kw(w, at) else it }, "igw")
    }

    fun cancelRemoveIg(c: Context, w: String) {
        saveKw(c, igLoad(c).map { if (it.word == w) Kw(w, 0L) else it }, "igw")
    }

    // ---------- keyboard size ----------

    fun keyH(c: Context): Int = p(c).getInt("kh", 52)
    fun setKeyH(c: Context, v: Int) { p(c).edit().putInt("kh", v).apply() }

    fun customWords(c: Context): List<String> =
        try { keywords(c).map { it.word }.filter { it.isNotEmpty() } } catch (e: Exception) { emptyList() }

    fun addKeyword(c: Context, raw: String): Boolean {
        val w = Blocklist.normalize(raw)
        if (w.isEmpty()) return false
        val list = keywords(c).toMutableList()
        val idx = list.indexOfFirst { it.word == w }
        if (idx >= 0) list[idx] = Kw(w, 0L) else list.add(Kw(w, 0L))
        saveKw(c, list)
        return true
    }

    fun requestRemove(c: Context, w: String) {
        val at = System.currentTimeMillis() + removeDelay(c)
        saveKw(c, keywords(c).map { if (it.word == w && it.removeAt == 0L) Kw(w, at) else it })
    }

    fun cancelRemove(c: Context, w: String) {
        saveKw(c, keywords(c).map { if (it.word == w) Kw(w, 0L) else it })
    }

    // ---------- goals ----------

    fun goals(c: Context): MutableList<Goal> {
        val out = ArrayList<Goal>()
        val arr = try { JSONArray(p(c).getString("goals", "[]")) } catch (e: Exception) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Goal(o.optString("t"), o.optBoolean("d"), o.optString("c")))
        }
        return out
    }

    fun saveGoals(c: Context, list: List<Goal>) {
        val arr = JSONArray()
        for (g in list) arr.put(JSONObject().put("t", g.text).put("d", g.done).put("c", g.cat))
        p(c).edit().putString("goals", arr.toString()).apply()
    }

    // ---------- why ----------

    fun why(c: Context): String = p(c).getString("why", "") ?: ""
    fun setWhy(c: Context, s: String) { p(c).edit().putString("why", s).apply() }

    // ---------- streak / relapse ----------

    fun streakStart(c: Context): Long {
        var v = p(c).getLong("ss", 0L)
        if (v == 0L) {
            v = System.currentTimeMillis()
            p(c).edit().putLong("ss", v).apply()
        }
        return v
    }

    fun streakDays(c: Context): Int = ((System.currentTimeMillis() - streakStart(c)) / DAY).toInt()

    fun bestDays(c: Context): Int = maxOf(p(c).getInt("best", 0), streakDays(c))

    fun relapses(c: Context): List<Relapse> {
        val out = ArrayList<Relapse>()
        val arr = try { JSONArray(p(c).getString("rel", "[]")) } catch (e: Exception) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Relapse(o.optLong("t"), o.optInt("d"), o.optString("n")))
        }
        return out
    }

    fun relapse(c: Context, note: String) {
        val d = streakDays(c)
        val best = maxOf(p(c).getInt("best", 0), d)
        val list = ArrayList<Relapse>()
        list.add(Relapse(System.currentTimeMillis(), d, note))
        list.addAll(relapses(c))
        val arr = JSONArray()
        for (r in list.take(50)) arr.put(JSONObject().put("t", r.ts).put("d", r.days).put("n", r.note))
        p(c).edit()
            .putInt("best", best)
            .putLong("ss", System.currentTimeMillis())
            .putString("rel", arr.toString())
            .apply()
    }

    // ---------- counters / settings ----------

    fun blocked(c: Context): Int = p(c).getInt("blocked", 0)
    fun incBlocked(c: Context) { p(c).edit().putInt("blocked", blocked(c) + 1).apply() }

    fun wins(c: Context): Int = p(c).getInt("wins", 0)
    fun incWins(c: Context) { p(c).edit().putInt("wins", wins(c) + 1).apply() }

    fun checkSend(c: Context): Boolean = p(c).getBoolean("cs", false)
    fun setCheckSend(c: Context, v: Boolean) { p(c).edit().putBoolean("cs", v).apply() }

    // ---------- device mode / level ----------

    /** "" = not chosen yet, "main" or "spare" */
    fun mode(c: Context): String = p(c).getString("mode", "") ?: ""
    fun setMode(c: Context, m: String) { p(c).edit().putString("mode", m).apply() }

    fun level(c: Context): Int {
        val at = p(c).getLong("dg_at", 0L)
        if (at != 0L && System.currentTimeMillis() >= at) {
            p(c).edit().putInt("level", p(c).getInt("dg_to", 1)).putLong("dg_at", 0L).apply()
        }
        return p(c).getInt("level", 0)
    }

    fun setLevel(c: Context, l: Int) { p(c).edit().putInt("level", l).putLong("dg_at", 0L).apply() }

    fun requestDowngrade(c: Context, to: Int, days: Int) {
        p(c).edit().putInt("dg_to", to).putLong("dg_at", System.currentTimeMillis() + days * DAY).apply()
    }

    fun downgradeAt(c: Context): Long { level(c); return p(c).getLong("dg_at", 0L) }
    fun downgradeTo(c: Context): Int = p(c).getInt("dg_to", 1)
    fun cancelDowngrade(c: Context) { p(c).edit().putLong("dg_at", 0L).apply() }

    fun removeDelay(c: Context): Long {
        val hrs = if (mode(c) == "spare") 72 else (Levels.get(level(c))?.removeHours ?: 24)
        return hrs * 3600000L
    }

    // ---------- habits (atomic habits structure) ----------

    class Habit(
        val id: Long,
        val name: String,
        val identity: String,
        val cue: String,
        val small: String,
        val reward: String,
        val done: MutableSet<String>
    )

    private fun dayKey(cal: Calendar): String =
        String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    fun todayKey(): String = dayKey(Calendar.getInstance())

    fun habits(c: Context): MutableList<Habit> {
        val out = ArrayList<Habit>()
        val arr = try { JSONArray(p(c).getString("habits", "[]")) } catch (e: Exception) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = HashSet<String>()
            val da = o.optJSONArray("d")
            if (da != null) for (j in 0 until da.length()) d.add(da.optString(j))
            out.add(Habit(o.optLong("i"), o.optString("n"), o.optString("y"), o.optString("c"), o.optString("s"), o.optString("r"), d))
        }
        return out
    }

    fun saveHabits(c: Context, list: List<Habit>) {
        val arr = JSONArray()
        for (hb in list) {
            val da = JSONArray()
            for (d in hb.done.sorted().takeLast(400)) da.put(d)
            arr.put(
                JSONObject().put("i", hb.id).put("n", hb.name).put("y", hb.identity)
                    .put("c", hb.cue).put("s", hb.small).put("r", hb.reward).put("d", da)
            )
        }
        p(c).edit().putString("habits", arr.toString()).apply()
    }

    fun habitStreak(hb: Habit): Int {
        val cal = Calendar.getInstance()
        if (!hb.done.contains(dayKey(cal))) cal.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (hb.done.contains(dayKey(cal))) {
            n++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return n
    }

    fun pendingHabits(c: Context): List<String> {
        val t = todayKey()
        return habits(c).filter { !it.done.contains(t) }.map { it.name }
    }

    // ---------- journal ----------

    class Entry(val date: String, val morning: String, val evening: String)

    private fun journalObj(c: Context): JSONObject =
        try { JSONObject(p(c).getString("jr", "{}")) } catch (e: Exception) { JSONObject() }

    fun entry(c: Context, date: String): Entry {
        val o = journalObj(c).optJSONObject(date)
        return Entry(date, o?.optString("m") ?: "", o?.optString("e") ?: "")
    }

    fun saveEntry(c: Context, date: String, morning: String, evening: String) {
        val all = journalObj(c)
        all.put(date, JSONObject().put("m", morning).put("e", evening))
        val keys = ArrayList<String>()
        val ks = all.keys()
        while (ks.hasNext()) keys.add(ks.next())
        keys.sort()
        while (keys.size > 400) all.remove(keys.removeAt(0))
        p(c).edit().putString("jr", all.toString()).apply()
    }

    fun entries(c: Context, n: Int): List<Entry> {
        val all = journalObj(c)
        val keys = ArrayList<String>()
        val ks = all.keys()
        while (ks.hasNext()) keys.add(ks.next())
        keys.sortDescending()
        return keys.take(n).map { entry(c, it) }
    }

    fun lastAchievement(c: Context): String {
        for (e in entries(c, 30)) {
            if (e.evening.isNotBlank()) {
                val t = e.evening.trim().replace("\n", " ")
                return if (t.length > 90) t.substring(0, 90) + "..." else t
            }
        }
        return ""
    }

    fun needMorning(c: Context): Boolean {
        if (mode(c) != "main") return false
        val l = Levels.get(level(c)) ?: return false
        return l.morning && entry(c, todayKey()).morning.isBlank()
    }

    fun needEvening(c: Context): Boolean {
        if (mode(c) != "main") return false
        val l = Levels.get(level(c)) ?: return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return l.evening && hour >= 18 && entry(c, todayKey()).evening.isBlank()
    }

    // ---------- repeated blocked searches (urge detection) ----------

    /** Records a block and returns how many blocks happened in the last 60 minutes. */
    fun recordBlock(c: Context): Int {
        val now = System.currentTimeMillis()
        val arr = try { JSONArray(p(c).getString("bl", "[]")) } catch (e: Exception) { JSONArray() }
        val keep = ArrayList<Long>()
        for (i in 0 until arr.length()) {
            val t = arr.optLong(i)
            if (now - t < 60L * 60L * 1000L) keep.add(t)
        }
        keep.add(now)
        val out = JSONArray()
        for (t in keep.takeLast(30)) out.put(t)
        p(c).edit().putString("bl", out.toString()).apply()
        return keep.size
    }

    // ---------- spare mode: partner password, hidden icon ----------

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun hasPass(c: Context): Boolean = (p(c).getString("ph", "") ?: "").isNotEmpty()
    fun passLen(c: Context): Int = p(c).getInt("pl", 0)

    fun setPass(c: Context, pw: String) {
        val salt = UUID.randomUUID().toString()
        p(c).edit().putString("ps", salt).putString("ph", sha(salt + pw)).putInt("pl", pw.length).apply()
    }

    fun checkPass(c: Context, pw: String): Boolean {
        val salt = p(c).getString("ps", "") ?: ""
        val hash = p(c).getString("ph", "") ?: ""
        return hash.isNotEmpty() && sha(salt + pw) == hash
    }

    fun clearPass(c: Context) { p(c).edit().remove("ps").remove("ph").remove("pl").apply() }

    fun unlock(c: Context) { p(c).edit().putLong("unl", System.currentTimeMillis() + 10L * 60L * 1000L).apply() }
    fun isUnlocked(c: Context): Boolean = System.currentTimeMillis() < p(c).getLong("unl", 0L)

    fun hidden(c: Context): Boolean = p(c).getBoolean("hid", false)
    fun setHidden(c: Context, v: Boolean) { p(c).edit().putBoolean("hid", v).apply() }

    fun setIcon(c: Context, visible: Boolean) {
        val cn = ComponentName(c.packageName, "com.maker.sankalp.LauncherAlias")
        c.packageManager.setComponentEnabledSetting(
            cn,
            if (visible) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    // ---------- usage alerts ----------

    fun usageEnabled(c: Context): Boolean = p(c).getBoolean("ue", true)
    fun setUsageEnabled(c: Context, v: Boolean) { p(c).edit().putBoolean("ue", v).apply() }
    fun usageLimit(c: Context): Int = p(c).getInt("ul", 30)
    fun setUsageLimit(c: Context, v: Int) { p(c).edit().putInt("ul", v).apply() }
    fun usageNotified(c: Context, day: String, pkg: String): Int = p(c).getInt("un:$day:$pkg", 0)
    fun setUsageNotified(c: Context, day: String, pkg: String, v: Int) { p(c).edit().putInt("un:$day:$pkg", v).apply() }
    fun lastCheck(c: Context): Long = p(c).getLong("lc", 0L)
    fun setLastCheck(c: Context, v: Long) { p(c).edit().putLong("lc", v).apply() }

    // ---------- protection (website blocker, uninstall guard) ----------

    fun vpnWanted(c: Context): Boolean = p(c).getBoolean("vpnw", false)
    fun setVpnWanted(c: Context, v: Boolean) { p(c).edit().putBoolean("vpnw", v).apply() }

    fun siteBlocked(c: Context): Int = p(c).getInt("sblk", 0)
    fun incSiteBlocked(c: Context) { p(c).edit().putInt("sblk", siteBlocked(c) + 1).apply() }

    fun armed(c: Context): Boolean = p(c).getBoolean("armed", false)
    fun setArmed(c: Context, v: Boolean) { p(c).edit().putBoolean("armed", v).apply() }

    fun offAt(c: Context): Long = p(c).getLong("offat", 0L)
    fun requestOff(c: Context, delayMs: Long) {
        p(c).edit().putLong("offat", System.currentTimeMillis() + delayMs).apply()
    }
    fun cancelOff(c: Context) { p(c).edit().putLong("offat", 0L).apply() }

    const val WINDOW = 30L * 60L * 1000L

    /** The 30-minute window in which protection may be switched off, after the wait is over. */
    fun guardOpen(c: Context): Boolean {
        val a = offAt(c)
        if (a == 0L) return false
        val now = System.currentTimeMillis()
        if (now < a) return false
        if (now >= a + WINDOW) {
            cancelOff(c)
            return false
        }
        return true
    }

    // ---------- Private DNS (website blocking) ----------

    fun dnsHost(c: Context): String = p(c).getString("dnsh", "family-dns.cloudflare.com") ?: "family-dns.cloudflare.com"
    fun setDnsHost(c: Context, v: String) { p(c).edit().putString("dnsh", v).apply() }
    fun dnsWanted(c: Context): Boolean = p(c).getBoolean("dnsw", false)
    fun setDnsWanted(c: Context, v: Boolean) { p(c).edit().putBoolean("dnsw", v).apply() }
}
