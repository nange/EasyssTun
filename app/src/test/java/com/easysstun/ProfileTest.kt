package com.easysstun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 覆盖 Profile：序列化、默认值、相等性，以及「数字字段存成字符串」的旧 JSON 迁移。
 */
class ProfileTest {

    private fun createFullProfile() = Profile(
        id = "test-id-001",
        name = "My Server",
        server = "example.com",
        serverPort = 443,
        password = "secret123",
        encryption = "aes-256-gcm",
        proxyRule = "bypass_lan",
        outbound = "h3",
        logLevel = "debug",
        enableQuic = true,
        ipv6Rule = "ipv6_only",
        serverNameIndication = "sni.example.com",
        customCa = "-----BEGIN CERTIFICATE-----\nMOCK",
        directFile = "direct_domains_list",
        proxyFile = "proxy_domains_list",
        socksPort = 2080,
        timeout = 45,
        h3Congestion = "brutal",
        h3MaxTxMbps = 120,
        h3MaxRxMbps = 240,
    )

    private fun minimalProfile() = Profile(
        id = "min-timeout",
        name = "Min Server",
        server = "min.example.com",
        serverPort = 443,
        password = "pw",
    )

    // ── 序列化往返与默认值 ─────────────────────────────────

    @Test
    fun serializeThenDeserialize_producesEqualProfile() {
        val original = createFullProfile()
        val encoded = appJson.encodeToString(Profile.serializer(), original)
        val decoded = appJson.decodeFromString(Profile.serializer(), encoded)

        assertEquals("Deserialized profile should equal original", original, decoded)
        assertEquals("ID should survive round-trip", original.id, decoded.id)
        assertEquals("Name should survive round-trip", original.name, decoded.name)
        assertEquals("Server should survive round-trip", original.server, decoded.server)
        assertEquals("Ports must survive round-trip as numbers", 443, decoded.serverPort)
        assertEquals("Timeout must survive round-trip as a number", 45, decoded.timeout)
        assertEquals("The QUIC flag must survive round-trip", true, decoded.enableQuic)
        assertEquals("ipv6Rule should survive round-trip", "ipv6_only", decoded.ipv6Rule)
        assertEquals("h3", decoded.outbound)
        assertEquals("brutal", decoded.h3Congestion)
        assertEquals(120, decoded.h3MaxTxMbps)
        assertEquals(240, decoded.h3MaxRxMbps)
    }

    @Test
    fun serializeThenDeserialize_minimalProfile_preservesDefaults() {
        val encoded = appJson.encodeToString(Profile.serializer(), minimalProfile())
        val decoded = appJson.decodeFromString(Profile.serializer(), encoded)

        assertEquals("min-timeout", decoded.id)
        assertEquals("Default encryption should be chacha20-poly1305", "chacha20-poly1305", decoded.encryption)
        assertEquals("Default proxyRule should be auto", "auto", decoded.proxyRule)
        assertEquals("Default outbound should be auto", "auto", decoded.outbound)
        assertEquals("Default logLevel should be info", "info", decoded.logLevel)
        assertEquals("Default enableQuic should be false", false, decoded.enableQuic)
        assertEquals("Default ipv6Rule should be auto", "auto", decoded.ipv6Rule)
        assertEquals("Default serverNameIndication should be empty", "", decoded.serverNameIndication)
        assertEquals("Default customCa should be empty", "", decoded.customCa)
        assertEquals("Default directFile should be empty", "", decoded.directFile)
        assertEquals("Default proxyFile should be empty", "", decoded.proxyFile)
        assertEquals("Default socksPort should be 4080", Profile.DEFAULT_SOCKS_PORT, decoded.socksPort)
        assertEquals("Default timeout should be 30", Profile.DEFAULT_TIMEOUT, decoded.timeout)
        assertEquals("Default h3Congestion should be auto", "auto", decoded.h3Congestion)
        assertEquals("Default h3MaxTxMbps should be 30", 30, decoded.h3MaxTxMbps)
        assertEquals("Default h3MaxRxMbps should be 50", 50, decoded.h3MaxRxMbps)
    }

    @Test
    fun copy_createsEqualProfile() {
        val original = createFullProfile()
        val copied = original.copy()
        assertEquals("Copy should equal original", original, copied)
        assertNotSame("Copy should be a different instance", original, copied)
    }

    @Test
    fun copy_withChangedFields_createsDifferentProfile() {
        val original = createFullProfile()
        val modified = original.copy(name = "New Name", serverPort = 9090)

        assertEquals("ID should be unchanged", original.id, modified.id)
        assertEquals("Name should be updated", "New Name", modified.name)
        assertEquals("Server port should be updated", 9090, modified.serverPort)
        assertNotEquals("Modified profile should not equal original", original, modified)
    }

    @Test
    fun profilesWithSameId_areEqual() {
        val p1 = createFullProfile()
        val p2 = createFullProfile()
        assertEquals("Identical profiles should be equal", p1, p2)
        assertEquals("Hash codes should match for equal objects", p1.hashCode(), p2.hashCode())
    }

    @Test
    fun profilesWithDifferentId_areNotEqual() {
        val p1 = createFullProfile()
        val p2 = createFullProfile().copy(id = "different-id")
        assertNotEquals("Different IDs should make profiles not equal", p1, p2)
    }

    @Test
    fun jsonWithUnknownKeys_isIgnored() {
        val jsonWithExtra = """
            {
                "id": "extra-keys-test",
                "name": "Test",
                "server": "s.example.com",
                "serverPort": 443,
                "password": "pw",
                "unknownField": "should be ignored",
                "anotherUnknown": 123
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), jsonWithExtra)
        assertEquals("extra-keys-test", profile.id)
        assertEquals("Test", profile.name)
        assertEquals("s.example.com", profile.server)
    }

    @Test
    fun allFieldsSerialized_producesValidJson() {
        val encoded = appJson.encodeToString(Profile.serializer(), createFullProfile())

        assertTrue("JSON should contain id", encoded.contains("\"id\":\"test-id-001\""))
        assertTrue("JSON should contain encryption", encoded.contains("\"encryption\":\"aes-256-gcm\""))
        assertTrue("JSON should contain customCa", encoded.contains("\"customCa\""))
        assertFalse("JSON must no longer contain the removed disableWarmUp key", encoded.contains("disableWarmUp"))
        assertTrue("JSON should contain directFile", encoded.contains("\"directFile\":\"direct_domains_list\""))
        assertTrue("JSON should contain proxyFile", encoded.contains("\"proxyFile\":\"proxy_domains_list\""))
        // 类型化模型写出数字与布尔值，不写字符串。
        assertTrue("ports must be serialized as numbers", encoded.contains("\"serverPort\":443"))
        assertTrue("the quic flag must be serialized as a boolean", encoded.contains("\"enableQuic\":true"))
        assertTrue("h3 bandwidth must be serialized as numbers", encoded.contains("\"h3MaxTxMbps\":120"))
        assertTrue("h3 congestion must be serialized", encoded.contains("\"h3Congestion\":\"brutal\""))
    }

    // ── 旧 JSON 迁移 ───────────────────────────────────

    @Test
    fun legacyJsonWithStringFields_isMigratedToTypedValues() {
        // 旧版本落盘的字符串字段形态，必须继续能解码。
        val legacyJson = """
            {
                "id": "legacy-ports",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": "8443",
                "password": "pw",
                "enableQuic": "true",
                "socksPort": "2081",
                "timeout": "45"
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), legacyJson)

        assertEquals(8443, profile.serverPort)
        assertEquals(2081, profile.socksPort)
        assertEquals(45, profile.timeout)
        assertEquals("a legacy \"true\" string must become a boolean", true, profile.enableQuic)
    }

    @Test
    fun legacyJsonWithFalseQuicString_decodesAsFalse() {
        val legacyJson = """
            {"id":"q","name":"Q","server":"s","serverPort":"443","password":"pw","enableQuic":"false"}
        """.trimIndent()

        assertEquals(false, appJson.decodeFromString(Profile.serializer(), legacyJson).enableQuic)
    }

    @Test
    fun legacyJsonWithBlankNumericFields_decodesAsUnconfigured() {
        // 旧表单允许本地端口与超时留空，空串表示未配置。
        val legacyJson = """
            {
                "id": "legacy-blank",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": "443",
                "password": "pw",
                "socksPort": "",
                "timeout": "   "
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), legacyJson)

        assertNull("a blank local port means the default", profile.socksPort)
        assertEquals("the stats port falls back to the default", 5080, profile.statsPort())
        assertNull("a blank timeout means the native default", profile.timeout)
        assertEquals(0, profile.timeoutSeconds())
    }

    @Test
    fun legacyJsonWithUnparseableValues_decodesAsUnconfigured() {
        val legacyJson = """
            {
                "id": "legacy-invalid",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": "abc",
                "password": "pw",
                "socksPort": "not-a-port"
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), legacyJson)

        assertNull("an unparseable server port falls back to the native default", profile.serverPort)
        assertNull("an unparseable local port falls back to the default", profile.socksPort)
        assertEquals("the stats port still falls back to the default", 5080, profile.statsPort())
    }

    @Test
    fun jsonWithLegacyDisableWarmUpKey_isIgnored() {
        // 旧配置档仍带已删除的 disableWarmUp 键，删字段不能让解码失败。
        val legacyJson = """
            {
                "id": "legacy",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": "443",
                "password": "pw",
                "disableWarmUp": "true",
                "enableQuic": "true"
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), legacyJson)
        assertEquals("legacy", profile.id)
        assertEquals("legacy.example.com", profile.server)
        assertEquals(true, profile.enableQuic)
    }

    @Test
    fun jsonWithoutTimeoutKey_fallsBackToDefaultTimeout() {
        val legacyJson = """
            {
                "id": "legacy-timeout",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": "443",
                "password": "pw"
            }
        """.trimIndent()

        assertEquals(Profile.DEFAULT_TIMEOUT, appJson.decodeFromString(Profile.serializer(), legacyJson).timeout)
    }

    @Test
    fun legacyJsonWithoutTransportSettings_usesAutoAndClientH3Defaults() {
        val legacyJson = """
            {
                "id": "legacy-transport",
                "name": "Legacy",
                "server": "legacy.example.com",
                "serverPort": 443,
                "password": "pw",
                "outbound": "native"
            }
        """.trimIndent()

        val profile = appJson.decodeFromString(Profile.serializer(), legacyJson)

        assertEquals("auto", profile.outboundProtocol())
        assertEquals("auto", profile.h3CongestionMode())
        assertEquals(30, profile.effectiveH3MaxTxMbps())
        assertEquals(50, profile.effectiveH3MaxRxMbps())
    }

    @Test
    fun timeout_survivesSerializationRoundTrip() {
        val original = createFullProfile().copy(timeout = 45)
        val decoded = appJson.decodeFromString(Profile.serializer(), appJson.encodeToString(Profile.serializer(), original))

        assertEquals(45, decoded.timeout)
        assertEquals(original, decoded)
    }

    // ── 统计端点：SOCKS 端口 + 1000 ──────────────────────

    @Test
    fun statsPort_withDefaultSocksPort_returns5080() {
        val profile = createFullProfile().copy(socksPort = Profile.DEFAULT_SOCKS_PORT)
        assertEquals("Default socks port 4080 should map to stats port 5080", 5080, profile.statsPort())
    }

    @Test
    fun statsUrl_withDefaultSocksPort_usesPort5080() {
        val profile = createFullProfile().copy(socksPort = Profile.DEFAULT_SOCKS_PORT)
        assertEquals("http://127.0.0.1:5080/stats", profile.statsUrl())
    }

    @Test
    fun statsPort_withCustomSocksPort_followsPortPlus1000() {
        val profile = createFullProfile().copy(socksPort = 1080)
        assertEquals("Socks port 1080 should map to stats port 2080", 2080, profile.statsPort())
        assertEquals("http://127.0.0.1:2080/stats", profile.statsUrl())
    }

    @Test
    fun statsPort_withUnconfiguredSocksPort_fallsBackToDefault() {
        assertEquals("A missing socks port should fall back to 5080", 5080, createFullProfile().copy(socksPort = null).statsPort())
        assertEquals(
            "A missing socks port should fall back to the default URL",
            "http://127.0.0.1:5080/stats",
            createFullProfile().copy(socksPort = null).statsUrl(),
        )
    }

    @Test
    fun defaultStatsUrl_pointsToDefaultStatsPort() {
        assertEquals("http://127.0.0.1:5080/stats", Profile.defaultStatsUrl())
    }

    // ── 超时：对应 native `-t/--timeout` ────────────────

    @Test
    fun defaultTimeout_isNativeDefault() {
        assertEquals(30, Profile.DEFAULT_TIMEOUT)
        assertEquals("Default timeout should be 30 seconds", Profile.DEFAULT_TIMEOUT, minimalProfile().timeout)
    }

    @Test
    fun parseTimeoutSeconds_acceptsWholeNumbersWithinRange() {
        assertEquals(Profile.MIN_TIMEOUT_SECONDS, parseTimeoutSeconds("15"))
        assertEquals(Profile.MAX_TIMEOUT_SECONDS, parseTimeoutSeconds("60"))
        assertEquals(45, parseTimeoutSeconds("45"))
        assertEquals("Surrounding whitespace must be ignored", 45, parseTimeoutSeconds("  45\t"))
    }

    @Test
    fun parseTimeoutSeconds_blankMeansNativeDefault() {
        assertEquals("Blank timeout means \"let the native default apply\"", 0, parseTimeoutSeconds(""))
        assertEquals(0, parseTimeoutSeconds("   "))
    }

    @Test
    fun parseTimeoutSeconds_rejectsOutOfRangeAndNonNumericValues() {
        assertNull("Below the native range", parseTimeoutSeconds("14"))
        assertNull("Above the native range", parseTimeoutSeconds("61"))
        assertNull(parseTimeoutSeconds("0"))
        assertNull(parseTimeoutSeconds("-30"))
        assertNull(parseTimeoutSeconds("abc"))
        assertNull(parseTimeoutSeconds("30s"))
        assertNull(parseTimeoutSeconds("30.5"))
    }

    @Test
    fun timeoutSeconds_mapsFieldOntoNativeValue() {
        assertEquals(0, minimalProfile().copy(timeout = null).timeoutSeconds())
        assertEquals(45, minimalProfile().copy(timeout = 45).timeoutSeconds())
        assertEquals(
            "A hand-edited out-of-range value falls back to the native default",
            0,
            minimalProfile().copy(timeout = 999).timeoutSeconds(),
        )
    }

    // ── 配置档表单的端口解析 ─────────────────────────────

    @Test
    fun parsePortOrNull_acceptsRealPorts() {
        assertEquals(1, parsePortOrNull("1"))
        assertEquals(443, parsePortOrNull("443"))
        assertEquals(65535, parsePortOrNull("65535"))
        assertEquals("Surrounding whitespace must be ignored", 8443, parsePortOrNull("  8443 "))
    }

    @Test
    fun parsePortOrNull_blankMeansUnconfigured() {
        assertNull(parsePortOrNull(""))
        assertNull(parsePortOrNull("   "))
    }

    @Test
    fun parsePortOrNull_rejectsInvalidPorts() {
        assertNull(parsePortOrNull("0"))
        assertNull(parsePortOrNull("65536"))
        assertNull(parsePortOrNull("-1"))
        assertNull(parsePortOrNull("abc"))
        assertNull(parsePortOrNull("443.0"))
    }

    // ── 出口协议、HTTP/3 拥塞控制与带宽 ───────────────────

    @Test
    fun normalizeOutboundProtocol_mapsCanonicalValuesAliasesAndUnknown() {
        assertEquals("auto", normalizeOutboundProtocol("auto"))
        assertEquals("h2", normalizeOutboundProtocol(" H2 "))
        assertEquals("h3", normalizeOutboundProtocol("h3"))
        assertEquals("auto", normalizeOutboundProtocol("native"))
        assertEquals("h3", normalizeOutboundProtocol("quic"))
        assertEquals("auto", normalizeOutboundProtocol(""))
        assertEquals("auto", normalizeOutboundProtocol("invalid"))
    }

    @Test
    fun normalizeH3Congestion_acceptsKnownModesAndFallsBackToAuto() {
        assertEquals("auto", normalizeH3Congestion(" AUTO "))
        assertEquals("bbr", normalizeH3Congestion("BBR"))
        assertEquals("brutal", normalizeH3Congestion(" brutal\n"))
        assertEquals("auto", normalizeH3Congestion(""))
        assertEquals("auto", normalizeH3Congestion("cubic"))
    }

    @Test
    fun parseH3BandwidthMbps_acceptsWholeNumbersWithinRange() {
        assertEquals(1, parseH3BandwidthMbps("1"))
        assertEquals(10000, parseH3BandwidthMbps(" 10000 "))
        assertEquals(120, parseH3BandwidthMbps("\t120\n"))
    }

    @Test
    fun parseH3BandwidthMbps_rejectsBlankOutOfRangeAndNonIntegers() {
        assertNull(parseH3BandwidthMbps(""))
        assertNull(parseH3BandwidthMbps("   "))
        assertNull(parseH3BandwidthMbps("0"))
        assertNull(parseH3BandwidthMbps("-30"))
        assertNull(parseH3BandwidthMbps("10001"))
        assertNull(parseH3BandwidthMbps("30.5"))
        assertNull(parseH3BandwidthMbps("30Mbps"))
    }

    @Test
    fun effectiveH3Bandwidth_usesDefaultsForMissingOrInvalidStoredValues() {
        val defaults = minimalProfile()
        assertEquals(30, defaults.effectiveH3MaxTxMbps())
        assertEquals(50, defaults.effectiveH3MaxRxMbps())

        assertEquals(1, defaults.copy(h3MaxTxMbps = 1).effectiveH3MaxTxMbps())
        assertEquals(10000, defaults.copy(h3MaxRxMbps = 10000).effectiveH3MaxRxMbps())
        assertEquals(30, defaults.copy(h3MaxTxMbps = null).effectiveH3MaxTxMbps())
        assertEquals(50, defaults.copy(h3MaxRxMbps = 0).effectiveH3MaxRxMbps())
        assertEquals(30, defaults.copy(h3MaxTxMbps = 10001).effectiveH3MaxTxMbps())
        assertEquals(50, defaults.copy(h3MaxRxMbps = -1).effectiveH3MaxRxMbps())
    }
}
