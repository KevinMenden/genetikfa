package de.kevinmenden.genetikfa.ui.ink

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.kevinmenden.genetikfa.core.Ink
import de.kevinmenden.genetikfa.ui.Quote

/**
 * Handschriftliche Notiz zu einer Markierung, bildschirmfüllend.
 * Speichert beim Schließen. Rückgängig/Wiederholen für die ganze Sitzung.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InkEditor(
    initial: Ink,
    quote: String,
    quoteColor: Color,
    withFinger: Boolean,
    onWithFingerChange: (Boolean) -> Unit,
    onDone: (Ink) -> Unit,
) {
    var ink by remember { mutableStateOf(initial) }
    val undo = remember { mutableStateListOf<Ink>() }
    val redo = remember { mutableStateListOf<Ink>() }
    var tool by remember { mutableStateOf(InkTool.defaultPen) }
    var finger by remember { mutableStateOf(withFinger) }

    Dialog(onDismissRequest = { onDone(ink) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Handschrift") },
                    navigationIcon = { IconButton(onClick = { onDone(ink) }) { Icon(Icons.Outlined.Close, "Fertig") } },
                    actions = {
                        IconButton(onClick = { redo += ink; ink = undo.removeAt(undo.lastIndex) }, enabled = undo.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, "Rückgängig")
                        }
                        IconButton(onClick = { undo += ink; ink = redo.removeAt(redo.lastIndex) }, enabled = redo.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Outlined.Redo, "Wiederholen")
                        }
                        FilledIconToggleButton(checked = finger, onCheckedChange = { finger = it; onWithFingerChange(it) }) {
                            Icon(Icons.Outlined.TouchApp, "Mit dem Finger zeichnen")
                        }
                    },
                )
            },
            bottomBar = { ToolBar(tool) { tool = it } },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 900.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (quote.isNotBlank()) Quote(quote, quoteColor, maxLines = 4)
                    Text(
                        if (finger) "Mit Stift oder Finger schreiben. Stifttaste gedrückt halten zum Radieren."
                        else "Mit dem S Pen schreiben, mit dem Finger scrollen. Stifttaste gedrückt halten zum Radieren.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(shape = RoundedCornerShape(12.dp), shadowElevation = 2.dp) {
                        InkCanvas(ink, tool, finger, onChange = { undo += ink; redo.clear(); ink = it })
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ToolBar(tool: InkTool, onTool: (InkTool) -> Unit) {
    BottomAppBar {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            for (c in InkTool.penColors) {
                ColorDot(c, selected = tool.kind == InkTool.Kind.PEN && tool.color == c, label = "Stift") {
                    onTool(InkTool.defaultPen.copy(color = c))
                }
            }
            VerticalDivider(Modifier.height(28.dp).padding(horizontal = 12.dp))
            for (c in InkTool.highlighterColors) {
                ColorDot(c, selected = tool.kind == InkTool.Kind.HIGHLIGHTER && tool.color == c, label = "Textmarker", wide = true) {
                    onTool(InkTool.defaultHighlighter.copy(color = c))
                }
            }
            VerticalDivider(Modifier.height(28.dp).padding(horizontal = 12.dp))
            FilledIconToggleButton(checked = tool.kind == InkTool.Kind.ERASER, onCheckedChange = { onTool(InkTool.eraser) }) {
                Icon(Icons.Outlined.AutoFixNormal, "Radierer")
            }
        }
    }
}

@Composable
private fun ColorDot(hex: String, selected: Boolean, label: String, wide: Boolean = false, onClick: () -> Unit) {
    val ring = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Box(
        Modifier.padding(horizontal = 5.dp).size(if (wide) 40.dp else 34.dp, 34.dp)
            .clip(if (wide) RoundedCornerShape(8.dp) else CircleShape)
            .border(ring, if (wide) RoundedCornerShape(8.dp) else CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(5.dp)
            .clip(if (wide) RoundedCornerShape(4.dp) else CircleShape)
            .background(parseColor(hex).copy(alpha = if (wide) 0.6f else 1f)),
    )
}

/** Kleine Vorschau der Handschrift (z. B. in der Notizenliste) */
@Composable
fun InkThumbnail(ink: Ink, modifier: Modifier = Modifier) {
    val ratio = 1f / maxOf(0.25f, minOf(1.414f, ink.bottom + 0.05f))
    Surface(modifier, shape = RoundedCornerShape(10.dp), color = Color.White, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(ratio).padding(4.dp)) { drawInk(ink, size.width) }
    }
}

