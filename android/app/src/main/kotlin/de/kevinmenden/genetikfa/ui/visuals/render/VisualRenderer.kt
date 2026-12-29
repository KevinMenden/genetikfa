package de.kevinmenden.genetikfa.ui.visuals.render

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.kevinmenden.genetikfa.core.visuals.Fraction
import de.kevinmenden.genetikfa.core.visuals.PunnettSpec
import de.kevinmenden.genetikfa.core.visuals.RepeatRanges
import de.kevinmenden.genetikfa.core.visuals.VisualContent
import de.kevinmenden.genetikfa.ui.EmptyState

/** Zeichnet eine Visualisierung nativ. [hideAnswers] blendet Lösungen aus (Übungsmodus). */
@Composable
fun VisualRenderer(content: VisualContent, hideAnswers: Boolean = false, modifier: Modifier = Modifier) {
    when (content) {
        is VisualContent.PedigreeContent -> PedigreeView(content.value, hideAnswers, modifier)
        is VisualContent.BayesContent -> BayesTableView(content.value, hideAnswers, modifier)
        is VisualContent.PunnettContent -> PunnettView(content.value, hideAnswers, modifier)
        is VisualContent.FlowchartContent -> FlowchartView(content.value, modifier)
        is VisualContent.ComparisonContent -> ComparisonView(content.value, hideAnswers, modifier)
        is VisualContent.RepeatRangesContent -> RepeatRangesView(content.value, hideAnswers, modifier)
        is VisualContent.IdeogramContent -> IdeogramView(content.value, hideAnswers, modifier)
        is VisualContent.ImprintingContent -> ImprintingView(content.value, hideAnswers, modifier)
        is VisualContent.AcmgContent -> AcmgView(content.value, hideAnswers, modifier)
        is VisualContent.Unsupported -> EmptyState(Icons.Outlined.AutoAwesome, "Neuer Baustein",
            "„${content.kindName}“ braucht eine neuere App-Version. Die Daten bleiben gespeichert.", modifier)
    }
}

/** Farben wie in der iOS-App, damit Stammbäume und Tabellen gleich aussehen */
object VisualStyle {
    val affected = Color(0xFFD1383D)
    val carrier = Color(0xFFED991F)
    val unaffected = Color(0xFF389E66)
    val intermediate = Color(0xFFDBC233)
    val blue = Color(0xFF2F7FE0)
    val orange = Color(0xFFF08A24)
    val purple = Color(0xFF9B59D0)
    val maternal = Color(0xFFDB598C)
    val paternal = Color(0xFF4080D9)

    fun color(p: PunnettSpec.Phenotype) = when (p) {
        PunnettSpec.Phenotype.AFFECTED -> affected
        PunnettSpec.Phenotype.CARRIER -> carrier
        PunnettSpec.Phenotype.UNAFFECTED -> unaffected
    }

    fun color(c: RepeatRanges.Category) = when (c) {
        RepeatRanges.Category.NORMAL -> unaffected
        RepeatRanges.Category.INTERMEDIATE -> intermediate
        RepeatRanges.Category.REDUCED_PENETRANCE, RepeatRanges.Category.PREMUTATION -> carrier
        RepeatRanges.Category.FULL_PENETRANCE, RepeatRanges.Category.FULL_MUTATION -> affected
    }

    fun icon(kind: String): ImageVector = when (kind) {
        "pedigree" -> Icons.Outlined.FamilyRestroom
        "bayes" -> Icons.Outlined.Percent
        "punnett" -> Icons.Outlined.GridView
        "flowchart" -> Icons.Outlined.AccountTree
        "comparison" -> Icons.Outlined.TableChart
        "repeatRanges" -> Icons.Outlined.Straighten
        "ideogram" -> Icons.Outlined.ViewColumn
        "imprinting" -> Icons.Outlined.SwapHoriz
        "acmg" -> Icons.Outlined.Checklist
        else -> Icons.Outlined.AutoAwesome
    }

    fun roman(number: Int): String {
        var n = number
        val sb = StringBuilder()
        for ((v, r) in listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")) while (n >= v) { sb.append(r); n -= v }
        return sb.toString()
    }
}

/** Bruch mit Prozentangabe darunter */
@Composable
fun FractionText(value: Fraction, hidden: Boolean = false, emphasized: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (hidden) "?" else value.toString(),
            style = if (emphasized) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            else MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
        if (!hidden && value.denominator != 1L)
            Text(value.percentString, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LegendItem(color: Color, text: String, shape: RoundedCornerShape = RoundedCornerShape(3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(width = 14.dp, height = 10.dp).background(color, shape))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun StatusIcon(ok: Boolean?, modifier: Modifier = Modifier) {
    val (icon, color) = when (ok) {
        true -> Icons.Filled.CheckCircle to VisualStyle.unaffected
        false -> Icons.Filled.Cancel to VisualStyle.affected
        null -> Icons.AutoMirrored.Filled.Help to VisualStyle.carrier
    }
    Icon(icon, null, tint = color, modifier = modifier)
}

internal val gap = Arrangement.spacedBy(12.dp)
