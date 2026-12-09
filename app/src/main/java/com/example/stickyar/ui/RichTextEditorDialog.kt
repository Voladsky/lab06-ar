package com.example.stickyar.ui

import android.graphics.Color as AndroidColor
import android.util.Base64
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONTokener

@Composable
fun RichTextEditorDialog(
    initialTitle: String,
    initialHtml: String,
    onDismiss: () -> Unit,
    onSave: (title: String, html: String) -> Unit
) {
    val context = LocalContext.current
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var linkUrl by remember { mutableStateOf("https://") }
    val webViewState = remember { mutableStateOf<WebView?>(null) }

    val page = remember(initialHtml) { editorHtml(initialHtml) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sticky note editor") },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Title") },
                    singleLine = true
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FormatButton("B") { webViewState.value?.runJs("document.execCommand('bold',false,null)") }
                    FormatButton("I") { webViewState.value?.runJs("document.execCommand('italic',false,null)") }
                    FormatButton("U") { webViewState.value?.runJs("document.execCommand('underline',false,null)") }
                    FormatButton("H2") { webViewState.value?.runJs("document.execCommand('formatBlock',false,'h2')") }
                    FormatButton("• List") { webViewState.value?.runJs("document.execCommand('insertUnorderedList',false,null)") }
                    FormatButton("Color") { webViewState.value?.runJs("document.execCommand('foreColor',false,'#2456A6')") }
                    FormatButton("Link") { showLinkDialog = true }
                }

                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(245.dp),
                    factory = {
                        WebView(context).apply {
                            setBackgroundColor(AndroidColor.TRANSPARENT)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            loadDataWithBaseURL(
                                "https://sticky-notes.local/",
                                page,
                                "text/html",
                                "UTF-8",
                                null
                            )
                            webViewState.value = this
                        }
                    },
                    update = { webViewState.value = it }
                )
                Text(
                    "Formatting is stored as HTML and displayed on the AR note.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val editor = webViewState.value
                if (editor == null) {
                    onSave(title.ifBlank { "Untitled note" }, initialHtml)
                } else {
                    editor.evaluateJavascript("document.getElementById('editor').innerHTML") { result ->
                        val html = runCatching { JSONTokener(result).nextValue() as? String }
                            .getOrNull()
                            .orEmpty()
                        onSave(title.ifBlank { "Untitled note" }, html.ifBlank { "<p></p>" })
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Insert link") },
            text = {
                OutlinedTextField(
                    value = linkUrl,
                    onValueChange = { linkUrl = it },
                    label = { Text("URL") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val safeUrl = linkUrl.trim()
                    if (safeUrl.startsWith("https://") || safeUrl.startsWith("http://")) {
                        webViewState.value?.runJs(
                            "document.execCommand('createLink',false,${org.json.JSONObject.quote(safeUrl)})"
                        )
                    }
                    showLinkDialog = false
                }) { Text("Insert") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FormatButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.padding(vertical = 1.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun WebView.runJs(script: String) {
    evaluateJavascript("(function(){ const e=document.getElementById('editor'); e.focus(); $script; })()", null)
}

private fun editorHtml(initialHtml: String): String {
    val encoded = Base64.encodeToString(initialHtml.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    return """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1" />
          <style>
            * { box-sizing: border-box; }
            body { margin: 0; padding: 12px; background: #fff9d8; color: #242424;
                   font: 16px sans-serif; }
            #editor { min-height: 210px; outline: none; line-height: 1.45; }
            #editor:empty:before { content: 'Write your note…'; color: #8a8060; }
            h2 { font-size: 1.3em; }
            a { color: #2456a6; }
          </style>
        </head>
        <body>
          <div id="editor" contenteditable="true" spellcheck="true"></div>
          <script>
            const bytes = Uint8Array.from(atob('$encoded'), c => c.charCodeAt(0));
            document.getElementById('editor').innerHTML = new TextDecoder('utf-8').decode(bytes);
          </script>
        </body>
        </html>
    """.trimIndent()
}
