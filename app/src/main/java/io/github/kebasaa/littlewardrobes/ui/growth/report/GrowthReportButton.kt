package io.github.kebasaa.littlewardrobes.ui.growth.report

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.backup.export.DocumentTarget
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthReference
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.growth.GrowthState
import io.github.kebasaa.littlewardrobes.ui.growth.charts.chart
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the growth report is. */
internal enum class ReportState { IDLE, WORKING, SAVED, FAILED }

/** Makes the growth report (WP-11.6) and saves it where the parents chose. */
class GrowthReportViewModel(private val reference: Deferred<GrowthReference>) : ViewModel() {
    private val current = MutableStateFlow(emptyMap<String, ReportState>())

    /** By the ID of the child, since the tab stays when another child is chosen. None: [ReportState.IDLE]. */
    internal val states: StateFlow<Map<String, ReportState>> = current.asStateFlow()

    /** Writes the report of [growth] to [uri], a document the parents have just created. */
    fun save(context: Context, uri: Uri, growth: GrowthState) {
        val app = context.applicationContext
        val childId = growth.child.id
        current.update { it + (childId to ReportState.WORKING) }
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val reference = reference.await()
                    val charts = reportRequests(growth).map { reference.chart(it) }
                    val content = reportContent(app.resources, growth, charts, LocalDate.now())
                    val pages = layOutReport(content, PaintMeasure())
                    // As for the export: a longer file that is replaced leaves nothing at the end.
                    DocumentTarget(app, uri).openOutput().use { writePdf(pages, it) }
                }
                ReportState.SAVED
            } catch (_: IOException) {
                ReportState.FAILED
            } catch (_: SecurityException) {
                ReportState.FAILED
            }
            current.update { it + (childId to result) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                GrowthReportViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.growthReference)
            }
        }
    }
}

private const val PDF = "application/pdf"

/**
 * "Export as PDF": the growth curves and values of the child, a page per measure, saved where the parents choose
 * (Storage Access Framework). Also on a phone with viewing only: it changes nothing.
 */
@Composable
internal fun GrowthReportButton(
    state: GrowthState,
    modifier: Modifier = Modifier,
    viewModel: GrowthReportViewModel = viewModel(factory = GrowthReportViewModel.Factory),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val reports by viewModel.states.collectAsStateWithLifecycle()
    val report = reports[state.child.id] ?: ReportState.IDLE
    // The values of when the file was chosen, not of when the button was tapped.
    val latest by rememberUpdatedState(state)
    var noApp by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.CreateDocument(PDF) },
        onResult = { uri -> if (uri != null) viewModel.save(context, uri, latest) },
    )
    Column(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                val today = LocalDate.now()
                val name = childLabel(resources, state.child, number = null, today = today)
                noApp = try {
                    picker.launch(reportFileName(name, today))
                    false
                } catch (_: ActivityNotFoundException) {
                    true
                }
            },
            enabled = report != ReportState.WORKING,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp),
        ) {
            Text(stringResource(R.string.growth_report_export))
        }
        val message = when {
            noApp -> R.string.growth_report_no_app
            report == ReportState.WORKING -> R.string.growth_report_working
            report == ReportState.SAVED -> R.string.growth_report_saved
            report == ReportState.FAILED -> R.string.growth_report_failed
            else -> null
        }
        if (message != null) {
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
