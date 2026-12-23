package com.sirelon.marsroverphotos.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.INGENUITY_ID
import com.sirelon.marsroverphotos.domain.models.INSIGHT_ID
import com.sirelon.marsroverphotos.domain.models.OPPORTUNITY_ID
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.PHOENIX_ID
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.domain.models.SPIRIT_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_1_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_2_ID
import com.sirelon.marsroverphotos.presentation.theme.MarsRoverPhotosTheme
import kotlinx.coroutines.launch

public class MarsPhotoWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            MarsRoverPhotosTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    onConfirm = { roverId ->
                        saveSelection(roverId)
                    }
                )
            }
        }
    }

    private fun saveSelection(roverId: Long) {
        lifecycleScope.launch {
            val manager = GlanceAppWidgetManager(this@MarsPhotoWidgetConfigActivity)
            val glanceId = manager.getGlanceIdBy(appWidgetId)

            updateAppWidgetState(this@MarsPhotoWidgetConfigActivity, glanceId) { prefs ->
                prefs[MarsPhotoWidgetState.roverIdKey] = roverId
                prefs[MarsPhotoWidgetState.roverNameKey] = roverNameForId(roverId)
                prefs.remove(MarsPhotoWidgetState.imagePathKey)
                prefs.remove(MarsPhotoWidgetState.imageIdKey)
                prefs.remove(MarsPhotoWidgetState.solKey)
                prefs.remove(MarsPhotoWidgetState.earthDateKey)
            }

            MarsPhotoWidget().update(this@MarsPhotoWidgetConfigActivity, glanceId)
            MarsPhotoWidgetWorker.enqueueOnce(this@MarsPhotoWidgetConfigActivity)
            MarsPhotoWidgetWorker.enqueuePeriodic(this@MarsPhotoWidgetConfigActivity)

            val resultValue = Intent().apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            setResult(Activity.RESULT_OK, resultValue)
            finish()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    appWidgetId: Int,
    onConfirm: (Long) -> Unit
) {
    val context = LocalContext.current
    val roverOptions = remember {
        listOf(
            RoverOption(PERSEVERANCE_ID, "Perseverance"),
            RoverOption(INGENUITY_ID, "Ingenuity Helicopter"),
            RoverOption(CURIOSITY_ID, "Curiosity"),
            RoverOption(OPPORTUNITY_ID, "Opportunity"),
            RoverOption(SPIRIT_ID, "Spirit"),
            RoverOption(INSIGHT_ID, "Insight"),
            RoverOption(PHOENIX_ID, "Phoenix"),
            RoverOption(PATHFINDER_ID, "Pathfinder"),
            RoverOption(SOJOURNER_ID, "Sojourner"),
            RoverOption(VIKING_1_ID, "Viking 1"),
            RoverOption(VIKING_2_ID, "Viking 2")
        )
    }
    var selectedId by remember { mutableLongStateOf(DefaultRoverId) }

    LaunchedEffect(appWidgetId) {
        val manager = GlanceAppWidgetManager(context)
        val glanceId = manager.getGlanceIdBy(appWidgetId)
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
        selectedId = prefs[MarsPhotoWidgetState.roverIdKey] ?: DefaultRoverId
    }

    Scaffold(
        topBar = {
            AppTopBar(title = { Text(text = "Choose mission") })
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false)
            ) {
                items(roverOptions) { option ->
                    RoverRow(
                        option = option,
                        selected = option.id == selectedId,
                        onClick = { selectedId = option.id }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onConfirm(selectedId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "Add widget")
            }
        }
    }
}

@Composable
private fun RoverRow(
    option: RoverOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = option.name, style = MaterialTheme.typography.bodyLarge)
            Text(text = "Latest photo", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private data class RoverOption(
    val id: Long,
    val name: String
)
