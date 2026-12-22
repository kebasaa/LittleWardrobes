package io.github.kebasaa.littlewardrobes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The colours of one child or pregnancy (work_plan.md B2 "Branding"): its card on the start screen, the header of
 * its tabs, its size tags and the selected tab. Each has its own text colours, so that it can be read whatever the
 * rest of the theme is, also with Android's dynamic colours (`ContrastTest`).
 *
 * The colour is never the only sign of whose something is: the name and the picture are always there.
 *
 * @property content names and other text on [container] and on [tag].
 * @property detail smaller text on [container], e.g. the age.
 * @property tag a size tag on [container].
 */
@Immutable
data class ProfileColors(val container: Color, val content: Color, val detail: Color, val tag: Color)

/**
 * The colours of the app's look that Material 3 has no role for. They stay the app's own with dynamic colours: each
 * is used with the text colour it comes with.
 *
 * @property profiles the colours of the profiles, in the order in which they are given out ([profile]).
 * @property selectedTag the size that is shown now, on the rail.
 * @property rail the clothes rail and the hooks of the size tags.
 * @property picture the ring around the picture of a child on its colour.
 * @property done a row with everything that is wanted, or a milestone that was reached.
 * @property doneControl a round button on [done].
 * @property drawingOutline the outline of the drawings of the items: lighter on dark, where the brown would be lost.
 * @property curveOuter between the lowest and the highest curve of a growth chart.
 * @property curveInner between the two curves around the middle one.
 * @property typicalRange the typical range of a milestone, on a bar of `outlineVariant`.
 */
@Immutable
data class LookColors(
    val profiles: List<ProfileColors>,
    val selectedTag: Color,
    val onSelectedTag: Color,
    val rail: Color,
    val picture: Color,
    val done: Color,
    val onDone: Color,
    val doneControl: Color,
    val drawingOutline: Color,
    val curveOuter: Color,
    val curveInner: Color,
    val typicalRange: Color,
) {
    /** The colours of the profile with this [number] (`Profile.colorNumber`); they start again after the last one. */
    fun profile(number: Int): ProfileColors = profiles[number.mod(profiles.size)]
}

internal val LightLook = LookColors(
    profiles = listOf(
        // Mustard, blue and sage of the logo, then clay, lilac and teal in the same tones.
        ProfileColors(Color(0xFFF5D58F), Color(0xFF271900), Color(0xFF54400F), Color(0xFFE9BE68)),
        ProfileColors(Color(0xFFCFE3EC), Color(0xFF0F3040), Color(0xFF2C4D5C), Color(0xFFAECCDA)),
        ProfileColors(Color(0xFFD9E6C3), Color(0xFF18280B), Color(0xFF3C4F28), Color(0xFFBDD19C)),
        ProfileColors(Color(0xFFF6D2C4), Color(0xFF3A150B), Color(0xFF6A3A2B), Color(0xFFEBB39F)),
        ProfileColors(Color(0xFFE4DAEE), Color(0xFF2A1B38), Color(0xFF54425F), Color(0xFFCBB9DC)),
        ProfileColors(Color(0xFFC5E5DD), Color(0xFF07302A), Color(0xFF2B544C), Color(0xFF9CCFC2)),
    ),
    selectedTag = Color(0xFFFFFDF9),
    onSelectedTag = Color(0xFF2B241D),
    rail = BrandBrown,
    picture = Color(0xFFFFFDF9),
    done = Color(0xFFE4ECD4),
    onDone = Color(0xFF3C4F28),
    doneControl = Color(0xFFCFDDB7),
    drawingOutline = BrandBrown,
    curveOuter = Color(0xFFE4ECD4),
    curveInner = Color(0xFFCADAB0),
    typicalRange = Color(0xFF667D52),
)

internal val DarkLook = LookColors(
    profiles = listOf(
        ProfileColors(Color(0xFF5B4200), Color(0xFFFFDF9E), Color(0xFFF0D08C), Color(0xFF7A5C12)),
        ProfileColors(Color(0xFF2C5161), Color(0xFFCFE3EC), Color(0xFFC2DAE5), Color(0xFF3E6577)),
        ProfileColors(Color(0xFF3C4F28), Color(0xFFD9E6C3), Color(0xFFCDDDB4), Color(0xFF526839)),
        ProfileColors(Color(0xFF6B3728), Color(0xFFFFDCD0), Color(0xFFF3C6B7), Color(0xFF864C3B)),
        ProfileColors(Color(0xFF4E3F5D), Color(0xFFEFE0FB), Color(0xFFDDCBEA), Color(0xFF68567A)),
        ProfileColors(Color(0xFF1E5048), Color(0xFFC9EEE5), Color(0xFFB2DDD2), Color(0xFF34695F)),
    ),
    selectedTag = Color(0xFFF5D58F),
    onSelectedTag = Color(0xFF271900),
    rail = Color(0xFFB59A80),
    picture = BrandCream,
    done = Color(0xFF33402A),
    onDone = Color(0xFFCFE0B6),
    doneControl = Color(0xFF46563A),
    drawingOutline = Color(0xFFA98B6F),
    curveOuter = Color(0xFF2A3222),
    curveInner = Color(0xFF3A482D),
    typicalRange = Color(0xFF9DB47C),
)

internal val LocalLook = staticCompositionLocalOf { LightLook }

/** The colours that Material 3 has no role for, light or dark like the rest of the theme. */
val MaterialTheme.look: LookColors
    @Composable @ReadOnlyComposable
    get() = LocalLook.current

/** `Profile.colorNumber` of the child or pregnancy whose screens these are; the app's shell sets it for the tabs. */
val LocalProfileColorNumber = compositionLocalOf { 0 }

/** The colours of the child or pregnancy whose screen this is. */
val MaterialTheme.profileColors: ProfileColors
    @Composable @ReadOnlyComposable
    get() = LocalLook.current.profile(LocalProfileColorNumber.current)
