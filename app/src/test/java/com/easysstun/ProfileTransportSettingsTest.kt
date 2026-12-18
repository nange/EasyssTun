package com.easysstun

import org.junit.Assert.assertEquals
import org.junit.Test

/** 覆盖配置档到 native 传输参数的桥接；SimpleConfig 依赖 gojni，JVM 测试改验其纯数据映射。 */
class ProfileTransportSettingsTest {

    private fun profile(
        outbound: String = "auto",
        h3Congestion: String = "auto",
        h3MaxTxMbps: Int? = Profile.DEFAULT_H3_MAX_TX_MBPS,
        h3MaxRxMbps: Int? = Profile.DEFAULT_H3_MAX_RX_MBPS,
    ) = Profile(
        id = "simple-config-test",
        name = "Simple Config",
        server = "example.com",
        serverPort = 443,
        password = "secret",
        outbound = outbound,
        h3Congestion = h3Congestion,
        h3MaxTxMbps = h3MaxTxMbps,
        h3MaxRxMbps = h3MaxRxMbps,
    )

    @Test
    fun nativeTransportSettings_writesTransportAndHttp3Settings() {
        val settings = profile(
            outbound = "h3",
            h3Congestion = "brutal",
            h3MaxTxMbps = 120,
            h3MaxRxMbps = 240,
        ).nativeTransportSettings()

        assertEquals("h3", settings.outboundProtocol)
        assertEquals("brutal", settings.h3Congestion)
        assertEquals(120L, settings.h3MaxTxMbps)
        assertEquals(240L, settings.h3MaxRxMbps)
    }

    @Test
    fun nativeTransportSettings_migratesLegacyProtocolAndSkipsInvalidStoredValues() {
        val settings = profile(
            outbound = "native",
            h3Congestion = " CUBIC ",
            h3MaxTxMbps = 0,
            h3MaxRxMbps = null,
        ).nativeTransportSettings()

        assertEquals("auto", settings.outboundProtocol)
        assertEquals("auto", settings.h3Congestion)
        assertEquals(30L, settings.h3MaxTxMbps)
        assertEquals(50L, settings.h3MaxRxMbps)
    }

    @Test
    fun nativeTransportSettings_acceptsH3AliasAndBandwidthBoundaries() {
        val settings = profile(
            outbound = "quic",
            h3Congestion = " BBR ",
            h3MaxTxMbps = 10000,
            h3MaxRxMbps = 1,
        ).nativeTransportSettings()

        assertEquals("h3", settings.outboundProtocol)
        assertEquals("bbr", settings.h3Congestion)
        assertEquals(10000L, settings.h3MaxTxMbps)
        assertEquals(1L, settings.h3MaxRxMbps)
    }
}
