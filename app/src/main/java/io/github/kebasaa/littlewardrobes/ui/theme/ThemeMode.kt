package io.github.kebasaa.littlewardrobes.ui.theme

/** The user's light/dark choice (Settings > Appearance, work_plan.md GEN-09). */
enum class ThemeMode {
    /** Follow the phone's setting, live. The default. */
    SYSTEM,
    LIGHT,
    DARK;

    /** Whether this mode shows the dark theme, given whether the system currently prefers dark. */
    fun isDark(systemPrefersDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemPrefersDark
        LIGHT -> false
        DARK -> true
    }
}
