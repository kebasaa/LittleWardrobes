package io.github.kebasaa.littlewardrobes.ui.support

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R

/**
 * Where to donate, in the order shown. The same pages are in `.github/FUNDING.yml` (`DonationPageTest`), the
 * README and the F-Droid recipe (`docs/f-droid.md`).
 */
internal enum class DonationPage(@param:StringRes val labelRes: Int, val url: String) {
    GITHUB_SPONSORS(R.string.support_github_sponsors, "https://github.com/sponsors/kebasaa"),
    BUY_ME_A_COFFEE(R.string.support_buy_me_a_coffee, "https://buymeacoffee.com/kebasaa"),
    PAYPAL(R.string.support_paypal, "https://paypal.me/kebasaa"),
}
