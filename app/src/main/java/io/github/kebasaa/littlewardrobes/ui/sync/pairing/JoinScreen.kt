package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.media.CameraRefusedHint
import io.github.kebasaa.littlewardrobes.ui.common.media.rememberCameraAccess

/** "Join a household": scans the code that another phone shows (SYNC-04). */
@Composable
fun JoinScreen(
    onBack: () -> Unit,
    onExport: () -> Unit,
    viewModel: JoinViewModel = viewModel(factory = JoinViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.sync_join_title), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val shown = state) {
                is JoinState.Scanning -> Scanning(shown, onScanned = viewModel::onScanned)
                is JoinState.Confirming -> {
                    Text(stringResource(R.string.sync_join_confirm_title), style = MaterialTheme.typography.titleLarge)
                    Message(stringResource(R.string.sync_join_confirm_text))
                    // Below each other if the text is large.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = viewModel::scanAgain, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.sync_cancel))
                        }
                        Button(onClick = viewModel::confirm, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.sync_join_confirm))
                        }
                    }
                }
                JoinState.HasRecords -> {
                    Message(stringResource(R.string.sync_role_join_has_records))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = viewModel::scanAgain, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.sync_scan_again))
                        }
                        Button(onClick = onExport, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.sync_role_export_first))
                        }
                    }
                }
                JoinState.Joining -> {
                    CircularProgressIndicator()
                    Message(stringResource(R.string.sync_joining))
                    OutlinedButton(onClick = viewModel::scanAgain, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.sync_cancel))
                    }
                }
                is JoinState.Paired -> {
                    Message(stringResource(R.string.sync_paired_with, shown.name))
                    Button(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.sync_done))
                    }
                }
                is JoinState.Failed -> Retry(problemText(shown.problem), R.string.sync_scan_again, viewModel::scanAgain)
            }
        }
    }
}

/** The camera, once the permission is there; it is asked for when the screen opens. */
@Composable
private fun Scanning(state: JoinState.Scanning, onScanned: (String) -> Unit) {
    var isUnavailable by rememberSaveable { mutableStateOf(false) }
    // Once granted, camera.isGranted shows the camera.
    val camera = rememberCameraAccess(onGranted = {})
    LaunchedEffect(Unit) { camera.request() }

    Text(stringResource(R.string.sync_join_instructions), style = MaterialTheme.typography.bodyLarge)
    when {
        isUnavailable -> Retry(stringResource(R.string.sync_join_no_camera), R.string.sync_try_again) {
            isUnavailable = false
        }
        camera.isGranted -> LocalQrScanner.current.Viewfinder(
            onScanned = onScanned,
            onUnavailable = { isUnavailable = true },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .aspectRatio(1f)
                .clipToBounds(),
        )
        camera.wasRefused -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CameraRefusedHint()
            Button(onClick = camera.request, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.camera_permission_ask))
            }
        }
        else -> Button(onClick = camera.request, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.camera_permission_ask))
        }
    }
    if (state.sawOtherCode) Message(stringResource(R.string.sync_join_other_code))
}
