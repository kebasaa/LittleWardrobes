package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingProblem
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold

/** "Add a phone": shows a pairing code for five minutes (SYNC-04). */
@Composable
fun InviteScreen(onBack: () -> Unit, viewModel: InviteViewModel = viewModel(factory = InviteViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave = {
        viewModel.cancel()
        onBack()
    }
    SecondaryScreenScaffold(title = stringResource(R.string.sync_invite_title), onBack = leave) { padding ->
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
                InviteState.Choosing -> RoleChoice(onChoose = viewModel::choose)
                InviteState.Starting -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.sync_invite_starting))
                }
                InviteState.NoNetwork -> {
                    Retry(stringResource(R.string.sync_no_wifi), R.string.sync_try_again, viewModel::start)
                }
                InviteState.CannotStart -> {
                    Retry(stringResource(R.string.sync_invite_cannot_start), R.string.sync_try_again, viewModel::start)
                }
                InviteState.ViewingOnly -> Message(stringResource(R.string.sync_role_cannot_invite))
                is InviteState.Showing -> ShownCode(shown, onCancel = leave)
                is InviteState.Paired -> {
                    Message(stringResource(R.string.sync_paired_with, shown.name))
                    Button(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.sync_done))
                    }
                }
                is InviteState.Ended -> Retry(problemText(shown.problem), R.string.sync_new_code, viewModel::start)
            }
        }
    }
}

/** Full access or viewing only, each with what it means (SYNC-15). */
@Composable
private fun RoleChoice(onChoose: (DeviceRole) -> Unit) {
    Text(stringResource(R.string.sync_role_invite_question), style = MaterialTheme.typography.titleLarge)
    RoleOption(R.string.sync_role_full, R.string.sync_role_full_text) { onChoose(DeviceRole.FULL) }
    RoleOption(R.string.sync_role_viewer, R.string.sync_role_viewer_text) { onChoose(DeviceRole.VIEWER) }
}

@Composable
private fun RoleOption(@StringRes title: Int, @StringRes text: Int, onClick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShownCode(shown: InviteState.Showing, onCancel: () -> Unit) {
    // The other phone needs time to scan it.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Text(stringResource(R.string.sync_invite_instructions), style = MaterialTheme.typography.bodyLarge)
    QrCodeImage(
        matrix = shown.qr,
        contentDescription = stringResource(R.string.sync_invite_qr_description),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp),
    )
    Text(
        text = stringResource(R.string.sync_invite_valid_for, countdownText(shown.secondsLeft)),
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        text = stringResource(R.string.sync_invite_private),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.sync_cancel))
    }
}

/** A message, and a button to start again. */
@Composable
internal fun Retry(text: String, @StringRes buttonText: Int, onRetry: () -> Unit) {
    Message(text)
    Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(buttonText))
    }
}

/** A message that TalkBack reads when it appears. */
@Composable
internal fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Minutes and seconds, such as 4:05. */
internal fun countdownText(seconds: Long): String =
    "${seconds / SECONDS_PER_MINUTE}:${(seconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"

private const val SECONDS_PER_MINUTE = 60

/** Why a pairing did not happen, on either phone. */
@Composable
internal fun problemText(problem: PairingProblem): String = stringResource(
    when (problem) {
        PairingProblem.CANCELLED -> R.string.sync_problem_cancelled
        PairingProblem.EXPIRED -> R.string.sync_problem_expired
        PairingProblem.WRONG_CODE -> R.string.sync_problem_wrong_code
        PairingProblem.UNREACHABLE -> R.string.sync_problem_unreachable
        PairingProblem.VERSION -> R.string.sync_problem_version
        PairingProblem.SAME_DEVICE -> R.string.sync_problem_same_device
        PairingProblem.INTERRUPTED -> R.string.sync_problem_interrupted
        PairingProblem.VIEWER_HAS_RECORDS -> R.string.sync_role_join_has_records
        PairingProblem.VIEWER_OF_OTHER_HOUSEHOLD -> R.string.sync_role_join_other_household
    },
)
