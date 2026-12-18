package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel
import io.github.kebasaa.littlewardrobes.ui.common.ProfileRow
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold

/**
 * Deletes a child, or a pregnancy, for good (CHD-10). This is the only place in the app that does: everything
 * else can be brought back. It always takes choosing the profile and then a confirmation that names it.
 */
@Composable
internal fun RemoveChildScreen(
    onBack: () -> Unit,
    onRemoved: () -> Unit,
    viewModel: RemoveChildViewModel = viewModel(factory = RemoveChildViewModel.Factory),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    var askedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel.isRemoved) {
        if (viewModel.isRemoved) onRemoved()
    }
    SecondaryScreenScaffold(title = stringResource(R.string.child_remove_title), onBack = onBack) { padding ->
        val profiles = current ?: return@SecondaryScreenScaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(
                    if (profiles.all.isEmpty()) R.string.child_remove_nothing else R.string.child_remove_hint,
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp),
            )
            profiles.listed.forEach { RemovableRow(it, onClick = { askedId = it.key.id }) }
            if (profiles.archived.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.children_archived),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { heading() },
                )
                profiles.archived.forEach { RemovableRow(it, onClick = { askedId = it.key.id }) }
            }
        }
        val asked = profiles.all.firstOrNull { it.key.id == askedId }
        if (asked != null) {
            ConfirmRemoval(
                profile = asked,
                onConfirm = {
                    askedId = null
                    viewModel.remove(asked.key)
                },
                onCancel = { askedId = null },
            )
        }
    }
}

@Composable
private fun RemovableRow(profile: Profile, onClick: () -> Unit) {
    ProfileRow(
        profile = profile,
        modifier = Modifier
            .clickable(
                onClickLabel = stringResource(R.string.child_remove_action),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Names the profile and everything that goes with it. */
@Composable
private fun ConfirmRemoval(profile: Profile, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val whatGoes = when (profile) {
        is PregnancyProfile -> listOf(R.string.child_remove_text_expected)
        is ChildProfile -> listOfNotNull(
            R.string.child_remove_text,
            R.string.child_remove_text_pregnancy.takeIf { profile.child.pregnancyId != null },
        )
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.child_remove_question, profileLabel(profile))) },
        text = {
            // Scrolls if the text is large.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                whatGoes.forEach { Text(stringResource(it), Modifier.padding(bottom = 12.dp)) }
                Text(stringResource(R.string.child_remove_text_final))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.child_remove_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.child_form_cancel))
            }
        },
    )
}
