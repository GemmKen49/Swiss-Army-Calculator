package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.theme.Style

/** Where a card on the home screen leads. */
enum class Destination { CALCULATOR, GRAPH, CONVERTER, EQUATIONS, MATRICES, STATISTICS, VENN, TRIG, SEQUENCES, LOGEXP, VECTORS, INDEX, FUNCTIONS }

private class Capability(val destination: Destination, val symbol: String, val title: String)

/** EDIT THIS LIST to rename, add or remove the cards on the home screen. They are shown in alphabetical order. */
private val capabilities = listOf(
    Capability(Destination.CALCULATOR, "±", "Calculator"),
    Capability(Destination.GRAPH, "ƒ", "Graph"),
    Capability(Destination.CONVERTER, "⇄", "Converter"),
    Capability(Destination.EQUATIONS, "x=", "Equation solver"),
    Capability(Destination.MATRICES, "▦", "Matrices"),
    Capability(Destination.STATISTICS, "σ", "Statistics"),
    Capability(Destination.VENN, "∪", "Venn diagram"),
    Capability(Destination.TRIG, "θ", "Trigonometry"),
    Capability(Destination.SEQUENCES, "aₙ", "Sequences"),
    Capability(Destination.LOGEXP, "log", "Log and Exp"),
    Capability(Destination.VECTORS, "→", "Vectors"),
    Capability(Destination.INDEX, "%", "Price index"),
    Capability(Destination.FUNCTIONS, "f(x)", "Functions"),
).sortedBy { it.title.lowercase() }

/** The mode the calculator opens in for a card, or null if the card is another screen. */
fun Destination.mode(): CalcMode? = when (this) {
    Destination.CALCULATOR -> CalcMode.DEFAULT
    Destination.EQUATIONS -> CalcMode.EQUATION
    Destination.MATRICES -> CalcMode.MATRIX
    Destination.STATISTICS -> CalcMode.STATISTICS
    Destination.VENN -> CalcMode.VENN
    Destination.TRIG -> CalcMode.TRIG
    Destination.SEQUENCES -> CalcMode.SEQUENCE
    Destination.LOGEXP -> CalcMode.LOGEXP
    Destination.VECTORS -> CalcMode.VECTORS
    Destination.INDEX -> CalcMode.INDEX
    Destination.FUNCTIONS -> CalcMode.FUNCTIONS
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
                        modifier = Modifier.weight(1f).height(112.dp),
                        shape = Style.cardShape(settings.keyShape),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(item.symbol, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(
                                item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                maxLines = 1, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                // An odd last card leaves its neighbour empty rather than stretching.
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}
