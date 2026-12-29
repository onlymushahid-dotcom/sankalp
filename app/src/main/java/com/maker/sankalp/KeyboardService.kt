package com.maker.sankalp

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class KeyboardService : InputMethodService() {

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private val INCOGNITO_PKGS = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "org.mozilla.firefox", "org.mozilla.fenix", "com.brave.browser", "com.microsoft.emmx",
        "com.sec.android.app.sbrowser", "com.google.android.youtube", "com.opera.browser"
    )

    private val h = Handler(Looper.getMainLooper())
    private var layer = 0          // 0 letters, 1 symbols, 2 more symbols
    private var shift = 0          // 0 off, 1 once, 2 caps lock
    private var autoCap = false
    private var lastShiftTap = 0L
    private var locked = false     // incognito / private tab
    private var urgeOn = false     // urge panel (after repeated blocked searches)
    private var urgeReason = -1
    private val typed = StringBuilder()   // for the partner-password reveal (spare mode)
    private var rowsBox: LinearLayout? = null
    private var status: TextView? = null
    private var sosView: TextView? = null
    private var repeatRun: Runnable? = null
    private val resetStatus = Runnable { showDefaultStatus() }
    private var rowDp = 52f
    private var scale = 1f

    override fun onEvaluateFullscreenMode(): Boolean = false

    // ------------------------------------------------------------------ view

    override fun onCreateInputView(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Pal.BG)
        root.setPadding(px(4f), px(2f), px(4f), px(8f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL

        val st = TextView(this)
        st.textSize = 12f
        st.maxLines = 2
        st.setPadding(px(8f), 0, px(8f), 0)
        st.setOnClickListener { onStatusTap() }
        bar.addView(st, LinearLayout.LayoutParams(0, WRAP, 1f))
        status = st

        val sos = pill("SOS", Pal.ACCENT)
        sos.setOnClickListener { openApp(3) }
        bar.addView(sos, LinearLayout.LayoutParams(WRAP, WRAP))
        sosView = sos

        root.addView(bar, LinearLayout.LayoutParams(MATCH, px(40f)))
        root.addView(toolRow())

        val rb = LinearLayout(this)
        rb.orientation = LinearLayout.VERTICAL
        rowsBox = rb
        root.addView(rb, LinearLayout.LayoutParams(MATCH, WRAP))

        render()
        showDefaultStatus()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        typed.setLength(0)
        val type = info?.inputType ?: 0
        val cls = type and InputType.TYPE_MASK_CLASS
        layer = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0
        autoCap = cls == InputType.TYPE_CLASS_TEXT && (type and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0
        val empty = currentInputConnection?.getTextBeforeCursor(1, 0).isNullOrEmpty()
        shift = if (autoCap && empty) 1 else 0
        locked = isIncognito(info)
        urgeOn = false
        urgeReason = -1
        sosView?.visibility = if (isSpare()) View.GONE else View.VISIBLE
        render()
        ensureDns()
        showDefaultStatus()
        maybeCheckUsage()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopRepeat()
    }

    private fun isIncognito(info: EditorInfo?): Boolean {
        if (info == null) return false
        val flagged = (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        return flagged && INCOGNITO_PKGS.contains(info.packageName)
    }

    private fun isSpare(): Boolean = try { Store.mode(this) == "spare" } catch (e: Exception) { false }

    private fun render() {
        val rb = rowsBox ?: return
        rb.removeAllViews()
        rowDp = try { Store.keyH(this).toFloat() } catch (e: Exception) { 52f }
        scale = rowDp / 48f
        if (locked) {
            rb.addView(lockPanel())
            return
        }
        if (urgeOn) {
            rb.addView(urgePanel())
            return
        }
        rb.addView(charRow("1234567890"))
        if (layer == 0) {
            rb.addView(charRow("qwertyuiop"))
            rb.addView(charRow("asdfghjkl"))
            val r = newRow()
            r.addView(shiftKey())
            for (c in "zxcvbnm") r.addView(charKey(c))
            r.addView(backKey())
            rb.addView(r)
        } else {
            val r1: String
            val r2: String
            val r3: String
            if (layer == 1) {
                r1 = "@#\$%&-+()/"
                r2 = "*\"':;!?_="
                r3 = "₹€£¥•°~"
            } else {
                r1 = "[]{}<>=+-_"
                r2 = "\\|~^`&*#\$"
                r3 = "%@():;?"
            }
            rb.addView(charRow(r1))
            rb.addView(charRow(r2))
            val r = newRow()
            val pageLabel = if (layer == 1) "1/2" else "2/2"
            r.addView(key(pageLabel, 1.5f, Pal.FN, 13f) {
                layer = if (layer == 1) 2 else 1
                h.post { render() }
            })
            for (c in r3) r.addView(charKey(c))
            r.addView(backKey())
            rb.addView(r)
        }
        rb.addView(bottomRow())
    }

    // ------------------------------------------------------------------ copy / paste tools

    private fun toolRow(): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.layoutParams = LinearLayout.LayoutParams(MATCH, px(38f))
        r.addView(chip("Select all", Pal.KEY, 36f) { editAction(android.R.id.selectAll) })
        r.addView(chip("Copy", Pal.KEY, 36f) { editAction(android.R.id.copy) })
        r.addView(chip("Cut", Pal.KEY, 36f) { editAction(android.R.id.cut) })
        r.addView(chip("Paste", Pal.ACCENT, 36f) { onPaste() })
        return r
    }

    private fun editAction(id: Int) {
        currentInputConnection?.performContextMenuAction(id)
    }

    // ------------------------------------------------------------------ panels

    private fun lockPanel(): View {
        val t = TextView(this)
        t.text = "Incognito / private tab detect hua.\nSankalp keyboard yahan band hai.\nNormal tab ya doosra app use karo."
        t.textSize = 15f
        t.setTextColor(Pal.WARN)
        t.gravity = Gravity.CENTER
        t.setPadding(px(16f), px(16f), px(16f), px(16f))
        t.layoutParams = LinearLayout.LayoutParams(MATCH, px(200f))
        return t
    }

    private fun urgePanel(): View {
        val sv = ScrollView(this)
        sv.layoutParams = LinearLayout.LayoutParams(MATCH, px(236f))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(px(6f), px(4f), px(6f), px(4f))

        if (urgeReason < 0) {
            col.addView(label("Baar baar search? Urge pakda gaya. Kya chal raha hai?", 15f, Pal.WARN, true))
            for (pair in Urge.reasons.withIndex().chunked(2)) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                for (iv in pair) {
                    val idx = iv.index
                    row.addView(chip(iv.value.label, Pal.KEY) {
                        urgeReason = idx
                        h.post { render() }
                    })
                }
                col.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        } else {
            val r = Urge.reasons[urgeReason]
            col.addView(label(r.label, 15f, Pal.WARN, true))
            for (t in r.tips.take(4)) col.addView(label("• $t", 13f, Pal.TXT, false))
            val ach = try { Store.lastAchievement(this) } catch (e: Exception) { "" }
            if (ach.isNotEmpty()) col.addView(label("Tumhari achievement: $ach", 12f, Pal.GOOD, false))
            val why = try { Store.why(this) } catch (e: Exception) { "" }
            if (why.isNotEmpty()) col.addView(label("Mera why: $why", 12f, Pal.DIM, false))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.addView(chip("Doosra reason", Pal.KEY) {
                urgeReason = -1
                h.post { render() }
            })
            col.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }

        val br = LinearLayout(this)
        br.orientation = LinearLayout.HORIZONTAL
        if (!isSpare()) {
            br.addView(chip("10 min SOS", Pal.ACCENT) { openApp(3) })
        }
        br.addView(chip("Keyboard wapas", Pal.FN) {
            urgeOn = false
            urgeReason = -1
            h.post { render() }
        })
        col.addView(br, LinearLayout.LayoutParams(MATCH, WRAP))

        sv.addView(col)
        return sv
    }

    private fun label(s: String, size: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        t.setPadding(px(4f), px(3f), px(4f), px(3f))
        return t
    }

    private fun chip(text: String, color: Int, heightDp: Float = 42f, action: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 13f
        t.setTextColor(Pal.TXT)
        t.gravity = Gravity.CENTER
        t.background = box(color, 10f)
        t.setOnClickListener { action() }
        val lp = LinearLayout.LayoutParams(0, px(heightDp), 1f)
        lp.setMargins(px(3f), px(2f), px(3f), px(2f))
        t.layoutParams = lp
        return t
    }

    private fun pill(text: String, color: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 12f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.background = box(color, 14f)
        t.setPadding(px(12f), px(5f), px(12f), px(5f))
        return t
    }

    // ------------------------------------------------------------------ rows / keys

    private fun newRow(): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.layoutParams = LinearLayout.LayoutParams(MATCH, px(rowDp))
        return r
    }

    private fun spacer(w: Float): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(0, MATCH, w)
        return v
    }

    private fun charRow(chars: String): LinearLayout {
        val r = newRow()
        val sp = (10 - chars.length) / 2f
        if (sp > 0f) r.addView(spacer(sp))
        for (c in chars) r.addView(charKey(c))
        if (sp > 0f) r.addView(spacer(sp))
        return r
    }

    private fun charKey(c: Char): View {
        val label = if (layer == 0 && shift != 0) c.uppercaseChar().toString() else c.toString()
        return key(label, 1f, Pal.KEY) { type(label) }
    }

    private fun shiftKey(): View {
        val on = shift != 0
        return key(if (shift == 2) "⇪" else "⇧", 1.5f, if (on) Pal.ACCENT else Pal.FN, 20f) { onShift() }
    }

    private fun backKey(): View =
        key("⌫", 1.5f, Pal.FN, 20f, Pal.TXT, true) {
            if (typed.isNotEmpty()) typed.setLength(typed.length - 1)
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }

    private fun bottomRow(): LinearLayout {
        val r = newRow()
        r.addView(key(if (layer == 0) "?123" else "ABC", 1.5f, Pal.FN, 14f) {
            layer = if (layer == 0) 1 else 0
            h.post { render() }
        })
        r.addView(charKey(','))
        r.addView(key("Sankalp", 5f, Pal.KEY, 12f, Pal.DIM) { onSpace() })
        r.addView(charKey('.'))
        val lbl = enterLabel()
        val plain = lbl == "↵"
        r.addView(key(lbl, 1.5f, if (plain) Pal.FN else Pal.ACCENT, if (plain) 20f else 13f) { onEnter() })
        return r
    }

    private fun key(
        label: String,
        weight: Float,
        color: Int,
        size: Float = 20f,
        textColor: Int = Pal.TXT,
        repeat: Boolean = false,
        action: () -> Unit
    ): TextView {
        val t = TextView(this)
        t.text = label
        t.textSize = size * scale
        t.setTextColor(textColor)
        t.gravity = Gravity.CENTER
        t.background = box(color, 8f)
        val lp = LinearLayout.LayoutParams(0, MATCH, weight)
        lp.setMargins(px(2.5f), px(3f), px(2.5f), px(3f))
        t.layoutParams = lp
        t.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = box(Pal.PRESS, 8f)
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    action()
                    if (repeat) startRepeat(action)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopRepeat()
                    v.background = box(color, 8f)
                }
            }
            true
        }
        return t
    }

    private fun startRepeat(a: () -> Unit) {
        stopRepeat()
        val r = object : Runnable {
            override fun run() {
                a()
                h.postDelayed(this, 45)
            }
        }
        repeatRun = r
        h.postDelayed(r, 380)
    }

    private fun stopRepeat() {
        repeatRun?.let { h.removeCallbacks(it) }
        repeatRun = null
    }

    // ------------------------------------------------------------------ typing

    private fun type(s: String) {
        currentInputConnection?.commitText(s, 1)
        trackTyped(s)
        if (shift == 1) {
            shift = 0
            h.post { render() }
        }
    }

    /** Spare mode: partner types the password in any field -> icon appears + app opens. */
    private fun trackTyped(s: String) {
        try {
            if (Store.mode(this) != "spare" || !Store.hasPass(this)) {
                typed.setLength(0)
                return
            }
            if (currentInputEditorInfo?.packageName == packageName) return
            typed.append(s)
            if (typed.length > 64) typed.delete(0, typed.length - 64)
            val n = Store.passLen(this)
            if (n > 0 && typed.length >= n && Store.checkPass(this, typed.substring(typed.length - n))) {
                typed.setLength(0)
                currentInputConnection?.deleteSurroundingText(n, 0)
                Store.unlock(this)
                Store.setIcon(this, true)
                openApp(0)
            }
        } catch (e: Exception) { }
    }

    private fun onShift() {
        val now = System.currentTimeMillis()
        shift = when {
            shift == 2 -> 0
            now - lastShiftTap < 350L -> 2
            shift == 1 -> 0
            else -> 1
        }
        lastShiftTap = now
        h.post { render() }
    }

    private fun onSpace() {
        val ic = currentInputConnection ?: return
        ic.commitText(" ", 1)
        trackTyped(" ")
        if (autoCap && shift == 0) {
            val t = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
            if (t == ". " || t == "? " || t == "! ") {
                shift = 1
                h.post { render() }
            }
        }
    }

    private fun enterLabel(): String {
        val ei = currentInputEditorInfo ?: return "↵"
        if ((ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return "↵"
        return when (ei.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_DONE -> "Done"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            else -> "↵"
        }
    }

    private fun onEnter() {
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        val opts = ei?.imeOptions ?: 0
        val itype = ei?.inputType ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ||
            action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
        val multiline = (itype and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        val shouldCheck = when {
            noAction -> !multiline                       // single-line field: Enter = submit
            action == EditorInfo.IME_ACTION_SEND -> safeCheckSend()
            action == EditorInfo.IME_ACTION_NEXT -> false
            else -> true                                 // SEARCH / GO / DONE
        }
        if (shouldCheck && guard(ic)) return

        if (noAction) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER) else ic.performEditorAction(action)
    }

    private fun safeCheckSend(): Boolean =
        try { Store.checkSend(this) } catch (e: Exception) { false }

    private fun customWords(): List<String> =
        try { Store.customWords(this) } catch (e: Exception) { emptyList<String>() }

    /** Words that are blocked only inside one specific app (currently Instagram). */
    private fun appExtra(): List<String> {
        val pkg = currentInputEditorInfo?.packageName ?: return emptyList()
        if (pkg != "com.instagram.android" && pkg != "com.instagram.lite") return emptyList()
        return try { Store.igWords(this) } catch (e: Exception) { emptyList<String>() }
    }

    private fun customSites(): List<String> =
        try { Store.customSites(this) } catch (e: Exception) { emptyList<String>() }

    /** Returns true when the field contained a blocked keyword (field is wiped, action NOT sent). */
    private fun guard(ic: InputConnection): Boolean {
        val before = ic.getTextBeforeCursor(500, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(500, 0)?.toString() ?: ""
        if (before.isEmpty() && after.isEmpty()) return false
        if (!Blocklist.isBlocked(before + after, customWords(), customSites(), appExtra())) return false

        ic.deleteSurroundingText(before.length, after.length)
        if (before.length >= 500 || after.length >= 500) {
            ic.performContextMenuAction(android.R.id.selectAll)
            ic.commitText("", 1)
        }
        registerBlock("BLOCKED")
        return true
    }

    /** Paste goes through the same blocklist, so copy-paste cannot sneak a keyword in. */
    private fun onPaste() {
        val ic = currentInputConnection ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        var txt = ""
        if (clip != null && clip.itemCount > 0) {
            val cs = clip.getItemAt(0).coerceToText(this)
            if (cs != null) txt = cs.toString()
        }
        if (txt.isEmpty()) return
        if (Blocklist.isBlocked(txt, customWords(), customSites(), appExtra())) {
            registerBlock("PASTE BLOCKED")
            return
        }
        ic.commitText(txt, 1)
        trackTyped("")
    }

    private fun registerBlock(head: String) {
        try { Store.incBlocked(this) } catch (e: Exception) { }
        val n = try { Store.recordBlock(this) } catch (e: Exception) { 1 }
        val why = try { Store.why(this) } catch (e: Exception) { "" }
        val tail = if (why.isNotEmpty()) "Yaad rakho: $why" else "Ye tumhare goal ke khilaf hai."
        flash("$head. $tail")
        rowsBox?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (n >= 2) {
            urgeOn = true
            urgeReason = -1
            h.post { render() }
        }
    }

    // ------------------------------------------------------------------ status bar

    private fun flash(msg: String) {
        val s = status ?: return
        s.text = msg
        s.setTextColor(Pal.WARN)
        h.removeCallbacks(resetStatus)
        h.postDelayed(resetStatus, 6000)
    }

    private fun showDefaultStatus() {
        val s = status ?: return
        var line = "SANKALP"
        try {
            line = statusLines()
        } catch (e: Exception) { }
        s.text = line
        s.setTextColor(Pal.DIM)
    }

    /** Re-applies Private DNS if it was changed (only possible after the adb grant, full edition). */
    private fun ensureDns() {
        try {
            if (Store.dnsWanted(this) && PrivateDns.canWrite(this)) {
                val h = Store.dnsHost(this)
                if (!PrivateDns.isActive(this, h)) PrivateDns.apply(this, h)
            }
        } catch (e: Exception) { }
    }

    private fun dnsWarn(): Boolean =
        try { Store.dnsWanted(this) && !PrivateDns.isActive(this, Store.dnsHost(this)) } catch (e: Exception) { false }

    private fun statusLines(): String {
        if (Store.mode(this) == "spare") {
            return if (dnsWarn()) "SANKALP  •  spare device protected\nPrivate DNS band hai: Mode tab dekho"
            else "SANKALP  •  spare device protected"
        }
        val l1 = "SANKALP  •  ${Store.streakDays(this)} din clean"
        val l2 = when {
            dnsWarn() -> "Private DNS band hai: Mode tab dekho"
            Store.needMorning(this) -> "Subah ka journal baaki: aaj ke targets likho"
            Store.needEvening(this) -> "Sham ka journal baaki: aaj kya achieve kiya?"
            else -> {
                val p = Store.pendingHabits(this)
                if (p.isEmpty()) "" else "Aaj baaki: " + p.take(3).joinToString(", ")
            }
        }
        return if (l2.isEmpty()) l1 else l1 + "\n" + l2
    }

    private fun onStatusTap() {
        try {
            if (isSpare()) return
            openApp(if (Store.needMorning(this) || Store.needEvening(this)) 2 else 0)
        } catch (e: Exception) { }
    }

    private fun maybeCheckUsage() {
        try {
            if (Store.mode(this) != "main") return
            val now = System.currentTimeMillis()
            if (now - Store.lastCheck(this) < 3L * 60L * 1000L) return
            Store.setLastCheck(this, now)
            val app = applicationContext
            Thread {
                try { Usage.check(app) } catch (e: Exception) { }
            }.start()
        } catch (e: Exception) { }
    }

    private fun openApp(tab: Int) {
        val i = Intent(this, MainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        i.putExtra("tab", tab)
        startActivity(i)
        requestHideSelf(0)
    }

    // ------------------------------------------------------------------ helpers

    private fun px(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun box(color: Int, radiusDp: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = px(radiusDp).toFloat()
        return g
    }
}
