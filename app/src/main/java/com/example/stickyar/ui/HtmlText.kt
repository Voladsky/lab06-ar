package com.example.stickyar.ui

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.text.style.URLSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat

fun htmlToAnnotatedString(html: String): AnnotatedString {
    val spanned = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
    return spanned.toAnnotatedString()
}

private fun Spanned.toAnnotatedString(): AnnotatedString {
    val source = this
    return buildAnnotatedString {
        append(source)                       // was: append(toString())
        source.getSpans(0, source.length, StyleSpan::class.java).forEach { span ->
            val style = span.style
            val spanStyle = SpanStyle(
                fontWeight = if (style and Typeface.BOLD != 0) FontWeight.Bold else null,
                fontStyle  = if (style and Typeface.ITALIC != 0) FontStyle.Italic else null
            )
            val start = source.getSpanStart(span).coerceAtLeast(0)
            val end   = source.getSpanEnd(span).coerceAtMost(source.length)
            if (start < end) addStyle(spanStyle, start, end)
        }
        source.getSpans(0, source.length, UnderlineSpan::class.java).forEach { span ->
            val start = source.getSpanStart(span).coerceAtLeast(0)
            val end   = source.getSpanEnd(span).coerceAtMost(source.length)
            if (start < end) addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
        }
        source.getSpans(0, source.length, ForegroundColorSpan::class.java).forEach { span ->
            val start = source.getSpanStart(span).coerceAtLeast(0)
            val end   = source.getSpanEnd(span).coerceAtMost(source.length)
            if (start < end) addStyle(SpanStyle(color = Color(span.foregroundColor)), start, end)
        }
        source.getSpans(0, source.length, RelativeSizeSpan::class.java).forEach { span ->
            val start = source.getSpanStart(span).coerceAtLeast(0)
            val end   = source.getSpanEnd(span).coerceAtMost(source.length)
            if (start < end) addStyle(SpanStyle(fontSize = 14.sp * span.sizeChange), start, end)
        }
        source.getSpans(0, source.length, URLSpan::class.java).forEach { span ->
            val start = source.getSpanStart(span).coerceAtLeast(0)
            val end   = source.getSpanEnd(span).coerceAtMost(source.length)
            if (start < end) addStyle(
                SpanStyle(color = Color(0xFF2456A6), textDecoration = TextDecoration.Underline),
                start, end
            )
        }
    }
}
