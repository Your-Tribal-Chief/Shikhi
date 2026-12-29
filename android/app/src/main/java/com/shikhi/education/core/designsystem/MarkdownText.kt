package com.shikhi.education.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

/** Block types understood by [MarkdownText] (a deliberately small, safe subset). */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
}

object Markdown {
    private val displayMath = Regex("""(?<!\\)\\\[(.+?)\\]|\$\$(.+?)\$\$""", RegexOption.DOT_MATCHES_ALL)
    private val environment = Regex("""\\(begin|end)\{[^}]*\}""")
    private val rule = Regex("""(-{3,}|\*{3,}|_{3,})""")

    /** Puts every row of a (possibly multi-line) display formula on its own line as inline math. */
    private fun flattenDisplayMath(source: String): String = displayMath.replace(source) { m ->
        val body = environment.replace(m.groupValues[1] + m.groupValues[2], "").replace("&", "")
        val rows = body.split("\\\\").map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }
        rows.joinToString("\n", "\n", "\n") { "\$$it\$" }
    }

    fun parse(source: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val table = mutableListOf<List<String>>()
        fun flushTable() {
            if (table.isNotEmpty()) { blocks += MdBlock.Table(table.toList()); table.clear() }
        }
        for (raw in flattenDisplayMath(source).lines()) {
            val line = raw.trim()
            when {
                line.startsWith("|") -> {
                    val cells = line.trim('|').split('|').map { it.trim() }
                    if (cells.all { it.matches(Regex(":?-{2,}:?")) }) continue // header separator
                    table += cells
                }
                else -> {
                    flushTable()
                    when {
                        line.isEmpty() || rule.matches(line) -> Unit
                        line.startsWith("#### ") -> blocks += MdBlock.Heading(3, line.removePrefix("#### "))
                        line.startsWith("### ") -> blocks += MdBlock.Heading(3, line.removePrefix("### "))
                        line.startsWith("## ") -> blocks += MdBlock.Heading(2, line.removePrefix("## "))
                        line.startsWith("# ") -> blocks += MdBlock.Heading(1, line.removePrefix("# "))
                        line.startsWith("- ") || line.startsWith("* ") -> blocks += MdBlock.Bullet(line.drop(2))
                        else -> blocks += MdBlock.Paragraph(line)
                    }
                }
            }
        }
        flushTable()
        return blocks
    }

    /** **bold** and `$math$` spans. */
    fun inline(text: String): AnnotatedString = RichText.annotate(text)
}

@Composable
fun MarkdownText(source: String, modifier: Modifier = Modifier) {
    val blocks = Markdown.parse(source)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    Markdown.inline(block.text),
                    style = if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                is MdBlock.Bullet -> Row {
                    Text("•  ", style = MaterialTheme.typography.bodyLarge)
                    Text(Markdown.inline(block.text), style = MaterialTheme.typography.bodyLarge)
                }
                is MdBlock.Paragraph -> Text(Markdown.inline(block.text), style = MaterialTheme.typography.bodyLarge)
                is MdBlock.Table -> Column(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                        .padding(4.dp),
                ) {
                    block.rows.forEachIndexed { r, row ->
                        Row {
                            row.forEach { cell ->
                                Text(
                                    Markdown.inline(cell),
                                    style = if (r == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.width(120.dp).padding(6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
