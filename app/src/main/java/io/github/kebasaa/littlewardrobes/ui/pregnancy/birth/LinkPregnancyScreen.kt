package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.domain.pregnancy.PREGNANCY_DAYS
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.pregnancy.OptionalDateField
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancySectionTitle
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.statusText

/** How far before the birth the due date can be. After it, it can be a whole pregnancy. */
private const val DAYS_PAST_DUE_DATE = 45L

/**
 * Adds a pregnancy afterwards (PREG-08): a new record, for which only the due date is asked, or one that is
 * there already and fits the date of birth. [onLinked] gets its ID.
 */
@Composable
internal fun LinkPregnancyScreen(
    onBack: () -> Unit,
    onLinked: (pregnancyId: String) -> Unit,
    viewModel: LinkPregnancyViewModel = viewModel(factory = LinkPregnancyViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            is LinkPregnancyViewModel.Result.Linked -> onLinked(result.pregnancyId)
            LinkPregnancyViewModel.Result.Closed -> onBack()
            null -> Unit
        }
    }

    SecondaryScreenScaffold(title = stringResource(R.string.birth_link_add), onBack = onBack) { padding ->
        val offer = viewModel.offer ?: return@SecondaryScreenScaffold
        val form = viewModel.form
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            LinkNote(stringResource(R.string.birth_link_hint))
            if (offer.choices.isNotEmpty()) Choices(offer.choices, form, onEdit = viewModel::edit)
            if (form.pregnancyId == null) {
                PregnancySectionTitle(stringResource(R.string.pregnancy_due_title))
                OptionalDateField(
                    label = stringResource(R.string.pregnancy_due_date),
                    date = form.dueDate,
                    earliest = offer.birthDate.minusDays(DAYS_PAST_DUE_DATE),
                    latest = offer.birthDate.plusDays(PREGNANCY_DAYS),
                    // The calendar starts at the month of the birth.
                    today = offer.birthDate,
                    onChange = { date -> viewModel.edit { it.copy(dueDate = date) } },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pregnancy_save))
            }
        }
    }
}

@Composable
private fun Choices(choices: List<LinkChoice>, form: LinkForm, onEdit: ((LinkForm) -> LinkForm) -> Unit) {
    val resources = LocalResources.current
    PregnancySectionTitle(stringResource(R.string.birth_link_which))
    Column(Modifier.selectableGroup()) {
        ChoiceRow(
            text = stringResource(R.string.birth_link_new),
            isSelected = form.pregnancyId == null,
            onSelect = { onEdit { it.copy(pregnancyId = null) } },
        )
        choices.forEach { choice ->
            val id = choice.pregnancy.pregnancy.id
            ChoiceRow(
                text = if (choice.isAnotherChild) {
                    stringResource(R.string.birth_link_same, pregnancyLabel(resources, choice.pregnancy))
                } else {
                    babyLabel(resources, choice.pregnancy, choice.number)
                },
                isSelected = form.pregnancyId == id && form.number == choice.number,
                onSelect = { onEdit { it.copy(pregnancyId = id, number = choice.number) } },
                detail = detailOf(resources, choice.pregnancy.pregnancy),
            )
        }
    }
    val chosen = choices.firstOrNull { it.pregnancy.pregnancy.id == form.pregnancyId && it.number == form.number }
    if (chosen != null && chosen.pregnancy.pregnancy.status == PregnancyStatus.ONGOING) {
        LinkNote(
            text = stringResource(R.string.birth_link_completes),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** "Born Nov 3, 2026", "Closed record" or "Due date Nov 3, 2026". */
private fun detailOf(resources: Resources, pregnancy: PregnancyEntity): String =
    statusText(resources, pregnancy)
        ?: pregnancy.dueDate?.let { resources.getString(R.string.pregnancy_due, formatDate(it)) }
        ?: resources.getString(R.string.pregnancy_title)

@Composable
private fun LinkNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
