package io.github.kebasaa.littlewardrobes.data.sync.transport

/**
 * Which certificates a connection accepts, by fingerprint (`Fingerprints`): only pinned ones
 * (work_plan.md B8 "Transport"). Asked during the TLS handshake and once more after it, so a
 * device revoked in the meantime is refused, also with a resumed TLS session.
 *
 * A phone that connects knows whom it wants: [only]. A listener accepts the paired, non-revoked
 * devices; while pairing (WP-9.2), the joining one too, which then proves that it scanned the QR.
 */
fun interface PeerTrust {
    fun accepts(fingerprint: String): Boolean

    companion object {
        /** Exactly the device with this certificate. */
        fun only(fingerprint: String): PeerTrust = PeerTrust { it == fingerprint }

        /** Any of these certificates. */
        fun anyOf(fingerprints: Set<String>): PeerTrust {
            val pinned = fingerprints.toSet()
            return PeerTrust { it in pinned }
        }
    }
}
