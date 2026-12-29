package com.shikhi.education

import com.shikhi.education.core.designsystem.MathFormat
import com.shikhi.education.core.designsystem.RichText
import org.junit.Assert.assertEquals
import org.junit.Test

class MathFormatTest {
    private fun d(s: String) = MathFormat.debugString(s)

    @Test fun `plain text is untouched`() {
        assertEquals("ভর একটি মৌলিক রাশি", d("ভর একটি মৌলিক রাশি"))
    }

    @Test fun `superscripts and subscripts`() {
        assertEquals("E = mc^(2)", d("\$E = mc^2\$"))
        assertEquals("H_(2)O", d("\$H_2O\$"))
        assertEquals("10^(-6) m", d("\$10^{-6}\$ m"))
        assertEquals("MLT^(-2)", d("\$MLT^{-2}\$"))
        assertEquals("v_(0)^(2)", d("\$v_0^2\$"))
    }

    @Test fun `fractions roots and symbols`() {
        assertEquals("a/b", d("\$\\frac{a}{b}\$"))
        assertEquals("F/(ma)", d("\$\\frac{F}{ma}\$"))
        assertEquals("√(x+1)", d("\$\\sqrt{x+1}\$"))
        assertEquals("√2", d("\$\\sqrt 2\$"))
        // Spaces are kept as written (readable "F = ma"), unlike real LaTeX which ignores them.
        assertEquals("Δ x × λ ≥ π", d("\$\\Delta x \\times \\lambda \\geq \\pi\$"))
        assertEquals("30°", d("\$30^\\circ\$"))
        assertEquals("F = 10 N", d("\$F = 10 \\text{N}\$"))
    }

    @Test fun `unknown commands are kept and unclosed dollars stay literal`() {
        assertEquals("\\foo x", d("\$\\foo x\$"))
        assertEquals("দাম $5 মাত্র", d("দাম \\$5 মাত্র"))
        assertEquals("only $ one", d("only $ one"))
    }

    @Test fun `bold and math together`() {
        assertEquals("সূত্র: F = ma এবং a = v/t", RichText.annotate("**সূত্র:** \$F = ma\$ এবং \$a = \\frac{v}{t}\$").text)
    }

    @Test fun `fractions stay unambiguous`() {
        assertEquals("3/18", d("$\\frac{3}{18}$"))
        assertEquals("2 1/3", d("$2\\frac{1}{3}$"))
        assertEquals("1/(2a)", d("$\\frac{1}{2a}$"))
        assertEquals("(a+b)/2", d("$\\frac{a+b}{2}$"))
    }

    @Test fun `display math over several lines becomes readable rows`() {
        val blocks = com.shikhi.education.core.designsystem.Markdown.parse("ক\n\\[\n\\begin{aligned}\nx &= \\frac{1}{6} \\\\\ny &= 2\n\\end{aligned}\n\\]\n---\nখ")
        val text = blocks.map { d((it as com.shikhi.education.core.designsystem.MdBlock.Paragraph).text) }
        assertEquals(listOf("ক", "x = 1/6", "y = 2", "খ"), text)
        assertEquals("a = 2/9", d("\\[a = \\frac{2}{9}\\]"))
    }
}
