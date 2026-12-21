package io.github.kebasaa.littlewardrobes.data.sync.transport

import android.annotation.SuppressLint
import io.github.kebasaa.littlewardrobes.data.sync.identity.Fingerprints
import java.net.Socket
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedTrustManager

/**
 * Accepts a peer only if [trust] accepts the fingerprint of its certificate (work_plan.md B8
 * "Transport"). The household's certificates are self-signed, so there is no chain, authority,
 * name or date to check: the pinned fingerprint is all. TLS itself proves that the peer has the
 * certificate's private key.
 *
 * Extended, so that neither JSSE nor Conscrypt wraps it with checks of their own.
 */
@SuppressLint("CustomX509TrustManager")
internal class PinningTrustManager(private val trust: PeerTrust) : X509ExtendedTrustManager() {

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = check(chain)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = check(chain)

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        check(chain)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        check(chain)

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        check(chain)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        check(chain)

    /** No authorities: a peer sends its own certificate whatever we name. */
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    private fun check(chain: Array<out X509Certificate>?) {
        val certificate = chain?.firstOrNull() ?: throw CertificateException("No certificate")
        if (!trust.accepts(Fingerprints.of(certificate))) {
            throw CertificateException("The certificate is not pinned")
        }
    }
}
