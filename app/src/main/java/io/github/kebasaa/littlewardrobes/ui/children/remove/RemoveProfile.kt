package io.github.kebasaa.littlewardrobes.ui.children.remove

import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.data.repo.Profile
import io.github.kebasaa.littlewardrobes.ui.children.profileLabel

/**
 * The warning before the open child or pregnancy is deleted for good (CHD-10), from the overflow menu of its
 * tabs. It names the profile and everything that goes with it. This is the only place in the app that leads to
 * a deletion: everything else can be brought back.
 *
 * @param onRemove the answer was yes: the profile is about to be gone, and its screens are left.
 */
@Composable
internal fun RemoveProfile(
    profile: Profile,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
    viewModel: RemoveChildViewModel = viewModel(factory = RemoveChildViewModel.Factory),
) {
    val whatGoes = when (profile) {
        is PregnancyProfile -> listOfNotNull(
            R.string.child_remove_text_expected,
            R.string.child_remove_text_babies.takeIf { profile.babies.size > 1 },
        )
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
                onClick = {
                    onRemove()
                    viewModel.remove(profile.key)
                },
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
