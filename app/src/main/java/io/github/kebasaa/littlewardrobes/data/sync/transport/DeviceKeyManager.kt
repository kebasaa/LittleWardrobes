package io.github.kebasaa.littlewardrobes.data.sync.transport

import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceKey
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager

/**
 * Presents the device's own certificate, as server and as client. The private key may be one of
 * the Android Keystore, which TLS uses without reading it.
 *
 * Offered for EC key types only ("EC", or the older "EC_EC" style); the other side names no
 * authorities that would matter, since its trust is a pinned fingerprint.
 */
internal class DeviceKeyManager(private val key: DeviceKey) : X509ExtendedKeyManager() {

    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
        if (fits(keyType)) arrayOf(ALIAS) else null

    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? =
        choose(keyType)

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = choose(keyType)

    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
        if (fits(keyType)) arrayOf(ALIAS) else null

    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? =
        if (fits(keyType)) ALIAS else null

    override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?): String? =
        if (fits(keyType)) ALIAS else null

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
        if (alias == ALIAS) arrayOf(key.certificate) else null

    override fun getPrivateKey(alias: String?): PrivateKey? = if (alias == ALIAS) key.privateKey else null

    private fun choose(keyTypes: Array<out String>?): String? =
        if (keyTypes == null || keyTypes.any { fits(it) }) ALIAS else null

    private fun fits(keyType: String?): Boolean =
        keyType == null || keyType.equals(EC, ignoreCase = true) || keyType.startsWith(EC + "_", ignoreCase = true)

    private companion object {
        const val ALIAS = "device"
        const val EC = "EC"
    }
}
