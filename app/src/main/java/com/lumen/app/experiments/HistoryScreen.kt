package com.lumen.app.experiments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.ui.theme.LumenBorder
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(repository: ExperimentRepository) {
    val experiments by repository.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("History", style = MaterialTheme.typography.titleLarge)
            Text("${experiments.size} experiment records stored locally on device.", style = MaterialTheme.typography.bodySmall)
        }

        if (experiments.isEmpty()) {
            item {
                Text("No logs saved yet. Run a test in Lab to record physical hardware measurements.", style = MaterialTheme.typography.bodySmall)
            }
        }

        items(experiments, key = { it.id }) { exp ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = LumenSurface),
                border = BorderStroke(1.dp, LumenBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(exp.title, style = MaterialTheme.typography.titleSmall)
                    Text("${exp.module} · ${exp.opticalStage.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall, color = LumenPurple)
                    Text("${exp.deviceModel} (${exp.dataSource}) · ${formatter.format(Date(exp.timestampMs))}", style = MaterialTheme.typography.bodySmall)
                    Text(exp.conclusion, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { scope.launch { repository.delete(exp) } }) {
                        Text("Delete")
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
