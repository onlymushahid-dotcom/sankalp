package com.maker.sankalp

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private val T_HOME = 0
    private val T_PLAN = 1
    private val T_JOURNAL = 2
    private val T_SOS = 3
    private val T_BLOCK = 4
    private val T_MODE = 5
    private val LABELS = mapOf(0 to "Home", 1 to "Plan", 2 to "Journal", 3 to "SOS", 4 to "Block", 5 to "Mode")
    private val TABS_MAIN = listOf(0, 1, 2, 3, 4, 5)
    private val TABS_SPARE = listOf(0, 4, 5)

    private lateinit var content: FrameLayout
    private lateinit var navBox: LinearLayout
    private var tab = 0
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Pal.BG
        window.navigationBarColor = Pal.CARD
        tab = intent.getIntExtra("tab", 0)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Pal.BG)

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        navBox = LinearLayout(this)
        navBox.orientation = LinearLayout.HORIZONTAL
        navBox.setBackgroundColor(Pal.CARD)
        root.addView(navBox, LinearLayout.LayoutParams(-1, -2))

        setContentView(root)
        if (Store.mode(this) == "main" && Store.level(this) > 0) Usage.schedule(this)
        ensureDns()
        show(tab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent.getIntExtra("tab", tab))
    }

    override fun onResume() {
        super.onResume()
        if (tab == T_HOME || tab == T_MODE) show(tab)   // refresh setup/protection status after returning from Settings
    }

    override fun onStop() {
        super.onStop()
        // spare device: icon goes back into hiding as soon as the app is left
        if (Store.mode(this) == "spare" && Store.hidden(this)) Store.setIcon(this, false)
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    // ================================================================== routing

    private fun show(i: Int) {
        timer?.cancel()
        timer = null
        content.removeAllViews()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(18), dp(16), dp(28))

        val mode = Store.mode(this)
        var navOn = false
        if (mode == "") {
            chooser(col)
        } else if (mode == "spare" && Store.hasPass(this) && !Store.isUnlocked(this)) {
            lockScreen(col)
        } else if (mode == "main" && Store.level(this) == 0) {
            levelPicker(col)
        } else {
            val tabs = if (mode == "spare") TABS_SPARE else TABS_MAIN
            tab = if (tabs.contains(i)) i else T_HOME
            buildNav(tabs)
            navOn = true
            when (tab) {
                T_HOME -> if (mode == "spare") homeSpare(col) else homeMain(col)
                T_PLAN -> plan(col)
                T_JOURNAL -> journal(col)
                T_SOS -> sos(col)
                T_BLOCK -> block(col)
                else -> if (mode == "spare") modeSpare(col) else modeMain(col)
            }
        }
        navBox.visibility = if (navOn) View.VISIBLE else View.GONE
        val sv = ScrollView(this)
        sv.addView(col)
        content.addView(sv, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildNav(tabs: List<Int>) {
        navBox.removeAllViews()
        for (id in tabs) {
            val t = TextView(this)
            t.text = LABELS[id] ?: ""
            t.gravity = Gravity.CENTER
            t.textSize = 12f
            t.setPadding(0, dp(15), 0, dp(15))
            t.setTextColor(if (id == tab) Pal.ACCENT_L else Pal.DIM)
            t.setTypeface(null, if (id == tab) Typeface.BOLD else Typeface.NORMAL)
            t.setOnClickListener { show(id) }
            navBox.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    // ================================================================== first run / level picker / lock

    private fun chooser(col: LinearLayout) {
        tv(col, "Sankalp", 30f, Pal.TXT, true)
        tv(col, "Ye device kaisa hai?", 16f, Pal.DIM)
        spacer(col)

        val a = card(col)
        tv(a, "Main device", 18f, Pal.TXT, true)
        tv(a, "Tumhara rozana ka phone. Habits, journal, 4 levels, usage alerts, blocker aur keyboard sab milega.", 13f, Pal.DIM)
        btn(a, "Ye mera Main device hai") {
            Store.setMode(this, "main")
            show(T_HOME)
        }

        val b = card(col)
        tv(b, "Spare / visitor device", 18f, Pal.TXT, true)
        tv(b, "Kabhi kabhi use hone wala device. Sirf blocker + keyboard. App chhup sakta hai aur password kisi dusre se set karwana hai.", 13f, Pal.DIM)
        btn(b, "Ye Spare device hai", false) {
            Store.setMode(this, "spare")
            show(T_HOME)
        }
    }

    private fun levelPicker(col: LinearLayout) {
        tv(col, "Apna level chuno", 28f, Pal.TXT, true)
        tv(col, "Har level ke terms hain. Upar jaana turant hota hai, neeche aane mein wait lagta hai.", 13f, Pal.DIM)
        spacer(col)
        levelCards(col)
    }

    private fun lockScreen(col: LinearLayout) {
        tv(col, "Spare mode locked", 26f, Pal.TXT, true)
        tv(col, "Partner password daalo.", 14f, Pal.DIM)
        val c = card(col)
        val f = field(c, "Password")
        f.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        btn(c, "Unlock") {
            if (Store.checkPass(this, f.text.toString())) {
                Store.unlock(this)
                show(T_HOME)
            } else {
                toast("Galat password")
            }
        }
    }

    private fun levelCards(col: LinearLayout) {
        val cur = Store.level(this)
        for (l in Levels.all) {
            val c = card(col)
            val mark = if (l.id == cur) "● " else ""
            tv(c, "${mark}Level ${l.id}: ${l.name}", 17f, if (l.id == cur) Pal.ACCENT_L else Pal.TXT, true)
            tv(c, l.tag, 13f, Pal.DIM)
            if (l.id != cur) {
                val up = cur == 0 || l.id > cur
                btn(c, if (up) "Terms dekho aur ye level chuno" else "Neeche aana (wait lagega)", up) { chooseLevel(l, cur) }
            }
        }
    }

    private fun chooseLevel(l: Level, cur: Int) {
        val terms = l.terms.joinToString("\n") { "• $it" }
        if (cur == 0 || l.id > cur) {
            AlertDialog.Builder(this)
                .setTitle("${l.name}: Terms & Conditions")
                .setMessage(terms)
                .setPositiveButton("Main sehmat hoon") { _, _ ->
                    Store.setLevel(this, l.id)
                    Usage.schedule(this)
                    requestNotif()
                    toast("${l.name} shuru")
                    show(if (cur == 0) T_HOME else T_MODE)
                }
                .setNegativeButton("Nahi", null)
                .show()
        } else {
            val days = Levels.get(cur)?.downgradeDays ?: 0
            confirm("${l.name} par aane ke liye $days din ka wait hai. Is dauran upar wale level ke rules lagu rahenge. Pakka?") {
                Store.requestDowngrade(this, l.id, days)
                show(T_MODE)
            }
        }
    }

    // ================================================================== HOME

    private fun homeMain(col: LinearLayout) {
        val lvl = Levels.get(Store.level(this))
        tv(col, "Sankalp", 30f, Pal.TXT, true)
        tv(col, "${lvl?.name ?: ""}  •  Urge aaye to 10 minute ruko.", 14f, Pal.DIM)
        spacer(col)

        val s = card(col)
        val days = Store.streakDays(this)
        tv(s, days.toString(), 64f, Pal.ACCENT_L, true, true)
        tv(s, "din clean", 15f, Pal.DIM, false, true)
        tv(
            s,
            "Best: ${Store.bestDays(this)} din  •  Blocked: ${Store.blocked(this)}  •  Urge jeete: ${Store.wins(this)}",
            13f, Pal.TXT, false, true
        )
        val rel = Store.relapses(this)
        if (rel.isNotEmpty()) {
            val f = SimpleDateFormat("dd MMM", Locale.getDefault())
            for (r in rel.take(3)) {
                val note = if (r.note.isEmpty()) "-" else r.note
                tv(s, "${f.format(Date(r.ts))}  •  ${r.days} din  •  $note", 12f, Pal.DIM)
            }
        }
        btn(s, "Relapse hua? Sach log karo", false) { relapseDialog() }

        // today's tasks
        val t = card(col)
        tv(t, "Aaj ke tasks", 17f, Pal.TXT, true)
        if (Store.needMorning(this)) {
            tv(t, "Subah ka journal baaki hai.", 14f, Pal.WARN, true)
            btn(t, "Aaj ke targets likho", true) { show(T_JOURNAL) }
        }
        if (Store.needEvening(this)) {
            tv(t, "Sham ka journal baaki hai.", 14f, Pal.WARN, true)
            btn(t, "Aaj kya achieve kiya likho", true) { show(T_JOURNAL) }
        }
        val habits = Store.habits(this)
        val today = Store.todayKey()
        if (habits.isEmpty()) {
            tv(t, "Abhi koi habit nahi. Plan tab mein banao.", 14f, Pal.DIM)
        }
        for (hb in habits) {
            val cb = CheckBox(this)
            cb.text = hb.name + "   (streak " + Store.habitStreak(hb) + ")"
            cb.textSize = 15f
            cb.setTextColor(Pal.TXT)
            cb.isChecked = hb.done.contains(today)
            cb.setOnCheckedChangeListener { _, v ->
                if (v) hb.done.add(today) else hb.done.remove(today)
                Store.saveHabits(this, habits)
            }
            t.addView(cb, LinearLayout.LayoutParams(-1, -2))
            if (hb.small.isNotEmpty()) tv(t, "2 min version: " + hb.small, 12f, Pal.DIM)
        }

        setupCard(col)
        whyCard(col)

        val o = card(col)
        val sw = Switch(this)
        sw.text = "Chat ke Send button par bhi check karo"
        sw.setTextColor(Pal.TXT)
        sw.isChecked = Store.checkSend(this)
        sw.setOnCheckedChangeListener { _, v -> Store.setCheckSend(this, v) }
        o.addView(sw)
        tv(o, "Off: sirf Search / Go / single-line Enter par check hota hai.", 12f, Pal.DIM)
    }

    private fun homeSpare(col: LinearLayout) {
        tv(col, "Sankalp", 30f, Pal.TXT, true)
        tv(col, "Spare device mode", 14f, Pal.DIM)
        spacer(col)
        val s = card(col)
        tv(s, "Blocked: ${Store.blocked(this)}", 18f, Pal.ACCENT_L, true, true)
        tv(s, "Is device par sirf blocker + keyboard chal raha hai.", 13f, Pal.DIM, false, true)
        setupCard(col)
    }

    private fun setupCard(col: LinearLayout) {
        val k = card(col)
        tv(k, "Keyboard setup", 17f, Pal.TXT, true)
        val enabled = isEnabled()
        val current = isDefault()
        tv(k, (if (enabled) "✓ " else "✗ ") + "Keyboard enable", 14f, if (enabled) Pal.GOOD else Pal.WARN)
        tv(k, (if (current) "✓ " else "✗ ") + "Default keyboard", 14f, if (current) Pal.GOOD else Pal.WARN)
        val sz = LinearLayout(this)
        sz.orientation = LinearLayout.HORIZONTAL
        sz.gravity = Gravity.CENTER_VERTICAL
        val szTxt = tv(sz, "Keyboard size: ${Store.keyH(this)}", 14f, Pal.TXT, true)
        (szTxt.layoutParams as LinearLayout.LayoutParams).width = 0
        (szTxt.layoutParams as LinearLayout.LayoutParams).weight = 1f
        val smaller = btn(sz, "-", false) {
            Store.setKeyH(this, maxOf(44, Store.keyH(this) - 4))
            show(tab)
        }
        val bigger = btn(sz, "+", false) {
            Store.setKeyH(this, minOf(68, Store.keyH(this) + 4))
            show(tab)
        }
        for (b in listOf(smaller, bigger)) {
            val lp = b.layoutParams as LinearLayout.LayoutParams
            lp.width = dp(56)
            lp.leftMargin = dp(8)
        }
        k.addView(sz, LinearLayout.LayoutParams(-1, -2))
        if (!enabled) {
            btn(k, "1) Settings kholo, Sankalp ON karo") {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        } else if (!current) {
            btn(k, "2) Sankalp ko default chuno") { imm().showInputMethodPicker() }
        } else {
            tv(k, "Test: koi blocked word type karke Search dabao, text gayab hona chahiye.", 13f, Pal.DIM)
            val t = field(k, "Yahan type karo")
            t.setSingleLine()
            t.imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
    }

    private fun whyCard(col: LinearLayout) {
        val w = card(col)
        tv(w, "Mera Why", 17f, Pal.TXT, true)
        tv(w, "Kyun chhodna hai? Likho. Keyboard block karte waqt ye tumhe dikhayega.", 13f, Pal.DIM)
        val why = field(w, "Mera why...", true, Store.why(this))
        btn(w, "Save") {
            Store.setWhy(this, why.text.toString().trim())
            toast("Save ho gaya")
        }
    }

    private fun relapseDialog() {
        val e = EditText(this)
        e.hint = "Kya trigger tha? (optional)"
        AlertDialog.Builder(this)
            .setTitle("Relapse log")
            .setMessage("Judgement nahi. Sach likho, pattern samajh aayega.")
            .setView(e)
            .setPositiveButton("Log karo, phir shuru") { _, _ ->
                Store.relapse(this, e.text.toString().trim())
                toast("Koi baat nahi. Aaj se phir shuru.")
                show(T_HOME)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ================================================================== PLAN (habits + goals)

    private val CATS = listOf("body" to "Bodybuilding", "biz" to "Business", "life" to "Life", "other" to "Other")

    private fun catLabel(code: String): String = CATS.firstOrNull { it.first == code }?.second ?: ""

    private fun plan(col: LinearLayout) {
        tv(col, "Plan", 28f, Pal.TXT, true)
        tv(col, "Atomic habits: chhota, saaf cue, turant reward. Sab offline.", 13f, Pal.DIM)
        spacer(col)

        // ---- habits
        val habits = Store.habits(this)
        val hc = card(col)
        tv(hc, "Meri habits", 17f, Pal.TXT, true)
        if (habits.isEmpty()) {
            tv(hc, "Abhi koi habit nahi.", 14f, Pal.DIM)
            btn(hc, "Dopamine reset starter pack (5 habits)") {
                val now = System.currentTimeMillis()
                val pack = listOf(
                    arrayOf("Fixed time par uthna", "Main apni body ka time khud set karta hoon", "Roz same time alarm par, phone bed se door", "Bas bed se uth kar baith jao", "Thanda paani + 1 min dhoop"),
                    arrayOf("Fixed time par sona", "Main raat ko dimaag ko aaram deta hoon", "Roz same time, phone bedroom ke bahar", "Phone charging par laga do", "Subah fresh dimaag"),
                    arrayOf("Exercise / bodybuilding", "Main aisa insaan hoon jo body banata hai", "Uthne ke baad ya shaam ko fixed time", "Sirf 5 pushups", "Gym ka score ya protein shake"),
                    arrayOf("Deep work: business ya skill 1 ghanta", "Main aisa insaan hoon jo kaam se aage badhta hai", "Nashte ke baad, phone silent", "Pehle 10 min kaam shuru karo", "Chai + progress ka tick"),
                    arrayOf("10 pages padhna", "Main roz kuch naya seekhta hoon", "Sone se pehle bed par", "Sirf 1 page", "Neend achhi")
                )
                for ((i, a) in pack.withIndex()) habits.add(Store.Habit(now + i, a[0], a[1], a[2], a[3], a[4], HashSet()))
                Store.saveHabits(this, habits)
                show(T_PLAN)
            }
        }
        for (hb in habits) {
            tv(hc, hb.name + "   (streak " + Store.habitStreak(hb) + ")", 15f, Pal.TXT, true)
            if (hb.identity.isNotEmpty()) tv(hc, "Identity: " + hb.identity, 12f, Pal.DIM)
            if (hb.cue.isNotEmpty()) tv(hc, "Cue: " + hb.cue, 12f, Pal.DIM)
            if (hb.small.isNotEmpty()) tv(hc, "2 min: " + hb.small, 12f, Pal.DIM)
            if (hb.reward.isNotEmpty()) tv(hc, "Reward: " + hb.reward, 12f, Pal.DIM)
            val del = tv(hc, "Hatao", 12f, Pal.ACCENT_L, true)
            del.setOnClickListener {
                confirm("Ye habit hatao?\n\n" + hb.name) {
                    habits.remove(hb)
                    Store.saveHabits(this, habits)
                    show(T_PLAN)
                }
            }
        }

        val nc = card(col)
        tv(nc, "Naya habit banao", 17f, Pal.TXT, true)
        val fName = field(nc, "Habit: kya karoge?")
        val fId = field(nc, "Identity: Main aisa insaan hoon jo...")
        val fCue = field(nc, "Cue: kab aur kahan? (Subah uthte hi, bed ke paas)")
        val fSmall = field(nc, "2 minute version (bahut chhota)")
        val fRew = field(nc, "Reward: karne ke baad kya?")
        btn(nc, "Habit add karo") {
            val n = fName.text.toString().trim()
            if (n.isEmpty()) {
                toast("Habit ka naam likho")
            } else {
                habits.add(
                    Store.Habit(
                        System.currentTimeMillis(), n, fId.text.toString().trim(), fCue.text.toString().trim(),
                        fSmall.text.toString().trim(), fRew.text.toString().trim(), HashSet()
                    )
                )
                Store.saveHabits(this, habits)
                show(T_PLAN)
            }
        }

        // ---- goals
        tv(col, "Goals", 22f, Pal.TXT, true)
        val goals = Store.goals(this)
        val prog = tv(col, progressText(goals), 14f, Pal.GOOD, true)

        val ga = card(col)
        val gf = field(ga, "Naya goal likho...")
        var selCat = "body"
        val chipRow = LinearLayout(this)
        chipRow.orientation = LinearLayout.HORIZONTAL
        val chips = ArrayList<TextView>()
        for ((code, name) in CATS) {
            val ch = TextView(this)
            ch.text = name
            ch.textSize = 12f
            ch.gravity = Gravity.CENTER
            ch.setPadding(dp(4), dp(9), dp(4), dp(9))
            ch.setOnClickListener {
                selCat = code
                for ((k, c2) in chips.withIndex()) {
                    val on = CATS[k].first == selCat
                    c2.background = rounded(if (on) Pal.ACCENT else Pal.FIELD, 10)
                    c2.setTextColor(if (on) Color.WHITE else Pal.DIM)
                }
            }
            chips.add(ch)
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            lp.setMargins(dp(2), dp(8), dp(2), 0)
            chipRow.addView(ch, lp)
        }
        for ((k, c2) in chips.withIndex()) {
            val on = k == 0
            c2.background = rounded(if (on) Pal.ACCENT else Pal.FIELD, 10)
            c2.setTextColor(if (on) Color.WHITE else Pal.DIM)
        }
        ga.addView(chipRow)
        btn(ga, "Goal add karo") {
            val t = gf.text.toString().trim()
            if (t.isNotEmpty()) {
                goals.add(Store.Goal(t, false, selCat))
                Store.saveGoals(this, goals)
                show(T_PLAN)
            }
        }

        val gc = card(col)
        if (goals.isEmpty()) {
            tv(gc, "Abhi koi goal nahi. Khaali dimaag urge ko jagah deta hai.", 14f, Pal.DIM)
            btn(gc, "Starter goals daalo") {
                goals.add(Store.Goal("6 mahine mein lean muscle banana, hafte mein 4 din gym", false, "body"))
                goals.add(Store.Goal("Roz 30 min body ka kaam: exercise ya walk", false, "body"))
                goals.add(Store.Goal("Business ka 3 mahine ka revenue target likhna", false, "biz"))
                goals.add(Store.Goal("Roz 2 potential clients ko outreach", false, "biz"))
                goals.add(Store.Goal("Roz fixed sone-jagne ka time", false, "life"))
                goals.add(Store.Goal("Hafte mein ek naya skill ya course module", false, "life"))
                Store.saveGoals(this, goals)
                show(T_PLAN)
            }
        } else {
            for (g in goals) {
                val cb = CheckBox(this)
                val cl = catLabel(g.cat)
                cb.text = if (cl.isEmpty()) g.text else "[$cl] ${g.text}"
                cb.textSize = 15f
                cb.setTextColor(Pal.TXT)
                cb.isChecked = g.done
                cb.setOnCheckedChangeListener { _, v ->
                    g.done = v
                    Store.saveGoals(this, goals)
                    prog.text = progressText(goals)
                }
                cb.setOnLongClickListener {
                    confirm("Ye goal hatao?\n\n" + g.text) {
                        goals.remove(g)
                        Store.saveGoals(this, goals)
                        show(T_PLAN)
                    }
                    true
                }
                gc.addView(cb, LinearLayout.LayoutParams(-1, -2))
            }
            tv(gc, "Hatane ke liye goal par lamba dabao.", 12f, Pal.DIM)
        }
    }

    private fun progressText(list: List<Store.Goal>): String =
        "${list.count { it.done }}/${list.size} goals poore"

    // ================================================================== JOURNAL

    private fun journal(col: LinearLayout) {
        tv(col, "Journal", 28f, Pal.TXT, true)
        tv(col, "Subah target, sham ko achievement. Roz likhne se progress dikhta hai.", 13f, Pal.DIM)
        spacer(col)

        val lvl = Levels.get(Store.level(this))
        val today = Store.todayKey()
        val e = Store.entry(this, today)

        val c = card(col)
        tv(c, "Subah: aaj ke targets" + if (lvl?.morning == true) "  (zaroori)" else "", 16f, Pal.TXT, true)
        val fm = field(c, "Aaj kya kya karna hai?", true, e.morning)
        tv(c, "Sham: aaj kya achieve kiya" + if (lvl?.evening == true) "  (zaroori)" else "", 16f, Pal.TXT, true)
        val fe = field(c, "Aaj kya achieve kiya?", true, e.evening)
        btn(c, "Save") {
            Store.saveEntry(this, today, fm.text.toString().trim(), fe.text.toString().trim())
            toast("Save ho gaya")
            show(T_JOURNAL)
        }

        val past = Store.entries(this, 14).filter { it.date != today }
        if (past.isNotEmpty()) {
            val h = card(col)
            tv(h, "Pichhle din", 16f, Pal.TXT, true)
            for (p in past) {
                tv(h, p.date, 13f, Pal.ACCENT_L, true)
                if (p.morning.isNotBlank()) tv(h, "Target: " + p.morning.trim(), 13f, Pal.DIM)
                if (p.evening.isNotBlank()) tv(h, "Achieved: " + p.evening.trim(), 13f, Pal.TXT)
            }
        }
    }

    // ================================================================== SOS

    private fun sos(col: LinearLayout) {
        tv(col, "Urge SOS", 28f, Pal.TXT, true)
        tv(col, "Urge ek lehar hai: 15-20 minute mein peak karke utar jaati hai. Bas 10 minute nikaal do, lado mat, dekho.", 14f, Pal.DIM)
        spacer(col)

        val c = card(col)
        val clock = tv(c, "10:00", 60f, Pal.ACCENT_L, true, true)
        val phase = tv(c, "Timer shuru karo, saans ke saath chalo", 16f, Pal.TXT, false, true)
        btn(c, "Urge aaya: 10 min timer shuru") { startTimer(clock, phase) }

        val r = card(col)
        tv(r, "Kya chal raha hai?", 16f, Pal.TXT, true)
        for (reason in Urge.reasons) {
            btn(r, reason.label, false) {
                AlertDialog.Builder(this)
                    .setTitle(reason.label)
                    .setMessage(reason.tips.joinToString("\n\n") { "• $it" })
                    .setPositiveButton("Theek hai", null)
                    .show()
            }
        }

        val why = Store.why(this)
        if (why.isNotEmpty()) {
            val w = card(col)
            tv(w, "Mera Why", 15f, Pal.DIM, true)
            tv(w, why, 16f, Pal.TXT)
        }
        val ach = Store.lastAchievement(this)
        if (ach.isNotEmpty()) {
            val a = card(col)
            tv(a, "Meri last achievement", 15f, Pal.DIM, true)
            tv(a, ach, 15f, Pal.GOOD)
        }

        val d0 = card(col)
        tv(d0, "Dimaag ka khel", 16f, Pal.TXT, true)
        tv(d0, Urge.DOPAMINE, 14f, Pal.DIM)

        val t = card(col)
        tv(t, "Abhi ye karo (tick karte jao)", 16f, Pal.TXT, true)
        val tips = listOf(
            "Jagah badlo: kamre se bahar niklo, khuli hawa mein jao",
            "20 pushups ya 10 min tez walk",
            "Thanda paani peeyo ya nahao",
            "Phone door rakho, akele band kamre mein mat raho",
            "Kisi dost ya family ko call karo",
            "Apne goals padho aur ek chhota kaam abhi shuru karo"
        )
        for (s in tips) {
            val cb = CheckBox(this)
            cb.text = s
            cb.textSize = 15f
            cb.setTextColor(Pal.TXT)
            t.addView(cb, LinearLayout.LayoutParams(-1, -2))
        }

        val d = card(col)
        btn(d, "Maine urge jeet liya") {
            Store.incWins(this)
            toast("Shabaash! +1 jeet")
            show(T_SOS)
        }
        btn(d, "Mushkil lag raha hai: kisi apne ko call karo", false) {
            startActivity(Intent(Intent.ACTION_DIAL))
        }
        btn(d, "Relapse ho gaya: log karo", false) { relapseDialog() }
    }

    private fun startTimer(clock: TextView, phase: TextView) {
        timer?.cancel()
        val total = 10L * 60L * 1000L
        val labels = arrayOf("Saans andar... 4", "Roko... 4", "Saans bahar... 4", "Roko... 4")
        timer = object : CountDownTimer(total, 1000L) {
            override fun onTick(ms: Long) {
                val left = (ms / 1000L).toInt()
                clock.text = String.format(Locale.US, "%02d:%02d", left / 60, left % 60)
                val elapsed = (total / 1000L).toInt() - left
                phase.text = labels[(elapsed % 16) / 4]
            }

            override fun onFinish() {
                clock.text = "00:00"
                phase.text = "Shabaash! Lehar utar chuki hogi."
            }
        }.start()
    }

    // ================================================================== BLOCK

    private fun block(col: LinearLayout) {
        val hrs = Store.removeDelay(this) / 3600000L
        tv(col, "Blocklist", 28f, Pal.TXT, true)
        tv(
            col,
            "Built-in: ${Blocklist.builtInCount()} terms (hata nahi sakte). Add karna turant hota hai, hatane mein $hrs ghante lagte hain.",
            13f, Pal.DIM
        )
        spacer(col)

        // ---- keywords
        val a = card(col)
        tv(a, "Keyword / phrase block", 16f, Pal.TXT, true)
        val f = field(a, "Custom keyword ya phrase")
        btn(a, "Keyword block karo") {
            if (Store.addKeyword(this, f.text.toString())) show(T_BLOCK) else toast("Kuch likho")
        }
        listCard(
            col, "Tumhare custom keywords", Store.keywords(this), hrs,
            { w -> Store.requestRemove(this, w) }, { w -> Store.cancelRemove(this, w) }
        )

        // ---- websites
        val w = card(col)
        tv(w, "Website block", 16f, Pal.TXT, true)
        tv(w, "Domain likho, jaise reddit.com. Subdomains bhi block honge. Keyboard mein typed URL par check hota hai. Poore phone mein block ke liye Mode tab se list copy karke NextDNS denylist mein daalo.", 12f, Pal.DIM)
        val wf = field(w, "reddit.com")
        btn(w, "Website block karo") {
            if (Store.addSite(this, wf.text.toString())) show(T_BLOCK) else toast("Sahi domain likho, jaise reddit.com")
        }
        listCard(
            col, "Tumhari blocked websites", Store.sites(this), hrs,
            { d -> Store.requestRemoveSite(this, d) }, { d -> Store.cancelRemoveSite(this, d) }
        )

        // ---- words only for Instagram
        val ig = card(col)
        tv(ig, "Sirf Instagram ke liye", 16f, Pal.TXT, true)
        tv(ig, "Ye words sirf Instagram app ke search mein block honge, baaki apps mein nahi. Poora word match hota hai.", 12f, Pal.DIM)
        val igf = field(ig, "jaise model")
        btn(ig, "Instagram ke liye block karo") {
            if (Store.addIgWord(this, igf.text.toString())) show(T_BLOCK) else toast("Kuch likho")
        }
        listCard(
            col, "Instagram par blocked words", Store.igItems(this), hrs,
            { x -> Store.requestRemoveIg(this, x) }, { x -> Store.cancelRemoveIg(this, x) }
        )

        val n = card(col)
        tv(n, "Kya kya block hota hai", 16f, Pal.TXT, true)
        tv(n, "• Search / Go / single-line Enter par typed text aur URL check hota hai.", 13f, Pal.DIM)
        tv(n, "• Keyboard ke Paste button se paste kiya text bhi check hota hai.", 13f, Pal.DIM)
        tv(n, "• Chrome / YouTube ke incognito tab mein Sankalp keyboard band rehta hai.", 13f, Pal.DIM)
        tv(n, "• Poore phone ki websites Private DNS se block hoti hain (Mode tab). Custom websites sirf keyboard mein typed URL par check hoti hain, jab tak NextDNS jaisa apna hostname use na karo.", 13f, Pal.WARN)

        val t = card(col)
        tv(t, "Test karo", 16f, Pal.TXT, true)
        tv(t, "Kuch type karo ya URL likho, dekho block hota hai ya nahi.", 13f, Pal.DIM)
        val tf = field(t, "Text ya URL...")
        val res = tv(t, "", 15f, Pal.TXT, true)
        btn(t, "Check karo", false) {
            val s = tf.text.toString()
            if (s.trim().isEmpty()) {
                res.text = ""
            } else if (Blocklist.isBlocked(s, Store.customWords(this), Store.customSites(this))) {
                res.text = "BLOCKED"
                res.setTextColor(Pal.WARN)
            } else {
                res.text = "Allowed"
                res.setTextColor(Pal.GOOD)
            }
        }
    }

    /** A card listing custom items; removal waits for the level's delay, and can be cancelled. */
    private fun listCard(
        col: LinearLayout,
        title: String,
        items: List<Store.Kw>,
        hrs: Long,
        remove: (String) -> Unit,
        cancel: (String) -> Unit
    ) {
        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        val lc = card(col)
        tv(lc, title, 16f, Pal.TXT, true)
        if (items.isEmpty()) tv(lc, "Abhi koi nahi.", 14f, Pal.DIM)
        for (k in items) {
            val pending = k.removeAt != 0L
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL

            val info = LinearLayout(this)
            info.orientation = LinearLayout.VERTICAL
            tv(info, k.word, 16f, Pal.TXT, true)
            if (pending) tv(info, "Hat raha hai: " + fmt.format(Date(k.removeAt)), 12f, Pal.WARN)
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))

            val b = TextView(this)
            b.text = if (pending) "Wapas rakho" else "Hatao"
            b.setTextColor(Pal.ACCENT_L)
            b.setTypeface(null, Typeface.BOLD)
            b.setPadding(dp(10), dp(10), dp(10), dp(10))
            b.setOnClickListener {
                if (pending) {
                    cancel(k.word)
                    show(T_BLOCK)
                } else {
                    confirm("\"${k.word}\" $hrs ghante baad hatega. Urge ke waqt hatana mushkil rahe, isliye ye delay hai. Pakka?") {
                        remove(k.word)
                        show(T_BLOCK)
                    }
                }
            }
            row.addView(b)
            lc.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }

    // ================================================================== MODE

    private fun modeMain(col: LinearLayout) {
        tv(col, "Mode", 28f, Pal.TXT, true)
        tv(col, "Level aur usage alerts.  (${Edition.NAME} edition)", 13f, Pal.DIM)
        spacer(col)

        val at = Store.downgradeAt(this)
        if (at != 0L) {
            val c = card(col)
            val to = Levels.get(Store.downgradeTo(this))?.name ?: ""
            val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
            tv(c, "Level $to par aa raha hai: " + fmt.format(Date(at)), 14f, Pal.WARN, true)
            btn(c, "Cancel karo, level wahi rakho", false) {
                Store.cancelDowngrade(this)
                show(T_MODE)
            }
        }
        levelCards(col)
        protectionCard(col)

        val u = card(col)
        tv(u, "Usage alerts", 17f, Pal.TXT, true)
        tv(u, "Social media, browser aur video apps par roz ${Store.usageLimit(this)} min se zyada time ho to notification aayega.", 13f, Pal.DIM)
        val access = Usage.hasAccess(this)
        tv(u, (if (access) "✓ " else "✗ ") + "Usage access", 14f, if (access) Pal.GOOD else Pal.WARN)
        if (!access) {
            btn(u, "Usage access ON karo (Sankalp chuno)") {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }
        if (Build.VERSION.SDK_INT >= 33) btn(u, "Notification permission do", false) { requestNotif() }

        val sw = Switch(this)
        sw.text = "Usage alerts on"
        sw.setTextColor(Pal.TXT)
        sw.isChecked = Store.usageEnabled(this)
        sw.setOnCheckedChangeListener { _, v -> Store.setUsageEnabled(this, v) }
        u.addView(sw)

        val lr = LinearLayout(this)
        lr.orientation = LinearLayout.HORIZONTAL
        lr.gravity = Gravity.CENTER_VERTICAL
        val lim = tv(lr, "${Store.usageLimit(this)} min", 18f, Pal.TXT, true, true)
        (lim.layoutParams as LinearLayout.LayoutParams).width = 0
        (lim.layoutParams as LinearLayout.LayoutParams).weight = 1f
        val minus = btn(lr, "-5", false) {
            Store.setUsageLimit(this, maxOf(5, Store.usageLimit(this) - 5))
            show(T_MODE)
        }
        val plus = btn(lr, "+5", false) {
            Store.setUsageLimit(this, minOf(120, Store.usageLimit(this) + 5))
            show(T_MODE)
        }
        for (b in listOf(minus, plus)) {
            val lp = b.layoutParams as LinearLayout.LayoutParams
            lp.width = dp(64)
            lp.leftMargin = dp(8)
        }
        u.addView(lr, LinearLayout.LayoutParams(-1, -2))

        val use = Usage.todayUse(this)
        if (use.isNotEmpty()) {
            tv(u, "Aaj ka use", 14f, Pal.DIM, true)
            for (x in use.take(8)) tv(u, "${x.name}: ${x.min} min", 14f, if (x.min >= Store.usageLimit(this)) Pal.WARN else Pal.TXT)
        }
        tv(u, "Alert har ~15 min mein check hota hai, aur keyboard khulne par bhi.", 12f, Pal.DIM)
    }

    private fun modeSpare(col: LinearLayout) {
        tv(col, "Mode", 28f, Pal.TXT, true)
        tv(col, "Spare device: partner password aur app hide.", 13f, Pal.DIM)
        spacer(col)

        val c = card(col)
        tv(c, "Partner password", 17f, Pal.TXT, true)
        if (!Store.hasPass(this)) {
            tv(c, "Password kisi dusre se set karwao, taaki tumhe pata na ho. Uske bina app hide nahi hoga.", 13f, Pal.DIM)
            btn(c, "Partner password set karo") { setPassDialog() }
        } else {
            tv(c, "✓ Password set hai (${Store.passLen(this)} characters)", 14f, Pal.GOOD)
            btn(c, "Password badlo", false) {
                askPass("Purana password daalo") { setPassDialog() }
            }
            val sw = Switch(this)
            sw.text = "App icon chhupao"
            sw.setTextColor(Pal.TXT)
            sw.isChecked = Store.hidden(this)
            sw.setOnCheckedChangeListener { _, v ->
                Store.setHidden(this, v)
                Store.setIcon(this, !v)
                toast(if (v) "App leaving par chhup jayega" else "Icon wapas aa gaya")
            }
            c.addView(sw)
            tv(c, "Wapas dekhne ke liye: partner koi bhi text field mein Sankalp keyboard se password type kare. App 10 min khula rahega.", 12f, Pal.DIM)
        }

        protectionCard(col)

        val x = card(col)
        tv(x, "Spare mode se bahar", 17f, Pal.TXT, true)
        tv(x, "Password set hai to wahi chahiye.", 13f, Pal.DIM)
        btn(x, "Main device banao", false) {
            val exit = {
                Store.clearPass(this)
                Store.setHidden(this, false)
                Store.setIcon(this, true)
                Store.setMode(this, "main")
                show(T_HOME)
            }
            if (Store.hasPass(this)) askPass("Password daalo") { exit() } else exit()
        }
    }

    private fun setPassDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val a = EditText(this)
        a.hint = "Naya password (min 4)"
        a.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val b = EditText(this)
        b.hint = "Dobara likho"
        b.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        box.addView(a)
        box.addView(b)
        AlertDialog.Builder(this)
            .setTitle("Partner password")
            .setMessage("Ye kaam partner kare. Tum screen mat dekhna.")
            .setView(box)
            .setPositiveButton("Set karo") { _, _ ->
                val p1 = a.text.toString()
                if (p1.length < 4) {
                    toast("Kam se kam 4 characters")
                } else if (p1 != b.text.toString()) {
                    toast("Dono match nahi hue")
                } else {
                    Store.setPass(this, p1)
                    toast("Password set ho gaya")
                    show(T_MODE)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun askPass(msg: String, onOk: () -> Unit) {
        val e = EditText(this)
        e.hint = "Password"
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setView(e)
            .setPositiveButton("OK") { _, _ ->
                if (Store.checkPass(this, e.text.toString())) onOk() else toast("Galat password")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    // ================================================================== PROTECTION

    private fun ensureDns() {
        try {
            if (Store.dnsWanted(this) && PrivateDns.canWrite(this)) {
                val h = Store.dnsHost(this)
                if (!PrivateDns.isActive(this, h)) PrivateDns.apply(this, h)
            }
        } catch (e: Exception) { }
    }

    private fun protectionCard(col: LinearLayout) {
        val full = Edition.FULL
        val c = card(col)
        tv(c, if (full) "Protection" else "Protection (Lite)", 17f, Pal.TXT, true)
        tv(
            c,
            if (full) "Website blocker (Private DNS), uninstall roak aur settings guard."
            else "Website blocker (Private DNS). Lite edition mein Accessibility aur Device admin nahi hain, isliye Play Protect install nahi rokta. Uninstall protection aur keyboard-lock isme nahi hai.",
            13f, Pal.DIM
        )

        // ---- 1) website blocker through Private DNS
        val host = Store.dnsHost(this)
        val active = PrivateDns.isActive(this, host)
        tv(c, (if (active) "✓ " else "✗ ") + "Website blocker (Private DNS)", 14f, if (active) Pal.GOOD else Pal.WARN)
        tv(c, "Abhi phone mein: " + PrivateDns.describe(this), 12f, Pal.DIM)
        tv(c, "Provider: $host", 13f, Pal.TXT, true)
        for ((name, h) in PrivateDns.PRESETS) {
            btn(c, name, host != h) {
                Store.setDnsHost(this, h)
                Store.setDnsWanted(this, true)
                show(T_MODE)
            }
        }
        val hf = field(c, "Apna hostname (jaise NextDNS ka xxxx.dns.nextdns.io)")
        btn(c, "Ye hostname save karo", false) {
            val h = PrivateDns.clean(hf.text.toString())
            if (h.isEmpty()) {
                toast("Sahi hostname likho")
            } else {
                Store.setDnsHost(this, h)
                Store.setDnsWanted(this, true)
                show(T_MODE)
            }
        }

        if (PrivateDns.canWrite(this)) {
            btn(c, "Private DNS abhi set karo") {
                Store.setDnsWanted(this, true)
                toast(if (PrivateDns.apply(this, host)) "Set ho gaya" else "Set nahi hua")
                show(T_MODE)
            }
            tv(c, "Auto-fix ON: keyboard ya app khulne par Private DNS badla mila to wapas set ho jayega.", 12f, Pal.GOOD)
        } else {
            btn(c, "1) Hostname copy karo") {
                PrivateDns.copy(this, "hostname", host)
                Store.setDnsWanted(this, true)
                toast("Copy ho gaya")
            }
            btn(c, "2) Network settings kholo", false) {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            tv(
                c,
                "Wahan Private DNS dhundo (MIUI: Connection & sharing, stock Android: Network & internet), 'Private DNS provider hostname' chuno, hostname paste karke Save karo.",
                12f, Pal.DIM
            )
            if (full) {
                tv(c, "Auto-fix ke liye (optional, adb se ek baar):", 12f, Pal.DIM)
                tv(c, PrivateDns.ADB_CMD, 12f, Pal.TXT, true)
                btn(c, "adb command copy karo", false) {
                    PrivateDns.copy(this, "adb", PrivateDns.ADB_CMD)
                    toast("Copy ho gaya")
                }
            }
        }
        btn(c, "Custom websites copy karo (NextDNS denylist ke liye)", false) {
            val sites = Store.customSites(this)
            if (sites.isEmpty()) {
                toast("Abhi koi custom website nahi")
            } else {
                PrivateDns.copy(this, "sites", sites.joinToString("\n"))
                toast("${sites.size} domains copy hue")
            }
        }
        tv(
            c,
            "Dhyan do: Private DNS Off ya Automatic karne par ya Chrome mein 'Use secure DNS' kisi aur provider par karne par blocker bypass ho jata hai. Kuch networks port 853 rokte hain, internet na chale to Private DNS ko Automatic karo.",
            12f, Pal.WARN
        )

        if (!full) return

        // ---- 2) device admin + guard (full edition only)
        val adm = Edition.adminActive(this)
        tv(c, (if (adm) "✓ " else "✗ ") + "Device admin (uninstall roke)", 14f, if (adm) Pal.GOOD else Pal.WARN)
        if (!adm) {
            btn(c, "Device admin ON karo") {
                val i = Edition.adminIntent(this)
                if (i != null) startActivity(i)
            }
        }
        val acc = Edition.guardEnabled(this)
        tv(c, (if (acc) "✓ " else "✗ ") + "Guard (Accessibility)", 14f, if (acc) Pal.GOOD else Pal.WARN)
        if (!acc) {
            btn(c, "Guard ON karo (Sankalp Guard chuno)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            tv(c, "Android 13+ par sideload app ke liye option grey ho to: Settings, Apps, Sankalp, teen dot menu, Allow restricted settings. Ye Protection ARM karne se PEHLE karo.", 12f, Pal.DIM)
        }

        // ---- 3) arm / disarm
        val hrs = Store.removeDelay(this) / 3600000L
        val armed = Store.armed(this)
        tv(c, (if (armed) "✓ " else "✗ ") + "Protection armed", 14f, if (armed) Pal.GOOD else Pal.WARN)
        if (!armed) {
            btn(c, "Protection ARM karo") {
                if (!adm || !acc) {
                    toast("Pehle Device admin aur Guard ON karo")
                } else {
                    confirm("ARM hone ke baad uninstall, Sankalp ko settings se band karna, Private DNS badalna aur keyboard badalna $hrs ghante ke wait ke baad hi milega. Pakka?") {
                        Store.setArmed(this, true)
                        show(T_MODE)
                    }
                }
            }
        } else {
            val open = Store.guardOpen(this)
            val at = Store.offAt(this)
            if (open) {
                val left = (at + Store.WINDOW - System.currentTimeMillis()) / 60000L
                tv(c, "Window khula hai: $left min bache.", 14f, Pal.WARN, true)
                btn(c, "Protection OFF karo", false) {
                    Store.setArmed(this, false)
                    Store.cancelOff(this)
                    show(T_MODE)
                }
            } else if (at != 0L) {
                val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                tv(c, "Window khulega: " + fmt.format(Date(at)), 14f, Pal.WARN, true)
                btn(c, "Request cancel karo", false) {
                    Store.cancelOff(this)
                    show(T_MODE)
                }
            } else {
                btn(c, "Protection band karne ki request", false) { requestOff() }
            }
        }
    }

    private fun requestOff() {
        if (Store.mode(this) == "spare" && Store.hasPass(this)) {
            askPass("Partner password daalo") {
                Store.requestOff(this, 0L)
                show(T_MODE)
            }
        } else {
            val hrs = Store.removeDelay(this) / 3600000L
            confirm("$hrs ghante baad 30 min ka window khulega, tabhi protection OFF ho payegi. Request karein?") {
                Store.requestOff(this, Store.removeDelay(this))
                show(T_MODE)
            }
        }
    }

    // ================================================================== helpers

    private fun requestNotif() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 11)
        }
    }

    private fun isEnabled(): Boolean =
        imm().enabledInputMethodList.any { it.packageName == packageName }

    private fun isDefault(): Boolean {
        val cur = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        return cur.startsWith("$packageName/")
    }

    private fun imm(): InputMethodManager =
        getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun rounded(color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun confirm(msg: String, yes: String = "Haan", onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setPositiveButton(yes) { _, _ -> onYes() }
            .setNegativeButton("Nahi", null)
            .show()
    }

    private fun spacer(parent: ViewGroup) {
        val v = View(this)
        parent.addView(v, LinearLayout.LayoutParams(-1, dp(10)))
    }

    private fun tv(
        parent: ViewGroup,
        s: String,
        size: Float = 15f,
        color: Int = Pal.TXT,
        bold: Boolean = false,
        center: Boolean = false
    ): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        if (center) t.gravity = Gravity.CENTER
        t.setLineSpacing(0f, 1.1f)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(4)
        parent.addView(t, lp)
        return t
    }

    private fun card(parent: ViewGroup): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = rounded(Pal.CARD, 16)
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = dp(12)
        parent.addView(c, lp)
        return c
    }

    private fun btn(parent: ViewGroup, s: String, primary: Boolean = true, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = s
        b.textSize = 15f
        b.setTextColor(Color.WHITE)
        b.setTypeface(null, Typeface.BOLD)
        b.gravity = Gravity.CENTER
        b.background = rounded(if (primary) Pal.ACCENT else Pal.BTN2, 12)
        b.setPadding(dp(14), dp(13), dp(14), dp(13))
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(8)
        parent.addView(b, lp)
        return b
    }

    private fun field(parent: ViewGroup, hint: String, multi: Boolean = false, initial: String = ""): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(initial)
        e.setTextColor(Pal.TXT)
        e.setHintTextColor(Pal.DIM)
        e.textSize = 15f
        e.background = rounded(Pal.FIELD, 12)
        e.setPadding(dp(12), dp(12), dp(12), dp(12))
        if (multi) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            e.minLines = 3
            e.gravity = Gravity.TOP
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(6)
        parent.addView(e, lp)
        return e
    }
}
