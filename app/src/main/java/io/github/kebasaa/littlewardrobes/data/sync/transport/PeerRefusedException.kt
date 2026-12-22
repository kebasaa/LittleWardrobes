package io.github.kebasaa.littlewardrobes.data.sync.transport

import java.io.IOException

/** The device at the address is the right one, but it does not accept this one ([TlsTransport.connect]). */
class PeerRefusedException(cause: IOException) : IOException("The other device refused this one", cause)
