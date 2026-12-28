package com.lumen.app.experiments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenReady
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenWarning

@Composable
fun FeasibilityScreen(onBack: () -> Unit) {
    var distanceM by remember { mutableFloatStateOf(1.0f) }
    val estDisplayLux = FeasibilityModel.estimateUnfocusedDisplayLux(450.0, 0.068, 0.144, distanceM.toDouble())
    val estLedLux = FeasibilityModel.calculateInverseSquareLux(20.0, distanceM.toDouble())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = LumenMuted)
                }
                Text("Optical Feasibility", style = MaterialTheme.typography.titleLarge)
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4-Stage Reality Check", style = MaterialTheme.typography.titleSmall)
                    StageRow("1. Receiving video on phone", "Supported (Wi-Fi / USB ADB)", LumenReady)
                    StageRow("2. Displaying video on screen", "Supported (LCD/OLED panel)", LumenReady)
                    StageRow("3. Producing an optical image", "Requires Spatial Light Modulator", LumenWarning)
                    StageRow("4. Projecting onto a wall", "Not achievable via LED flash alone", LumenWarning)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inverse-Square Illuminance Model", style = MaterialTheme.typography.titleSmall)
                    Text("Theoretical estimate · Wall distance: ${"%.2f".format(distanceM)} m", style = MaterialTheme.typography.bodySmall)
                    Slider(value = distanceM, onValueChange = { distanceM = it }, valueRange = 0.25f..3.0f)
                    Text("Bare 450-nit screen: ${"%.2f".format(estDisplayLux)} lux (unfocused wash)", style = MaterialTheme.typography.bodyMedium)
                    Text("Diffuse rear LED (~20 cd): ${"%.1f".format(estLedLux)} lux (no image)", style = MaterialTheme.typography.bodySmall, color = LumenPurple)
                }
            }
        }
    }
}

@Composable
private fun StageRow(stage: String, verdict: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(stage, style = MaterialTheme.typography.bodyMedium)
        Text(verdict, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
