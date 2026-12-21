package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import java.io.IOException

/** How a pairing ended, on either phone. */
sealed interface PairingResult {
    /** Both phones have stored each other; [device] is the other one. */
    data class Paired(val device: PairedDevice) : PairingResult

    data class Failed(val problem: PairingProblem) : PairingResult
}

/** Why a pairing did not happen. */
enum class PairingProblem {
    /** The user stopped it. */
    CANCELLED,

    /** The window of five minutes is over. */
    EXPIRED,

    /**
     * The code did not fit: a wrong secret, or a phone at the address that is not the one that showed the code.
     * The inviting phone closes the window then.
     */
    WRONG_CODE,

    /** The inviting phone could not be reached. */
    UNREACHABLE,

    /** The other phone has another version of the app. */
    VERSION,

    /** The code was shown by this phone itself. */
    SAME_DEVICE,

    /** The connection broke off, or the other phone sent something unexpected. */
    INTERRUPTED,
}

/** This phone is not in a Wi-Fi network (or a wired one) where another phone could reach it. */
class NoLocalNetworkException : IOException("Not connected to a local network")
