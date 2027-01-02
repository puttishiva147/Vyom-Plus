package com.shiva.vyomplus.launcher

/*
 * Vyom+ Keyboard. Drawn on one canvas so that it answers instantly. What is typed goes only to the app being
 * typed in; the words kept for suggestions stay on this phone and never include password fields.
 */

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.graphics.toArgb
import com.shiva.vyomplus.VoiceController
import com.shiva.vyomplus.ui.Vx
import com.shiva.vyomplus.ui.onColor

private enum class Panel { LETTERS, SYMBOLS, MORE, HINDI, HINDI2, EMOJI, CLIPS, EDIT }

private class Key(val code: String, val label: String = code, val weight: Float = 1f, val alternates: List<String> = emptyList()) { val box = RectF() }

private val ALTERNATES = mapOf(
    "a" to "á à ä â ã @", "e" to "é è ë ê", "i" to "í ì ï î", "o" to "ó ò ö ô õ", "u" to "ú ù ü û", "n" to "ñ", "c" to "ç", "s" to "ś ß $",
    "." to ", ? ! : ; ' \" - … @", "0" to "° ⁰", "-" to "– — _ ~", "$" to "₹ € £ ¥ ¢", "?" to "¿", "!" to "¡",
).mapValues { it.value.split(' ') }

private val EMOJI = listOf(
    "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓 🧐 😕 😟 🙁 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 💩 🤡 👻 👽 🤖",
    "👍 👎 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 🖖 👋 🤝 🙏 ✍️ 💪 👏 🙌 👐 🤲 🤜 🤛 ✊ 👊 🫶 🫡 🫂 👶 🧒 👦 👧 🧑 👨 👩 🧓 👴 👵 👮 👷 💂 🕵️ 👳 🤵 👰 🤰 🙇 💁 🙅 🙆 🙋 🤦 🤷 💆 💇 🚶 🏃 💃 🕺 🧘",
    "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 🔥 ✨ 🌟 ⭐ 💫 💥 💯 💢 💦 💨 🎉 🎊 🎈 🎁 🎂 🍰 🏆 🥇 ⚽ 🏏 🏀 🎮 🎯 🎵 🎶 🎤 🎧 📱 💻 ⌚ 📷 📞 ✅ ❌ ❓ ❗ ⚠️ 🚫 ➡️ ⬅️ ⬆️ ⬇️",
    "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🦆 🦅 🦉 🐺 🐗 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🦀 🐠 🐬 🐳 🐘 🦒 🐄 🐐 🐕 🐈 🌵 🌲 🌳 🌴 🌱 🍀 🌸 🌹 🌺 🌻 🌼 🌞 🌝 🌚 🌙 🌈 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ 💧 🌊",
    "🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🥑 🍆 🥔 🥕 🌽 🌶️ 🥒 🥦 🧄 🧅 🥜 🍞 🥐 🧀 🍳 🥞 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍚 🍙 🍨 🍦 🍩 🍪 🍫 🍬 🍭 ☕ 🍵 🥤 🧃 🥛 🚗 🏍️ 🛵 🚲 🚌 🚆 ✈️ 🚀 🏠 🏫 🏥 🛕 🕌 ⛪",
    "🚗 🚕 🚙 🚌 🚎 🏎️ 🚓 🚑 🚒 🚐 🛻 🚚 🚛 🚜 🛵 🏍️ 🛺 🚲 🛴 🚨 🚆 🚇 🚊 🚉 ✈️ 🛫 🛬 🚁 🚀 🛸 ⛵ 🚤 🛳️ 🚢 ⚓ ⛽ 🚦 🚧 🗺️ 🗿 🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ ⛱️ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️ 🗻 🏕️ ⛺ 🏠 🏡 🏘️ 🏢 🏬 🏣 🏥 🏦 🏨 🏪 🏫 🛕 🕌 ⛪ 🕍 🌅 🌄 🌇 🌆 🌃 🌌",
    "💡 🔦 🕯️ 📱 📲 ☎️ 📞 💻 ⌨️ 🖥️ 🖨️ 🖱️ 💽 💾 💿 📀 📷 📸 📹 🎥 📺 📻 🎙️ ⏰ ⌚ ⏳ 🔋 🔌 💸 💵 💰 💳 💎 ⚖️ 🔧 🔨 🛠️ ⛏️ 🔩 ⚙️ 🧲 💣 🔪 🛡️ 🚬 ⚰️ 🔮 💈 🔭 🔬 💊 💉 🩺 🌡️ 🚽 🚿 🛁 🧼 🧽 🔑 🗝️ 🚪 🛋️ 🛏️ 🧸 🖼️ 🛍️ 🛒 🎁 🎈 🎀 📩 📨 📧 💌 📦 🏷️ 📪 📜 📄 📊 📈 📉 🗓️ 📅 📋 📁 📂 📰 📓 📕 📖 🔖 🔗 📎 📐 📏 📌 📍 ✂️ 🖊️ ✏️ 🔍 🔒 🔓",
    "🏁 🚩 🎌 🏴 🏳️ 🏳️‍🌈 🇮🇳 🇺🇸 🇬🇧 🇨🇦 🇦🇺 🇯🇵 🇨🇳 🇰🇷 🇫🇷 🇩🇪 🇮🇹 🇪🇸 🇷🇺 🇧🇷 🇿🇦 🇦🇪 🇸🇦 🇵🇰 🇧🇩 🇱🇰 🇳🇵 🇧🇹 🇲🇻 🇸🇬 🇲🇾 🇹🇭 🇮🇩 🇳🇿 ✔️ ☑️ 🔘 ⚪ ⚫ 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⬛ ⬜ 🔶 🔷 🔺 🔻 💠 ♠️ ♣️ ♥️ ♦️ 🎴 🀄 ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓ ☮️ ✝️ ☪️ 🕉️ ☸️ ✡️ ☯️ ☦️ ♻️ ⚜️ 🔱 ©️ ®️ ™️",
).map { it.split(' ') }

private val COMMON = ("the you and that for are with this have not but was can what your all will just how about they from know like good time when one would there been now " +
    "see get got out then here want come going need make today tomorrow thank thanks please sorry okay yes hello morning night love " +
    "hai haan nahi kya kar karo raha rahe rahi tha thi aap tum main hum mera tera apna kaise kahan kyun abhi phir bhi aur lekin accha theek bhai yaar " +
    "ghar kaam kal aaj baat bolo batao dekho chalo milte matlab wala wali kuch bahut thoda").split(' ')

private val SLIPS = ("teh:the adn:and nad:and hte:the taht:that thier:their recieve:receive dont:don't cant:can't wont:won't im:I'm ive:I've didnt:didn't doesnt:doesn't isnt:isn't " +
    "youre:you're thats:that's whats:what's plz:please pls:please wich:which becuase:because beacuse:because definately:definitely seperate:separate occured:occurred untill:until " +
    "tommorow:tomorrow tommorrow:tomorrow freind:friend beleive:believe wierd:weird alot:a\u00a0lot backround:background proper:proper nhi:nahi").split(' ').associate { it.substringBefore(':') to it.substringAfter(':').replace('\u00a0', ' ') }

/** The emoji sets are shown by drawn marks, not by emoji. */
private val EMOJI_MARKS = mapOf("🕘" to "clock", "😀" to "smile", "👍" to "thumb", "❤️" to "heart", "🐶" to "paw", "🍎" to "apple", "🚗" to "car", "💡" to "bulb", "🏁" to "flag")

class VyomKeyboard : InputMethodService() {
    private var keys: Board? = null
    private var voice: VoiceController? = null
    private val copied = ClipboardManager.OnPrimaryClipChangedListener { Clips.grab(this) }

    override fun onCreate() {
        super.onCreate()
        // The keyboard in use may read the clipboard at any time, so nothing copied is missed.
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(copied)
    }

    override fun onDestroy() {
        getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(copied)
        voice?.stop()
        super.onDestroy()
    }

    override fun onCreateInputView(): View = Board(this).also { keys = it }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keys?.start(info)
    }

    override fun onFinishInputView(finishingInput: Boolean) { voice?.stop(); currentInputConnection?.finishComposingText(); keys?.listening(false, null); keys?.stop(); super.onFinishInputView(finishingInput) }

    override fun onEvaluateFullscreenMode() = false

    override fun onUpdateSelection(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candidatesStart, candidatesEnd)
        keys?.moved()
    }

    fun speak() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            open(this, Intent(this, NamesActivity::class.java).putExtra("mic", true))
            return
        }
        val v = voice ?: VoiceController(
            this,
            // The words appear in the box as they are spoken.
            onPartial = { currentInputConnection?.setComposingText(it, 1); keys?.hearing(it) },
            onFinal = { heard -> currentInputConnection?.commitText(heard.first() + " ", 1); keys?.hearing("") },
            onLevel = {},
            onState = { on, problem -> keys?.listening(on, problem) },
            steady = true,
        ).also { voice = it }
        if (keys?.mic == true) { v.stop(); currentInputConnection?.finishComposingText(); keys?.listening(false, null) }
        else v.start(if (keys?.hindi == true) "hi-IN" else "en-IN")
    }
}

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class Board(private val ime: VyomKeyboard) : View(ime) {
    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val main = Handler(Looper.getMainLooper())
    private val words = ime.getSharedPreferences("vyomplus_words", Context.MODE_PRIVATE)

    private var panel = Panel.LETTERS
    private var shift = 0 // 0 off, 1 once, 2 locked
    private var shiftAt = 0L
    private var spaceAt = 0L
    private var secret = false
    private var action = EditorInfo.IME_ACTION_NONE
    private var suggestions = emptyList<String>()
    private var heard = ""
    var mic = false
        private set
    val hindi get() = panel == Panel.HINDI || panel == Panel.HINDI2

    // ---- auto-correction: the phone's spell checker, a few common slips, and swapped or doubled letters
    private var plain = false
    private var checked = ""
    private var better: String? = null
    private var undo: Pair<String, String>? = null
    private val refused = HashSet<String>()
    private var checker: android.view.textservice.SpellCheckerSession? = null

    private val spelled = object : android.view.textservice.SpellCheckerSession.SpellCheckerSessionListener {
        override fun onGetSuggestions(results: Array<out android.view.textservice.SuggestionsInfo>?) {}
        override fun onGetSentenceSuggestions(results: Array<out android.view.textservice.SentenceSuggestionsInfo>?) {
            val info = results?.firstOrNull()?.takeIf { it.suggestionsCount > 0 }?.getSuggestionsInfoAt(0) ?: return
            val typo = info.suggestionsAttributes and android.view.textservice.SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO != 0
            better = if (typo && info.suggestionsCount > 0) info.getSuggestionAt(0) else null
        }
    }

    private fun check(word: String) {
        if (!LP.keyCorrect || secret || plain || word.length < 3) return
        if (checker == null) checker = try {
            ime.getSystemService(android.view.textservice.TextServicesManager::class.java)?.newSpellCheckerSession(null, java.util.Locale.ENGLISH, spelled, false)
        } catch (e: Exception) { null }
        checked = word.lowercase(); better = null
        try { checker?.getSentenceSuggestions(arrayOf(android.view.textservice.TextInfo(word)), 3) } catch (e: Exception) {}
    }

    private fun correction(word: String): String? {
        val low = word.lowercase()
        if (low in refused || word.drop(1).any { it.isUpperCase() }) return null
        val fixed = SLIPS[low] ?: run {
            if (low.length < 3 || low in COMMON || words.getInt("w_$low", 0) >= 3) return null
            better?.takeIf { checked == low && kotlin.math.abs(it.length - low.length) <= 2 && !it.contains(' ') }
                ?: COMMON.firstOrNull { low.length >= 4 && slip(low, it) }
        } ?: return null
        return if (word.first().isUpperCase()) fixed.replaceFirstChar { it.uppercase() } else fixed
    }

    /** Two neighbouring letters swapped, or one letter typed twice. */
    private fun slip(typed: String, real: String): Boolean {
        if (typed.length == real.length) {
            val off = typed.indices.filter { typed[it] != real[it] }
            return off.size == 2 && off[1] == off[0] + 1 && typed[off[0]] == real[off[1]] && typed[off[1]] == real[off[0]]
        }
        return typed.length == real.length + 1 && (1 until typed.length).any { typed[it] == typed[it - 1] && typed.removeRange(it, it + 1) == real }
    }

    private var rows: List<List<Key>> = emptyList()
    private val toolbar = ArrayList<Key>()
    private var down: Key? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var slid = false
    private var choices: List<String> = emptyList()
    private var chosen = -1
    private var pressedAt = 0L
    private var released: Key? = null
    private var releasedAt = 0L
    private var emojiTab = 0
    private var scroll = 0f
    private var scrollable = 0f

    // ---- size and look

    private val bar get() = dp(46f)
    private val rowHigh get() = dp(52f) * LP.keyHeight / 100f
    private val numbers get() = LP.keyNumbers && (panel == Panel.LETTERS)
    private val tall get() = bar + rowHigh * (if (numbers) 5 else 4) + dp(8f)
    private val gutter: Float get() = if (LP.keySide == 0) 0f else width * .16f

    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension(MeasureSpec.getSize(widthSpec), tall.toInt())

    fun start(info: EditorInfo) {
        fun custom(argb: Int) = if (argb == 0) androidx.compose.ui.graphics.Color.Unspecified else androidx.compose.ui.graphics.Color(argb)
        Vx.mode = LP.themeMode; Vx.customBg = custom(LP.cBg); Vx.customPanel = custom(LP.cPanel); Vx.customText = custom(LP.cText); Vx.accent = LP.accentColor
        val kind = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        secret = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || (kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        action = if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) EditorInfo.IME_ACTION_NONE else info.imeOptions and EditorInfo.IME_MASK_ACTION
        panel = if (kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_PHONE || kind == InputType.TYPE_CLASS_DATETIME) Panel.SYMBOLS else Panel.LETTERS
        shift = 0
        undo = null
        plain = kind != InputType.TYPE_CLASS_TEXT || variation == InputType.TYPE_TEXT_VARIATION_URI || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        capitals()
        relayout()
        animateIn()
    }

    fun stop() { main.removeCallbacksAndMessages(null); down = null; choices = emptyList() }

    private var rise = 1f
    private fun animateIn() {
        if (!LP.anim) { rise = 1f; return }
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            interpolator = android.view.animation.DecelerateInterpolator(2f)
            addUpdateListener { rise = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    // ---- the keys

    private fun letters(text: String) = text.map { c -> Key(c.toString(), alternates = ALTERNATES[c.toString()].orEmpty()) }

    private fun layout(): List<List<Key>> {
        val back = Key("back", "⌫", 1.5f)
        val enter = Key("enter", when (action) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍"; EditorInfo.IME_ACTION_SEND -> "➤"; EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"; EditorInfo.IME_ACTION_DONE -> "✓"; else -> "⏎"
        }, 1.7f)
        fun bottom(switch: Key) = listOf(switch, Key("lang", "🌐", 1.1f), Key(",", alternates = listOf("'", "\"", ";")), Key("space", if (panel == Panel.HINDI || panel == Panel.HINDI2) "हिन्दी" else "Vyom+", 4f), Key(".", alternates = ALTERNATES["."].orEmpty()), enter)
        val symbols = Key("symbols", "?123", 1.5f)
        val abc = Key("abc", "ABC", 1.5f)
        return when (panel) {
            Panel.LETTERS -> listOfNotNull(
                if (numbers) "1234567890".map { Key(it.toString()) } else null,
                "qwertyuiop".mapIndexed { i, c -> Key(c.toString(), alternates = (if (numbers) emptyList() else listOf("${(i + 1) % 10}")) + ALTERNATES[c.toString()].orEmpty()) },
                letters("asdfghjkl"),
                listOf(Key("shift", if (shift == 2) "⇪" else "⇧", 1.5f)) + letters("zxcvbnm") + back,
                bottom(symbols),
            )
            Panel.SYMBOLS -> listOf(
                letters("1234567890"), letters("@#$%&-+()/"),
                listOf(Key("more", "=\\<", 1.5f)) + letters("*\"':;!?") + back,
                bottom(abc),
            )
            Panel.MORE -> listOf(
                letters("~`|•√π÷×¶∆"), letters("₹€£^°={}\\¥"),
                listOf(Key("symbols", "?123", 1.5f)) + letters("_<>[]©®") + back,
                bottom(abc),
            )
            Panel.HINDI -> listOf(
                "क ख ग घ च छ ज झ ट ठ".split(' ').map { Key(it) }, "ड ढ त थ द ध न प फ ब".split(' ').map { Key(it) },
                listOf(Key("hindi2", "अआ", 1.5f)) + "भ म य र ल व स ह".split(' ').map { Key(it) } + back,
                bottom(symbols),
            )
            Panel.HINDI2 -> listOf(
                "अ आ इ ई उ ऊ ए ऐ ओ औ".split(' ').map { Key(it) }, "ा ि ी ु ू े ै ो ौ ्".split(' ').map { Key(it) },
                listOf(Key("hindi1", "कख", 1.5f)) + "ं ँ ः ण श ष ड़ ढ़".split(' ').map { Key(it) } + back,
                bottom(symbols),
            )
            Panel.EDIT -> listOf(
                listOf(Key("selectall", "Select all"), Key("copy", "Copy"), Key("cut", "Cut"), Key("paste", "Paste")),
                listOf(Key("home", "⇤"), Key("up", "▲"), Key("end", "⇥"), Key("undo", "Undo")),
                listOf(Key("left", "◀"), Key("select", if (selecting) "Selecting" else "Select"), Key("right", "▶"), Key("redo", "Redo")),
                listOf(Key("abc", "ABC"), Key("down", "▼"), Key("words", "Del word"), Key("back", "⌫")),
            )
            Panel.EMOJI, Panel.CLIPS -> emptyList()
        }
    }

    private var selecting = false

    private fun relayout() { rows = layout(); scroll = 0f; requestLayout(); invalidate() }

    private fun place() {
        val left = if (LP.keySide == 2) gutter else 0f
        val span = width - gutter
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val unit = span / maxOf(total, if (panel == Panel.EDIT) total else 10f)
            var x = left + (span - unit * total) / 2
            val y = bar + r * rowHigh
            row.forEach { k -> k.box.set(x, y, x + unit * k.weight, y + rowHigh); x += unit * k.weight }
        }
        toolbar.clear()
        // While the microphone is on the bar stays put: a stop button and the words being heard.
        val tools = if (mic) listOf(Key("mic", "⏺"), Key("none", heard.ifEmpty { "Listening… speak now" }.takeLast(36), 5f))
        else if (heard.isNotEmpty() || suggestions.isNotEmpty() && panel != Panel.EMOJI && panel != Panel.CLIPS)
            listOf(Key("tools", "‹", .5f)) + (if (heard.isNotEmpty()) listOf(Key("none", heard, 5f)) else suggestions.map { Key("word:$it", it, 1.6f) })
        else listOf(Key("vani", "✦"), Key("emoji", "😊"), Key("clips", "📋"), Key("mic", if (mic) "⏺" else "🎤"), Key("edit", "✥"), Key("settings", "⚙"))
        var x = 0f
        val unit = width / tools.sumOf { it.weight.toDouble() }.toFloat()
        tools.forEach { k -> k.box.set(x, 0f, x + unit * k.weight, bar); x += unit * k.weight; toolbar.add(k) }
    }

    // ---- drawing

    private fun text(canvas: Canvas, label: String, box: RectF, size: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(size)
        var t = label
        if (paint.measureText(t) > box.width() - dp(6f)) t = t.take(paint.breakText(t, true, box.width() - dp(14f), null).coerceAtLeast(1)) + "…"
        canvas.drawText(t, box.centerX(), box.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    /** Line icons, drawn so that no key depends on an emoji font. */
    private fun icon(canvas: Canvas, name: String, cx: Float, cy: Float, color: Int): Boolean {
        val u = dp(11f)
        stroke.color = color; stroke.strokeWidth = dp(1.9f); paint.style = Paint.Style.FILL; paint.color = color
        val p = android.graphics.Path()
        fun m(x: Float, y: Float) = p.moveTo(cx + x * u, cy + y * u)
        fun l(x: Float, y: Float) = p.lineTo(cx + x * u, cy + y * u)
        fun ring(x: Float, y: Float, r: Float) = canvas.drawCircle(cx + x * u, cy + y * u, r * u, stroke)
        fun dot(x: Float, y: Float) = canvas.drawCircle(cx + x * u, cy + y * u, u * .11f, paint)
        fun round(a: Float, b: Float, c: Float, d: Float, r: Float) = canvas.drawRoundRect(cx + a * u, cy + b * u, cx + c * u, cy + d * u, r * u, r * u, stroke)
        when (name) {
            "emoji" -> { ring(0f, 0f, 1f); dot(-.35f, -.25f); dot(.35f, -.25f); canvas.drawArc(cx - u * .55f, cy - u * .45f, cx + u * .55f, cy + u * .55f, 30f, 120f, false, stroke) }
            "clips" -> { round(-.72f, -.75f, .72f, 1f, .2f); round(-.32f, -1f, .32f, -.55f, .12f); m(-.35f, 0f); l(.35f, 0f); m(-.35f, .45f); l(.2f, .45f) }
            "edit" -> { m(-1f, 0f); l(1f, 0f); m(0f, -1f); l(0f, 1f); m(-.7f, -.3f); l(-1f, 0f); l(-.7f, .3f); m(.7f, -.3f); l(1f, 0f); l(.7f, .3f); m(-.3f, -.7f); l(0f, -1f); l(.3f, -.7f); m(-.3f, .7f); l(0f, 1f); l(.3f, .7f) }
            "mic" -> { round(-.35f, -1f, .35f, .2f, .35f); canvas.drawArc(cx - u * .7f, cy - u * .7f, cx + u * .7f, cy + u * .55f, 0f, 180f, false, stroke); m(0f, .55f); l(0f, 1f) }
            "clock" -> { ring(0f, 0f, .95f); m(0f, -.55f); l(0f, 0f); l(.45f, .25f) }
            "smile" -> { ring(0f, 0f, .95f); dot(-.35f, -.3f); dot(.35f, -.3f); canvas.drawArc(cx - u * .5f, cy - u * .35f, cx + u * .5f, cy + u * .55f, 20f, 140f, false, stroke) }
            "thumb" -> { round(-1f, -.1f, -.55f, .9f, .1f); m(-.55f, 0f); l(-.1f, -.95f); l(.2f, -.8f); l(.05f, -.2f); l(.95f, -.2f); l(.7f, .9f); l(-.55f, .9f) }
            "heart" -> { p.moveTo(cx, cy + u * .85f); p.cubicTo(cx - u * 1.5f, cy - u * .1f, cx - u * .6f, cy - u * 1.2f, cx, cy - u * .35f); p.cubicTo(cx + u * .6f, cy - u * 1.2f, cx + u * 1.5f, cy - u * .1f, cx, cy + u * .85f) }
            "paw" -> { ring(0f, .4f, .42f); ring(-.75f, -.15f, .2f); ring(-.3f, -.65f, .2f); ring(.3f, -.65f, .2f); ring(.75f, -.15f, .2f) }
            "apple" -> { ring(0f, .2f, .72f); m(0f, -.52f); l(.1f, -.95f); m(.1f, -.75f); l(.55f, -.95f) }
            "car" -> { round(-1f, -.15f, 1f, .55f, .2f); m(-.7f, -.15f); l(-.4f, -.7f); l(.4f, -.7f); l(.7f, -.15f); ring(-.55f, .65f, .2f); ring(.55f, .65f, .2f) }
            "bulb" -> { ring(0f, -.25f, .65f); m(-.3f, .65f); l(.3f, .65f); m(-.22f, .95f); l(.22f, .95f) }
            "flag" -> { m(-.7f, 1f); l(-.7f, -.9f); l(.8f, -.9f); l(.45f, -.4f); l(.8f, .1f); l(-.7f, .1f) }
            // Vyom Vani's own mark: a V inside an orbit, with its spark.
            "vani" -> {
                paint.color = LP.accentColor.toArgb(); canvas.drawCircle(cx, cy, u * 1.3f, paint)
                stroke.color = onColor(LP.accentColor).toArgb(); stroke.strokeWidth = dp(2.4f)
                m(-.6f, -.45f); l(0f, .65f); l(.6f, -.45f); canvas.drawPath(p, stroke)
                paint.color = stroke.color; canvas.drawCircle(cx, cy - u * .55f, u * .17f, paint)
                return true
            }
            "side" -> { m(-1f, -.35f); l(1f, -.35f); l(.6f, -.75f); m(1f, .45f); l(-1f, .45f); l(-.6f, .85f) }
            "settings" -> { ring(0f, 0f, .36f); ring(0f, 0f, .8f); for (i in 0 until 8) { val a = i * Math.PI / 4; m(kotlin.math.cos(a).toFloat() * .82f, kotlin.math.sin(a).toFloat() * .82f); l(kotlin.math.cos(a).toFloat() * 1.08f, kotlin.math.sin(a).toFloat() * 1.08f) } }
            "hide" -> { m(-.7f, -.25f); l(0f, .4f); l(.7f, -.25f) }
            "back" -> { m(-1.15f, 0f); l(-.5f, -.7f); l(1.05f, -.7f); l(1.05f, .7f); l(-.5f, .7f); p.close(); m(-.1f, -.3f); l(.5f, .3f); m(.5f, -.3f); l(-.1f, .3f) }
            "shift", "caps" -> { m(0f, -.95f); l(.95f, .05f); l(.45f, .05f); l(.45f, .65f); l(-.45f, .65f); l(-.45f, .05f); l(-.95f, .05f); p.close(); if (name == "caps") { m(-.45f, 1f); l(.45f, 1f) } }
            "enter" -> { m(.85f, -.7f); l(.85f, .15f); l(-.85f, .15f); m(-.4f, -.3f); l(-.85f, .15f); l(-.4f, .6f) }
            "search" -> { ring(-.2f, -.2f, .65f); m(.28f, .28f); l(.9f, .9f) }
            "send" -> { m(-.9f, -.8f); l(1f, 0f); l(-.9f, .8f); l(-.5f, 0f); p.close(); m(-.5f, 0f); l(.3f, 0f) }
            "done" -> { m(-.8f, 0f); l(-.2f, .6f); l(.85f, -.55f) }
            "lang" -> { ring(0f, 0f, 1f); canvas.drawOval(cx - u * .45f, cy - u, cx + u * .45f, cy + u, stroke); m(-1f, 0f); l(1f, 0f) }
            else -> return false
        }
        canvas.drawPath(p, stroke)
        return true
    }

    private fun iconOf(k: Key): String? = when (k.code) {
        "emoji", "clips", "edit", "mic", "vani", "side", "settings", "hide", "back", "lang" -> k.code
        "shift" -> if (shift == 2) "caps" else "shift"
        "enter" -> when (action) { EditorInfo.IME_ACTION_SEARCH -> "search"; EditorInfo.IME_ACTION_SEND -> "send"; EditorInfo.IME_ACTION_DONE -> "done"; EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED -> "enter"; else -> null }
        else -> null
    }

    override fun onDraw(canvas: Canvas) {
        place()
        val ink = Vx.Ivory.toArgb()
        val accent = Vx.accent.toArgb()
        canvas.drawColor(Vx.Graphite.toArgb())
        // Glass: soft light in the accent colour behind keys that let it through.
        paint.style = Paint.Style.FILL
        paint.color = -1
        paint.shader = android.graphics.LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), intArrayOf(accent and 0x00FFFFFF or 0x40000000, 0x00000000, accent and 0x00FFFFFF or 0x2C000000), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        canvas.save()
        canvas.translate(0f, (1f - rise) * height * .25f)
        toolbar.forEach { k ->
            if (k === down) { paint.style = Paint.Style.FILL; paint.color = Vx.Ghost.toArgb(); canvas.drawRoundRect(k.box, dp(20f), dp(20f), paint) }
            if (!icon(canvas, iconOf(k).orEmpty(), k.box.centerX(), k.box.centerY(), if (k.code == "mic" && mic) accent else ink))
                text(canvas, k.label, k.box, if (k.code.startsWith("word:") || k.code == "none") 16f else 19f, ink)
        }
        val now = SystemClock.uptimeMillis()
        var moving = false
        rows.forEach { row ->
            row.forEach { k ->
                val box = RectF(k.box).apply { inset(dp(3f), dp(4f)) }
                // A key sinks under the finger and springs back.
                val pressed = k === down
                var give = 0f
                if (LP.anim && k === released && now - releasedAt < 140) { give = 1f - (now - releasedAt) / 140f; moving = true }
                if (pressed) give = 1f
                box.inset(box.width() * .05f * give, box.height() * .05f * give)
                val special = k.code.length > 1 && k.code != "space"
                paint.style = Paint.Style.FILL
                paint.color = when {
                    k.code == "enter" || (k.code == "shift" && shift > 0) || (k.code == "select" && selecting) -> accent
                    pressed -> 0x55FFFFFF
                    special -> 0x14FFFFFF
                    else -> 0x24FFFFFF
                }
                if (LP.keyBorders || special || k.code == "space" || pressed) {
                    val round = dp(LP.keyRound.toFloat())
                    canvas.drawRoundRect(box, round, round, paint)
                    // The light catching the top edge of the glass.
                    stroke.color = 0x2EFFFFFF; stroke.strokeWidth = dp(1f)
                    canvas.save(); canvas.clipRect(box.left, box.top, box.right, box.top + box.height() * .45f)
                    canvas.drawRoundRect(box, round, round, stroke)
                    canvas.restore()
                }
                // A ring of light spreads from the key just struck.
                if (LP.anim && k === released && now - releasedAt < 260) {
                    val t = (now - releasedAt) / 260f
                    canvas.save(); canvas.clipRect(box)
                    paint.color = accent and 0x00FFFFFF or (((1f - t) * 110).toInt() shl 24)
                    canvas.drawCircle(box.centerX(), box.centerY(), box.width() * (.2f + t * .8f), paint)
                    canvas.restore()
                    moving = true
                }
                val label = if (k.code.length == 1 && shift > 0 && panel == Panel.LETTERS) k.label.uppercase() else k.label
                val colour = if (k.code == "enter" || (k.code == "shift" && shift > 0) || (k.code == "select" && selecting)) onColor(Vx.accent).toArgb() else ink
                if (!icon(canvas, iconOf(k).orEmpty(), box.centerX(), box.centerY(), colour)) text(canvas, label, box, if (k.code == "space" || k.label.length > 2) 13f else 22f, colour)
                if (k.alternates.isNotEmpty() && k.code.length == 1 && panel == Panel.LETTERS && k.alternates[0][0].isDigit())
                    text(canvas, k.alternates[0], RectF(box.right - dp(14f), box.top, box.right, box.top + dp(16f)), 9f, Vx.Dim.toArgb())
            }
        }
        if (panel == Panel.EMOJI || panel == Panel.CLIPS) sheet(canvas, ink, accent)
        popup(canvas, ink, accent)
        canvas.restore()
        if (moving) postInvalidateOnAnimation()
    }

    private val cells = ArrayList<Pair<RectF, String>>()

    private fun clips(): List<String> = Clips.recent(ime)

    private fun sheet(canvas: Canvas, ink: Int, accent: Int) {
        cells.clear()
        val bottom = height - rowHigh - dp(8f)
        canvas.save()
        canvas.clipRect(0f, bar, width.toFloat(), bottom)
        if (panel == Panel.EMOJI) {
            val recent = words.getString("emoji", "").orEmpty().split(' ').filter { it.isNotEmpty() }
            val list = if (emojiTab == 0) recent.ifEmpty { EMOJI[0].take(24) } else EMOJI[emojiTab - 1]
            val cell = width / 8f
            list.forEachIndexed { i, e ->
                val box = RectF((i % 8) * cell, bar + (i / 8) * cell - scroll, (i % 8 + 1) * cell, bar + (i / 8 + 1) * cell - scroll)
                if (box.bottom > bar && box.top < bottom) { text(canvas, e, box, 25f, ink); cells.add(box to e) }
            }
            scrollable = maxOf(0f, ((list.size + 7) / 8) * cell - (bottom - bar))
        } else {
            val list = clips()
            val high = dp(52f)
            if (list.isEmpty()) text(canvas, "Copied text shows here", RectF(0f, bar, width.toFloat(), bar + high * 2), 14f, Vx.Dim.toArgb())
            list.forEachIndexed { i, value ->
                val box = RectF(dp(8f), bar + i * high - scroll, width - dp(8f), bar + (i + 1) * high - scroll - dp(6f))
                paint.style = Paint.Style.FILL; paint.color = Vx.Panel.toArgb()
                canvas.drawRoundRect(box, dp(14f), dp(14f), paint)
                text(canvas, value.replace('\n', ' '), box, 14f, ink)
                if (box.bottom > bar && box.top < bottom) cells.add(box to value)
            }
            scrollable = maxOf(0f, list.size * high - (bottom - bar))
        }
        canvas.restore()
        // The row under a sheet: back to letters, the emoji sets, and delete.
        val labels = if (panel == Panel.EMOJI) listOf("ABC", "🕘", "😀", "👍", "❤️", "🐶", "🍎", "🚗", "💡", "🏁", "⌫") else listOf("ABC", "⌫")
        val unit = width.toFloat() / labels.size
        labels.forEachIndexed { i, label ->
            val box = RectF(i * unit, bottom, (i + 1) * unit, height - dp(8f))
            if (panel == Panel.EMOJI && i == emojiTab + 1) { paint.style = Paint.Style.FILL; paint.color = accent; canvas.drawRoundRect(box, dp(14f), dp(14f), paint) }
            if (label == "⌫") icon(canvas, "back", box.centerX(), box.centerY(), ink) else (EMOJI_MARKS[label]?.let { icon(canvas, it, box.centerX(), box.centerY(), if (panel == Panel.EMOJI && i == emojiTab + 1) onColor(LP.accentColor).toArgb() else ink) }
                ?: false).let { drawn -> if (!drawn) text(canvas, label, box, if (label.length > 2) 14f else 18f, ink) }
            cells.add(box to "nav:$label")
        }
    }

    /** The letter shown above the finger, or the row of other characters after a hold. */
    private fun popup(canvas: Canvas, ink: Int, accent: Int) {
        val k = down ?: return
        if (k.code.length != 1 || secret) return
        val high = rowHigh
        if (choices.isEmpty()) {
            if (!LP.keyPreview) return
            val box = RectF(k.box.centerX() - dp(26f), k.box.top - high * .9f, k.box.centerX() + dp(26f), k.box.top)
            paint.style = Paint.Style.FILL; paint.color = Vx.Edge.toArgb()
            canvas.drawRoundRect(box, dp(14f), dp(14f), paint)
            text(canvas, if (shift > 0 && panel == Panel.LETTERS) k.label.uppercase() else k.label, box, 28f, ink)
            return
        }
        val each = dp(40f)
        val left = (k.box.centerX() - each / 2).coerceIn(0f, maxOf(0f, width - each * choices.size))
        choices.forEachIndexed { i, c ->
            val box = RectF(left + i * each, k.box.top - high, left + (i + 1) * each, k.box.top)
            paint.style = Paint.Style.FILL; paint.color = if (i == chosen) accent else Vx.Edge.toArgb()
            canvas.drawRoundRect(box, dp(10f), dp(10f), paint)
            text(canvas, c, box, 22f, if (i == chosen) onColor(Vx.accent).toArgb() else ink)
        }
    }

    // ---- touch

    private val hold = Runnable {
        val k = down ?: return@Runnable
        if (k.alternates.isNotEmpty()) { choices = k.alternates; chosen = 0; feel(); invalidate() }
    }
    private val repeat: Runnable = object : Runnable {
        override fun run() {
            val k = down ?: return
            slid = true
            press(k)
            main.postDelayed(this, if (SystemClock.uptimeMillis() - pressedAt > 1500) 25 else 55)
        }
    }

    private fun at(x: Float, y: Float): Key? = (if (y < bar) toolbar.firstOrNull { it.box.contains(x, y) } else null)
        ?: rows.asSequence().flatten().firstOrNull { it.box.contains(x, y) }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // A second finger commits the first key at once, so fast two-thumb typing loses nothing.
        val index = event.actionIndex
        val x = event.getX(index)
        val y = event.getY(index)
        val sheetOpen = (panel == Panel.EMOJI || panel == Panel.CLIPS) && y >= bar
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                down?.let { if (!slid && it.code.length == 1) press(it) }
                main.removeCallbacks(hold); main.removeCallbacks(repeat)
                downX = x; downY = y; lastX = x; slid = false; choices = emptyList()
                pressedAt = SystemClock.uptimeMillis()
                down = if (sheetOpen) null else at(x, y)
                down?.let { k ->
                    feel()
                    if (k.code == "back") main.postDelayed(repeat, 350)
                    else if (k.code in setOf("left", "right", "up", "down")) main.postDelayed(repeat, 300)
                    else main.postDelayed(hold, LP.keyHold.toLong())
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val mx = event.getX(0)
                val my = event.getY(0)
                val k = down
                if (choices.isNotEmpty() && k != null) {
                    val each = dp(40f)
                    val left = (k.box.centerX() - each / 2).coerceIn(0f, maxOf(0f, width - each * choices.size))
                    chosen = ((mx - left) / each).toInt().coerceIn(0, choices.size - 1)
                } else if (k?.code == "space" && kotlin.math.abs(mx - lastX) > dp(if (slid) 11f else 22f)) {
                    // Sliding along the space bar moves the cursor.
                    slid = true
                    main.removeCallbacks(hold)
                    send(if (mx > lastX) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
                    lastX = mx
                    feel()
                } else if (k?.code == "back" && downX - mx > dp(36f)) {
                    // Sliding left from delete takes away a word at a time.
                    main.removeCallbacks(repeat)
                    slid = true
                    if (lastX - mx > dp(36f)) { deleteWord(); lastX = mx; feel() }
                } else if ((panel == Panel.EMOJI || panel == Panel.CLIPS) && k == null && downY >= bar) {
                    if (kotlin.math.abs(my - downY) > dp(8f)) slid = true
                    if (slid) { scroll = (scroll + (downY - my)).coerceIn(0f, scrollable); downY = my }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                main.removeCallbacks(hold); main.removeCallbacks(repeat)
                val k = down
                if (choices.isNotEmpty() && k != null) type(choices.getOrElse(chosen) { choices[0] })
                else if (k != null && !slid) {
                    // A swipe down on the top row of tools hides the keyboard.
                    press(k)
                } else if (k == null && !slid && sheetOpen) cells.lastOrNull { it.first.contains(x, y) }?.let { pick(it.second) }
                released = k; releasedAt = SystemClock.uptimeMillis()
                down = null; choices = emptyList()
            }
            MotionEvent.ACTION_CANCEL -> { main.removeCallbacksAndMessages(null); down = null; choices = emptyList() }
        }
        invalidate()
        return true
    }

    private fun feel() {
        if (LP.keyVibrate) orbBuzz(ime, 1)
        if (LP.keySound) ime.getSystemService(AudioManager::class.java).playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
    }

    // ---- what the keys do

    private fun send(code: Int, meta: Int = 0) {
        val c = ime.currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val held = meta or (if (selecting) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0)
        c.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, held))
        c.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, held))
    }

    private fun type(value: String) {
        val c = ime.currentInputConnection ?: return
        val out = if (shift > 0 && panel == Panel.LETTERS) value.uppercase() else value
        undo = null
        if (out.length == 1 && out[0] in " .,!?\n") {
            val word = current()
            val fixed = if (LP.keyCorrect && !secret && !plain && panel == Panel.LETTERS && word.isNotEmpty()) correction(word) else null
            if (fixed != null && fixed != word) {
                c.deleteSurroundingText(word.length, 0); c.commitText(fixed, 1)
                undo = word to fixed + out
            }
            learn()
        }
        c.commitText(out, 1)
        if (shift == 1) { shift = 0; rows = layout() }
    }

    private fun press(k: Key) {
        val c = ime.currentInputConnection
        when (k.code) {
            "shift" -> {
                val now = SystemClock.uptimeMillis()
                shift = when { shift == 2 -> 0; shift == 1 && now - shiftAt < 350 -> 2; shift == 1 -> 0; else -> 1 }
                shiftAt = now
                rows = layout()
            }
            "back" -> {
                val last = undo
                undo = null
                // Deleting straight after a correction brings back what was typed, and leaves it alone from then on.
                if (last != null && c?.getTextBeforeCursor(last.second.length, 0)?.toString() == last.second) {
                    c.deleteSurroundingText(last.second.length, 0); c.commitText(last.first + last.second.last(), 1)
                    refused.add(last.first.lowercase())
                } else if (!c?.getSelectedText(0).isNullOrEmpty()) c?.commitText("", 1) else send(KeyEvent.KEYCODE_DEL)
            }
            "enter" -> {
                learn()
                if (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) send(KeyEvent.KEYCODE_ENTER)
                else c?.performEditorAction(action)
            }
            "space" -> {
                val now = SystemClock.uptimeMillis()
                val before = c?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                if (LP.keyPeriod && now - spaceAt < 500 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                    c?.deleteSurroundingText(1, 0); c?.commitText(". ", 1)
                } else type(" ")
                spaceAt = now
            }
            "symbols" -> { panel = Panel.SYMBOLS; relayout() }
            "more" -> { panel = Panel.MORE; relayout() }
            "abc", "tools" -> { if (k.code == "tools") { suggestions = emptyList(); heard = "" } else { panel = Panel.LETTERS; selecting = false; relayout() } }
            "lang" -> { panel = if (panel == Panel.HINDI || panel == Panel.HINDI2) Panel.LETTERS else Panel.HINDI; relayout() }
            "hindi1" -> { panel = Panel.HINDI; relayout() }
            "hindi2" -> { panel = Panel.HINDI2; relayout() }
            "emoji" -> { panel = Panel.EMOJI; suggestions = emptyList(); relayout() }
            "clips" -> { Clips.grab(ime); panel = Panel.CLIPS; suggestions = emptyList(); relayout() }
            "edit" -> { panel = if (panel == Panel.EDIT) Panel.LETTERS else Panel.EDIT; relayout() }
            "mic" -> ime.speak()
            "vani" -> { val service = VyomPlusA11y.instance; if (service == null) toast(ime, "Vyom Vani needs Vyom+ Navigation") else { ime.requestHideSelf(0); Vani.show(service) } }
            "side" -> { LP.putInt("keySide", (LP.keySide + 1) % 3) }
            "settings" -> open(ime, Intent(ime, HomeActivity::class.java).putExtra("vani_open", "settings"))
            "hide" -> ime.requestHideSelf(0)
            "selectall" -> c?.performContextMenuAction(android.R.id.selectAll)
            "copy" -> c?.performContextMenuAction(android.R.id.copy)
            "cut" -> c?.performContextMenuAction(android.R.id.cut)
            "paste" -> c?.performContextMenuAction(android.R.id.paste)
            "undo" -> c?.performContextMenuAction(android.R.id.undo)
            "redo" -> c?.performContextMenuAction(android.R.id.redo)
            "select" -> { selecting = !selecting; rows = layout() }
            "left" -> send(KeyEvent.KEYCODE_DPAD_LEFT)
            "right" -> send(KeyEvent.KEYCODE_DPAD_RIGHT)
            "up" -> send(KeyEvent.KEYCODE_DPAD_UP)
            "down" -> send(KeyEvent.KEYCODE_DPAD_DOWN)
            "home" -> send(KeyEvent.KEYCODE_MOVE_HOME)
            "end" -> send(KeyEvent.KEYCODE_MOVE_END)
            "words" -> deleteWord()
            "none" -> {}
            else -> if (k.code.startsWith("word:")) {
                val word = k.code.removePrefix("word:")
                val typed = current()
                c?.deleteSurroundingText(typed.length, 0)
                c?.commitText("$word ", 1)
                suggestions = emptyList()
            } else type(k.code)
        }
        invalidate()
    }

    private fun pick(value: String) {
        val c = ime.currentInputConnection
        when {
            value == "nav:ABC" -> { panel = Panel.LETTERS; relayout() }
            value == "nav:⌫" -> send(KeyEvent.KEYCODE_DEL)
            value.startsWith("nav:") -> { emojiTab = listOf("🕘", "😀", "👍", "❤️", "🐶", "🍎", "🚗", "💡", "🏁").indexOf(value.removePrefix("nav:")).coerceAtLeast(0); scroll = 0f }
            panel == Panel.EMOJI -> {
                c?.commitText(value, 1)
                val recent = listOf(value) + words.getString("emoji", "").orEmpty().split(' ').filter { it.isNotEmpty() && it != value }
                words.edit().putString("emoji", recent.take(32).joinToString(" ")).apply()
            }
            else -> c?.commitText(value, 1)
        }
        feel()
    }

    private fun deleteWord() {
        val c = ime.currentInputConnection ?: return
        val before = c.getTextBeforeCursor(60, 0)?.toString().orEmpty()
        val cut = Regex("\\S+\\s*$|\\s+$").find(before)?.value?.length ?: 1
        c.deleteSurroundingText(cut, 0)
    }

    // ---- suggestions

    private fun current(): String = ime.currentInputConnection?.getTextBeforeCursor(30, 0)?.toString().orEmpty().takeLastWhile { it.isLetter() || it == '\'' }

    private fun learn() {
        if (secret) return
        val word = current().lowercase()
        if (word.length !in 3..20) return
        words.edit().putInt("w_$word", words.getInt("w_$word", 0) + 1).apply()
    }

    fun moved() {
        if (secret || panel != Panel.LETTERS) { suggestions = emptyList() } else {
            val typed = current()
            val low = typed.lowercase()
            if (low != checked) check(typed)
            suggestions = if (!LP.keySuggest || low.isEmpty()) emptyList() else {
                val mine = words.all.entries.filter { it.key.startsWith("w_$low") }.sortedByDescending { it.value as? Int ?: 0 }.map { it.key.removePrefix("w_") }
                (mine + COMMON.filter { it.startsWith(low) }).distinct().filter { it != low }.take(3)
                    .map { if (typed.first().isUpperCase()) it.replaceFirstChar { c -> c.uppercase() } else it }
            }
        }
        capitals()
        invalidate()
    }

    private fun capitals() {
        if (shift == 2 || !LP.keyCaps || panel != Panel.LETTERS) return
        val info = ime.currentInputEditorInfo ?: return
        val want = if (!secret && (ime.currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0) 1 else 0
        if (want != shift) { shift = want; rows = layout() }
    }

    fun hearing(text: String) { heard = text; rows = layout(); invalidate() }
    fun listening(on: Boolean, problem: String?) {
        mic = on
        heard = ""
        if (problem != null) toast(ime, problem)
        rows = layout()
        invalidate()
    }
}
