package io.github.kebasaa.littlewardrobes.ui.about

import android.content.ActivityNotFoundException
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.BuildConfig
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle

/** Version, release date, licence, the privacy promise (work_plan.md GEN-07) and the sources of the reference data. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.about_title), onBack = onBack) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            // The launcher icon's foreground: the logo illustration on its cream card.
            Image(
                painter = painterResource(R.mipmap.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(160.dp),
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.about_released, formatReleaseDate(BuildConfig.RELEASE_DATE)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AboutParagraph(R.string.about_privacy_title, R.string.about_privacy)
            PrivacyPolicyLink()
            AboutParagraph(R.string.about_license_title, R.string.about_license)
            AboutParagraph(R.string.about_sources_title, R.string.about_sources_intro)
            Sources()
            AboutParagraph(R.string.about_credits_title, R.string.about_credits)
        }
    }
}

@Composable
private fun AboutParagraph(@StringRes title: Int, @StringRes body: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The full privacy policy (PRIVACY.md in the repository), which Google Play links to as well. It opens in the
 * browser; the app itself connects only to the household's phones.
 */
@Composable
private fun PrivacyPolicyLink() {
    val uriHandler = LocalUriHandler.current
    TextButton(
        onClick = {
            // A phone without a browser has nothing to open it with.
            try {
                uriHandler.openUri(PRIVACY_POLICY_URL)
            } catch (e: IllegalArgumentException) {
                // Compose reports a missing browser this way.
            } catch (e: ActivityNotFoundException) {
                // Older versions of Compose let this through.
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.about_privacy_policy))
    }
}

internal const val PRIVACY_POLICY_URL = "https://github.com/kebasaa/LittleWardrobes/blob/main/PRIVACY.md"

/**
 * The credits and notices of the reference data (work_plan.md B5, B6, B11), one paragraph each. The milestone
 * sources use the same strings as the milestone screens, so the wording their terms ask for is in one place.
 */
@Composable
private fun Sources() {
    val sources = listOf(
        R.string.about_source_who_growth,
        R.string.about_source_who_fetal,
        R.string.milestone_source_note_who_mgrs_2006,
        R.string.milestone_source_note_cdc_ltsae_2022,
        R.string.milestone_source_note_ertem_2018,
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        sources.forEach { Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

/** The build's ISO date (BuildConfig.RELEASE_DATE) in the user's locale, e.g. "17 December 2026". */
internal fun formatReleaseDate(isoDate: String): String = try {
    LocalDate.parse(isoDate).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
} catch (e: DateTimeParseException) {
    isoDate
}
