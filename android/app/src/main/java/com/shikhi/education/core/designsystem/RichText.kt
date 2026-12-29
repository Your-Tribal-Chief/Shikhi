package com.shikhi.education.core.designsystem

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/**
 * Renders a practical subset of LaTeX math written between `$…$` (or `$$…$$`, `\(…\)`):
 * superscripts/subscripts, \frac, \sqrt, \text, Greek letters, common operators and arrows,
 * \vec / \overline accents. Unknown commands are shown as written, never dropped.
 */
object MathFormat {
    enum class Script { NORMAL, SUP, SUB }
    data class Run(val text: String, val script: Script)

    sealed interface Segment {
        data class Plain(val text: String) : Segment
        data class Math(val runs: List<Run>) : Segment
    }

    private val symbols = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "Gamma" to "Γ", "delta" to "δ", "Delta" to "Δ",
        "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η", "theta" to "θ", "Theta" to "Θ",
        "lambda" to "λ", "Lambda" to "Λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "Pi" to "Π",
        "rho" to "ρ", "sigma" to "σ", "Sigma" to "Σ", "tau" to "τ", "phi" to "φ", "varphi" to "φ", "Phi" to "Φ",
        "chi" to "χ", "psi" to "ψ", "Psi" to "Ψ", "omega" to "ω", "Omega" to "Ω",
        "times" to "×", "div" to "÷", "pm" to "±", "mp" to "∓", "cdot" to "·", "ast" to "∗",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈",
        "equiv" to "≡", "propto" to "∝", "sim" to "∼", "infty" to "∞",
        "rightarrow" to "→", "to" to "→", "leftarrow" to "←", "Rightarrow" to "⇒", "Leftarrow" to "⇐",
        "leftrightarrow" to "↔", "rightleftharpoons" to "⇌", "uparrow" to "↑", "downarrow" to "↓",
        "degree" to "°", "circ" to "∘", "angle" to "∠", "triangle" to "△", "parallel" to "∥", "perp" to "⊥",
        "sum" to "Σ", "prod" to "Π", "int" to "∫", "oint" to "∮", "partial" to "∂", "nabla" to "∇",
        "therefore" to "∴", "because" to "∵", "in" to "∈", "notin" to "∉", "cup" to "∪", "cap" to "∩",
        "subset" to "⊂", "subseteq" to "⊆", "emptyset" to "∅", "forall" to "∀", "exists" to "∃",
        "%" to "%", "$" to "$", "{" to "{", "}" to "}", "_" to "_", "&" to "&", "#" to "#",
        "," to " ", ";" to " ", ":" to " ", "!" to "", "quad" to "  ", "qquad" to "    ", " " to " ",
        "left" to "", "right" to "", "displaystyle" to "", "limits" to "",
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "cot" to "cot", "sec" to "sec", "csc" to "cosec",
        "log" to "log", "ln" to "ln", "lim" to "lim", "max" to "max", "min" to "min",
    )
    private val textCommands = setOf("text", "mathrm", "mathbf", "mathit", "operatorname", "textbf", "rm", "mbox")
    private val accents = mapOf("vec" to "⃗", "overline" to "̅", "bar" to "̄", "hat" to "̂", "dot" to "̇")

    /** Splits text into plain and math segments. Unclosed delimiters are treated as plain text. */
    fun segments(text: String): List<Segment> {
        val out = mutableListOf<Segment>()
        val plain = StringBuilder()
        var i = 0
        while (i < text.length) {
            val (open, close) = when {
                text.startsWith("$$", i) -> "$$" to "$$"
                text[i] == '$' && (i == 0 || text[i - 1] != '\\') -> "$" to "$"
                text.startsWith("\\(", i) -> "\\(" to "\\)"
                text.startsWith("\\[", i) -> "\\[" to "\\]"
                else -> null to null
            }
            if (open != null && close != null) {
                val end = text.indexOf(close, i + open.length)
                if (end > i + open.length - 1 && end != -1) {
                    if (plain.isNotEmpty()) { out += Segment.Plain(plain.toString()); plain.clear() }
                    out += Segment.Math(parseMath(text.substring(i + open.length, end)))
                    i = end + close.length
                    continue
                }
            }
            if (text[i] == '\\' && i + 1 < text.length && text[i + 1] == '$') { plain.append('$'); i += 2; continue }
            plain.append(text[i])
            i++
        }
        if (plain.isNotEmpty()) out += Segment.Plain(plain.toString())
        return out
    }

    fun parseMath(src: String): List<Run> {
        val runs = mutableListOf<Run>()
        Parser(src, runs).render(Script.NORMAL)
        return merge(runs)
    }

    private fun merge(runs: List<Run>): List<Run> {
        val out = mutableListOf<Run>()
        for (r in runs) {
            if (r.text.isEmpty()) continue
            val last = out.lastOrNull()
            if (last != null && last.script == r.script) out[out.size - 1] = Run(last.text + r.text, r.script) else out += r
        }
        return out
    }

    private class Parser(val s: String, val out: MutableList<Run>) {
        var i = 0

        fun render(script: Script, untilBrace: Boolean = false) {
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '}' && untilBrace -> { i++; return }
                    c == '{' -> { i++; render(script, untilBrace = true) }
                    c == '}' -> i++
                    c == '^' || c == '_' -> {
                        i++
                        val target = if (c == '^') Script.SUP else Script.SUB
                        val effective = if (script == Script.NORMAL) target else script
                        if (s.startsWith("\\circ", i)) { i += 5; out += Run("°", script); continue }
                        if (s.startsWith("{\\circ}", i)) { i += 7; out += Run("°", script); continue }
                        renderArgument(effective)
                    }
                    c == '\\' -> command(script)
                    else -> { out += Run(c.toString(), script); i++ }
                }
            }
        }

        /** Renders one argument: a {group}, a \command, or a single character. */
        fun renderArgument(script: Script) {
            while (i < s.length && s[i] == ' ') i++
            if (i >= s.length) return
            when (s[i]) {
                '{' -> { i++; render(script, untilBrace = true) }
                '\\' -> command(script)
                else -> { out += Run(s[i].toString(), script); i++ }
            }
        }

        /** Captures an argument's rendered runs separately. */
        fun capture(script: Script): List<Run> {
            val sub = mutableListOf<Run>()
            val p = Parser(s, sub).also { it.i = i }
            p.renderArgument(script)
            i = p.i
            return sub
        }

        fun rawGroup(): String {
            while (i < s.length && s[i] == ' ') i++
            if (i >= s.length) return ""
            if (s[i] != '{') return s[i++].toString()
            var depth = 0
            val start = i + 1
            while (i < s.length) {
                if (s[i] == '{') depth++
                if (s[i] == '}') { depth--; if (depth == 0) { i++; return s.substring(start, i - 1) } }
                i++
            }
            return s.substring(start)
        }

        fun command(script: Script) {
            i++ // backslash
            if (i >= s.length) { out += Run("\\", script); return }
            val name = if (s[i].isLetter()) {
                val start = i
                while (i < s.length && s[i].isLetter()) i++
                s.substring(start, i)
            } else {
                s[i++].toString()
            }
            when {
                name == "frac" || name == "dfrac" || name == "tfrac" -> {
                    val num = capture(script)
                    val den = capture(script)
                    val numText = num.joinToString("") { it.text }
                    val denText = den.joinToString("") { it.text }
                    val wrapNum = numText.length > 1 && !numText.all { it.isLetterOrDigit() || it == '.' }
                    // 3/18 is clear, but 1/(2a) would be ambiguous without brackets.
                    val wrapDen = denText.length > 1 && !denText.all { it.isDigit() || it == '.' }
                    // Mixed numbers: 2\frac{1}{3} must read "2 1/3", never "21/3".
                    if (out.lastOrNull()?.text?.lastOrNull()?.isLetterOrDigit() == true) out += Run(" ", script)
                    if (wrapNum) out += Run("(", script)
                    out += num
                    if (wrapNum) out += Run(")", script)
                    out += Run("/", script)
                    if (wrapDen) out += Run("(", script)
                    out += den
                    if (wrapDen) out += Run(")", script)
                    if (i < s.length && s[i].isLetterOrDigit()) out += Run(" ", script)
                }
                name == "sqrt" -> {
                    while (i < s.length && s[i] == ' ') i++
                    if (i < s.length && s[i] == '[') {
                        val end = s.indexOf(']', i)
                        if (end > i) { out += Run(s.substring(i + 1, end), Script.SUP); i = end + 1 }
                    }
                    val arg = capture(script)
                    val wrap = arg.sumOf { it.text.length } > 1
                    out += Run(if (wrap) "√(" else "√", script)
                    out += arg
                    if (wrap) out += Run(")", script)
                }
                name in textCommands -> out += Run(rawGroup(), script)
                name in accents -> {
                    val arg = capture(script)
                    out += arg
                    out += Run(accents.getValue(name), script)
                }
                name == "\\" -> out += Run(" ", script)
                symbols.containsKey(name) -> out += Run(symbols.getValue(name), script)
                else -> out += Run("\\" + name, script) // unknown: show as written
            }
        }
    }

    /** Plain-text approximation (used in tests and accessibility): x^(2), H_(2)O. */
    fun debugString(text: String): String = segments(text).joinToString("") { seg ->
        when (seg) {
            is Segment.Plain -> seg.text
            is Segment.Math -> seg.runs.joinToString("") {
                when (it.script) {
                    Script.NORMAL -> it.text
                    Script.SUP -> "^(${it.text})"
                    Script.SUB -> "_(${it.text})"
                }
            }
        }
    }
}

/** Builds an AnnotatedString with **bold** and `$math$` support. */
object RichText {
    private val supStyle = SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.72.em)
    private val subStyle = SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.72.em)

    fun annotate(text: String, mathColor: Color = Color.Unspecified): AnnotatedString = buildAnnotatedString {
        var bold = false
        for (seg in MathFormat.segments(text)) {
            when (seg) {
                is MathFormat.Segment.Plain -> {
                    val parts = seg.text.split("**")
                    parts.forEachIndexed { idx, part ->
                        if (idx > 0) bold = !bold
                        if (bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
                    }
                }
                is MathFormat.Segment.Math -> withStyle(SpanStyle(color = mathColor)) {
                    seg.runs.forEach { run ->
                        when (run.script) {
                            MathFormat.Script.NORMAL -> append(run.text)
                            MathFormat.Script.SUP -> withStyle(supStyle) { append(run.text) }
                            MathFormat.Script.SUB -> withStyle(subStyle) { append(run.text) }
                        }
                    }
                }
            }
        }
    }
}

/** Text with **bold** and LaTeX-style math support. */
@Composable
fun RichTextView(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    val annotated = remember(text) { RichText.annotate(text) }
    Text(annotated, modifier = modifier, style = style, color = color, maxLines = maxLines)
}
