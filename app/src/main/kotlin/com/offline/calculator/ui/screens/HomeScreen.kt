package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.theme.Style

/** Where a card on the home screen leads. */
enum class Destination { CALCULATOR, GRAPH, CONVERTER, EQUATIONS, MATRICES, STATISTICS, VENN }

private class Capability(val destination: Destination, val symbol: String, val title: String, val about: String)

/** EDIT THIS LIST to rename, reorder, add or remove the cards on the home screen. */
private val capabilities = listOf(
    Capability(Destination.CALCULATOR, "±", "Calculator", "Basic and scientific, with history"),
    Capability(Destination.GRAPH, "ƒ", "Graph", "Functions, equations, tables, points"),
    Capability(Destination.CONVERTER, "⇄", "Converter", "Units and number bases"),
    Capability(Destination.EQUATIONS, "x=", "Equation solver", "Polynomials, systems, any equation"),
    Capability(Destination.MATRICES, "▦", "Matrices", "Add, multiply, determinant, inverse"),
    Capability(Destination.STATISTICS, "σ", "Statistics", "Figures, charts, probability"),
    Capability(Destination.VENN, "∪", "Venn diagram", "Up to four sets, zoom and pan"),
)

/** The mode the calculator opens in for a card, or null if the card is another screen. */
fun Destination.mode(): CalcMode? = when (this) {
    Destination.CALCULATOR -> CalcMode.DEFAULT
    Destination.EQUATIONS -> CalcMode.EQUATION
    Destination.MATRICES -> CalcMode.MATRIX
    Destination.STATISTICS -> CalcMode.STATISTICS
    Destination.VENN -> CalcMode.VENN
    else -> null
}

/** Everything the app can do, in rows of two. */
@Composable
fun HomeScreen(settings: Settings, onOpen: (Destination) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        capabilities.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { item ->
                    Surface(
                        onClick = { onOpen(item.destination) },
                        modifier = Modifier.weight(1f).heightIn(min = 132.dp),
                        shape = Style.cardShape(settings.keyShape),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.symbol, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(item.about, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                // An odd last card leaves its neighbour empty rather than stretching.
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}
