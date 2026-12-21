package io.github.kebasaa.littlewardrobes.data.sync.transport

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The tests of [TlsTransportTest] under Robolectric, which installs Conscrypt as the first security
 * provider: the TLS, keys and certificates of a phone, not those of the JVM.
 */
@RunWith(RobolectricTestRunner::class)
class TlsTransportRobolectricTest : TlsTransportTest()
