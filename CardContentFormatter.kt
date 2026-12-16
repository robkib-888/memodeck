package com.memodeck.flashcards.util

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.text.style.StyleSpan
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.core.text.HtmlCompat
import java.io.File

data class Rendered(
    val text: AnnotatedString,
    val images: List<String>,
    val sounds: List<String>
)

object CardContentFormatter {
    private val imgRe = Regex("<img[^>]*?src\\s*=\\s*[\"']?([^\"'>\\s]+)[^>]*>", RegexOption.IGNORE_CASE)
    private val soundRe = Regex("\\[sound:([^\\]]+)]")
    private val styleRe = Regex(
        "<(style|script)[^>]*>.*?</\\1>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun mediaDir(context: Context): File = File(context.filesDir, "apkg_media")

    fun plain(html: String): String = render(html).text.text

    fun render(html: String): Rendered {
        val images = imgRe.findAll(html).map { Uri.decode(it.groupValues[1]) }.toList()
        val sounds = soundRe.findAll(html).map { it.groupValues[1] }.toList()
        val cleaned = html.replace(styleRe, "").replace(imgRe, "").replace(soundRe, "")
        val spanned = HtmlCompat.fromHtml(cleaned, HtmlCompat.FROM_HTML_MODE_COMPACT)
        val raw = spanned.toString()
        var end = raw.length
        while (end > 0 && raw[end - 1].isWhitespace()) end--
        val text = buildAnnotatedString {
            append(raw.substring(0, end))
            spanned.getSpans(0, spanned.length, StyleSpan::class.java).forEach { sp ->
                val st = spanned.getSpanStart(sp)
                val en = spanned.getSpanEnd(sp).coerceAtMost(end)
                if (st in 0 until en) {
                    when (sp.style) {
                        Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), st, en)
                        Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), st, en)
                        Typeface.BOLD_ITALIC -> addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), st, en
                        )
                    }
                }
            }
        }
        return Rendered(text, images, sounds)
    }
}
