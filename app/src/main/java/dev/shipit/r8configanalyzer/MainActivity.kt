package dev.shipit.r8configanalyzer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.shipit.r8configanalyzer.export.ExporterLoader
import dev.shipit.r8configanalyzer.export.LoadResult
import dev.shipit.r8configanalyzer.export.Order
import dev.shipit.r8configanalyzer.probe.ApkInspector
import dev.shipit.r8configanalyzer.probe.ApkReport
import java.util.Locale

private val Bad = Color(0xFFFF8A80)
private val Good = Color(0xFF69F0AE)

private val sampleOrders = listOf(
    Order("A-1001", "Northwind", 129_900),
    Order("A-1002", "Contoso", 4_550),
)

private sealed interface Shown {
    data object Nothing : Shown

    data class Apk(val report: ApkReport) : Shown

    data class Exporters(val results: List<LoadResult>) : Shown

    data class Error(val message: String) : Shown
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    DemoScreen()
                }
            }
        }
    }

    @Composable
    private fun DemoScreen() {
        var shown by remember { mutableStateOf<Shown>(Shown.Nothing) }
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Header()
            RuleCard()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Inspect APK", Modifier.weight(1f)) {
                    shown = runCatchingShown {
                        Shown.Apk(ApkInspector(this@MainActivity).inspect())
                    }
                }
                ActionButton("Run exporters", Modifier.weight(1f)) {
                    shown = runCatchingShown {
                        val loader = ExporterLoader(this@MainActivity)
                        Shown.Exporters(loader.loadAll())
                    }
                }
            }
            when (val current = shown) {
                is Shown.Nothing -> Hint()
                is Shown.Apk -> ApkCard(current.report)
                is Shown.Exporters -> ExportersCard(current.results)
                is Shown.Error -> ErrorCard(current.message)
            }
        }
    }
}

private fun runCatchingShown(block: () -> Shown): Shown {
    return try {
        block()
    } catch (e: Exception) {
        Shown.Error(e.toString())
    }
}

@Composable
private fun Header() {
    val isBroken = FlavorInfo.LABEL == "broken"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "R8 keep rules",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = FlavorInfo.LABEL.uppercase(Locale.US),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            modifier = Modifier
                .background(
                    color = if (isBroken) Bad else Good,
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 12.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun RuleCard() {
    ResultCard {
        Label("Keep rule in this build")
        Text(
            text = FlavorInfo.KEEP_RULE,
            fontFamily = FontFamily.Monospace,
            fontSize = 18.sp,
        )
    }
}

@Composable
private fun ActionButton(
    text: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(),
    ) {
        Text(text, fontSize = 20.sp)
    }
}

@Composable
private fun Hint() {
    Text(
        text = "Tap a button. Every number is read from the installed APK.",
        fontSize = 20.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ApkCard(report: ApkReport) {
    val shippedCount = report.deadCode.count { it.shipped }
    ResultCard {
        Metric("APK size", formatBytes(report.apkBytes))
        Metric("DEX size", formatBytes(report.dexBytes))
        Metric("Classes in DEX", "%,d".format(Locale.US, report.dexClassCount))
        Metric(
            "App classes, readable names",
            report.readableAppClassCount.toString(),
        )
        Label("Order class name at runtime")
        Text(
            text = report.sampleClassName,
            fontFamily = FontFamily.Monospace,
            fontSize = 20.sp,
            color = nameColor(report.sampleClassName),
        )
        Label("Unused legacy classes in APK: $shippedCount")
        for (probe in report.deadCode) {
            val status = if (probe.shipped) "SHIPPED" else "removed"
            Text(
                text = "${probe.className}: $status",
                fontSize = 20.sp,
                color = if (probe.shipped) Bad else Good,
            )
        }
    }
}

private fun nameColor(className: String): Color {
    val readable = className.startsWith("dev.shipit")
    return if (readable) Bad else Good
}

@Composable
private fun ExportersCard(results: List<LoadResult>) {
    ResultCard {
        Label("Exporters loaded by class name")
        for (result in results) {
            when (result) {
                is LoadResult.Loaded -> {
                    val exporter = result.exporter
                    val firstLine = exporter.export(sampleOrders)
                        .lineSequence()
                        .first()
                    Text(
                        text = "${exporter.label}: OK",
                        fontSize = 22.sp,
                        color = Good,
                    )
                    Text(
                        text = firstLine,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                    )
                }
                is LoadResult.Failed -> {
                    Text(
                        text = "FAILED: ${result.className}",
                        fontSize = 20.sp,
                        color = Bad,
                    )
                    Text(
                        text = result.error,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    ResultCard {
        Label("Error")
        Text(message, fontSize = 18.sp, color = Bad)
    }
}

@Composable
private fun ResultCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Metric(name: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(name, fontSize = 22.sp)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.padding(1.dp))
}

private fun formatBytes(bytes: Long): String {
    val kib = bytes / 1024.0
    return String.format(Locale.US, "%,.1f KB", kib)
}
