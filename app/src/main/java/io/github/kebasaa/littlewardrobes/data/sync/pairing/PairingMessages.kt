package io.github.kebasaa.littlewardrobes.data.sync.pairing

import io.github.kebasaa.littlewardrobes.data.merge.SentRow
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The messages of a pairing, each one frame on the TLS connection (work_plan.md B8 "Pairing"):
 *
 * 1. inviting phone: [Challenge] with a fresh nonce;
 * 2. joining phone: [Proof], the HMAC of [PairingProof] (the secret itself is never sent);
 * 3. inviting phone: [Welcome] with its household and its own `Device` row, or [Refused];
 * 4. joining phone, which has stored them: [Joined] with its own `Device` row;
 * 5. inviting phone, which has stored it: [Finished], with that row as stored there, which has the role that the
 *    invitation gave (SYNC-15).
 *
 * Rows go as the merge engine takes them, so both phones keep the same versions.
 */
@Serializable
internal sealed class PairingMessage {
    @Serializable
    @SerialName("challenge")
    data class Challenge(val version: Int, val nonce: String) : PairingMessage()

    @Serializable
    @SerialName("proof")
    data class Proof(val proof: String) : PairingMessage()

    @Serializable
    @SerialName("welcome")
    data class Welcome(val rows: List<SentRow>) : PairingMessage()

    @Serializable
    @SerialName("joined")
    data class Joined(val rows: List<SentRow>) : PairingMessage()

    @Serializable
    @SerialName("finished")
    data class Finished(val rows: List<SentRow> = emptyList()) : PairingMessage()

    @Serializable
    @SerialName("refused")
    data class Refused(val reason: Refusal) : PairingMessage()
}

/** Why the inviting phone refused. */
@Serializable
internal enum class Refusal {
    /** The proof did not fit the code: the window is closed. */
    WRONG_CODE,

    /** The window of five minutes is over. */
    EXPIRED,

    /** Another version of the protocol. */
    VERSION,
}

/** The proof that the joining phone scanned the code: `HMAC-SHA256(secret, serverNonce ‖ joinerFingerprint)`. */
internal object PairingProof {
    /** 256 bits, new for each connection. */
    const val NONCE_BYTES = 32

    private const val ALGORITHM = "HmacSHA256"

    /** @param joinerFingerprint the joining phone's device ID; its 32 bytes go into the HMAC. */
    fun of(secret: ByteArray, nonce: ByteArray, joinerFingerprint: String): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(secret, ALGORITHM))
        mac.update(nonce)
        mac.update(requireNotNull(Hex.decode(joinerFingerprint)) { "Not a fingerprint" })
        return mac.doFinal()
    }

    /** In constant time. */
    fun matches(expected: ByteArray, given: ByteArray?): Boolean = given != null && MessageDigest.isEqual(expected, given)

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /** Null if [text] is not Base64. */
    fun decode(text: String): ByteArray? = try {
        Base64.getDecoder().decode(text)
    } catch (e: IllegalArgumentException) {
        null
    }
}
