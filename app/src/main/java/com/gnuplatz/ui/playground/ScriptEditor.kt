package com.gnuplatz.ui.playground

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class SyntaxColors(
    val comment: Color,
    val string: Color,
    val number: Color,
    val command: Color,
    val keyword: Color,
    val function: Color,
    val errorLine: Color,
)

private class GnuplotVisualTransformation(
    private val tokens: List<SyntaxToken>,
    private val errorSpan: LineSpan?,
    private val colors: SyntaxColors,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val builder = AnnotatedString.Builder(text)
        errorSpan?.let { span ->
            if (span.end > span.start && span.start < text.length) {
                builder.addStyle(
                    SpanStyle(background = colors.errorLine),
                    span.start.coerceIn(0, text.length),
                    span.end.coerceIn(0, text.length),
                )
            }
        }
        for (token in tokens) {
            if (token.start >= text.length) continue
            val end = token.end.coerceAtMost(text.length)
            if (end <= token.start) continue
            val style = when (token.type) {
                SyntaxTokenType.COMMENT -> SpanStyle(
                    color = colors.comment,
                    fontStyle = FontStyle.Italic,
                )
                SyntaxTokenType.STRING -> SpanStyle(color = colors.string)
                SyntaxTokenType.NUMBER -> SpanStyle(color = colors.number)
                SyntaxTokenType.COMMAND -> SpanStyle(color = colors.command, fontWeight = FontWeight.Bold)
                SyntaxTokenType.KEYWORD -> SpanStyle(color = colors.keyword)
                SyntaxTokenType.FUNCTION -> SpanStyle(color = colors.function, fontWeight = FontWeight.Medium)
            }
            builder.addStyle(style, token.start, end)
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
fun rememberGnuplotTransformation(script: String, errorLine: Int?): VisualTransformation {
    val scheme = MaterialTheme.colorScheme
    val colors = SyntaxColors(
        comment = scheme.onSurfaceVariant,
        string = scheme.tertiary,
        number = scheme.secondary,
        command = scheme.primary,
        keyword = scheme.primary,
        function = scheme.secondary,
        errorLine = scheme.errorContainer.copy(alpha = 0.55f),
    )
    return remember(script, errorLine, colors) {
        val tokens = GnuplotSyntax.tokenize(script)
        val span = errorLine?.let { GnuplotSyntax.lineSpan(script, it) }
        GnuplotVisualTransformation(tokens, span, colors)
    }
}

/**
 * Monospace script field with syntax colouring and an optional highlighted
 * error line. The text is passed as plain strings so the ViewModel remains the
 * single source of truth and can insert snippets at the cursor.
 */
@Composable
fun ScriptEditor(
    script: String,
    selectionStart: Int,
    selectionEnd: Int,
    errorLine: Int?,
    enabled: Boolean,
    onValueChange: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeStart = selectionStart.coerceIn(0, script.length)
    val safeEnd = selectionEnd.coerceIn(0, script.length)
    val value = TextFieldValue(
        text = script,
        selection = androidx.compose.ui.text.TextRange(safeStart, safeEnd),
    )
    val transformation = rememberGnuplotTransformation(script, errorLine)
    val shape = RoundedCornerShape(12.dp)

    BasicTextField(
        value = value,
        onValueChange = { updated ->
            onValueChange(updated.text, updated.selection.start, updated.selection.end)
        },
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .testTag("script-editor")
            .semantics { contentDescription = "Script editor" }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(10.dp),
        textStyle = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = transformation,
        decorationBox = { innerTextField ->
            if (script.isEmpty()) {
                Text(
                    text = "plot sin(x)",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            innerTextField()
        },
    )
}
