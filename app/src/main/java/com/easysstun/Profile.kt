package com.easysstun

import io.github.nange.easyss.config.SimpleConfig
import kotlinx.serialization.Serializable
import java.util.Locale

/** 一个已保存的服务器配置档。端口、超时、HTTP/3 带宽与 QUIC 开关是类型化字段，
 * 旧版本把它们存成字符串，故用 [LenientIntSerializer]/[LenientBooleanSerializer] 解码兼容、写入时归一化。
 * `null` 表示旧配置未设置或值损坏，由 native 侧默认值兜底。 */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    val server: String,
    @Serializable(with = LenientIntSerializer::class)
    val serverPort: Int? = null,
    val password: String,
    val encryption: String = "chacha20-poly1305",
    val proxyRule: String = "auto",
    val outbound: String = DEFAULT_OUTBOUND_PROTOCOL,
    val logLevel: String = "info",
    @Serializable(with = LenientBooleanSerializer::class)
    val enableQuic: Boolean = false,
    val ipv6Rule: String = "auto",
    val serverNameIndication: String = "",
    val customCa: String = "",
    val directFile: String = "",
    val proxyFile: String = "",
    @Serializable(with = LenientIntSerializer::class)
    val socksPort: Int? = DEFAULT_SOCKS_PORT,
    @Serializable(with = LenientIntSerializer::class)
    val timeout: Int? = DEFAULT_TIMEOUT,
    val h3Congestion: String = DEFAULT_H3_CONGESTION,
    @Serializable(with = LenientIntSerializer::class)
    val h3MaxTxMbps: Int? = DEFAULT_H3_MAX_TX_MBPS,
    @Serializable(with = LenientIntSerializer::class)
    val h3MaxRxMbps: Int? = DEFAULT_H3_MAX_RX_MBPS,
) {
    companion object {
        /** 新建配置档预填的本地 SOCKS 端口；已存配置档端口缺失或无法解析时也用它兜底。 */
        const val DEFAULT_SOCKS_PORT = 4080
        const val STATS_PORT_OFFSET = 1000

        /** 新建配置档预填的超时秒数；配置档 timeout 为空时同样套用。与 easyss 的 `config.DefaultTimeout`（`-t` 默认值）一致。 */
        const val DEFAULT_TIMEOUT = 30

        /** native 超时的合法区间（秒）：easyss 的 idle/dial/DNS/轮换超时都由它派生，只接受 15-60。 */
        const val MIN_TIMEOUT_SECONDS = 15
        const val MAX_TIMEOUT_SECONDS = 60

        /** easyss 的客户端 HTTP/3 默认带宽（Mbps）与合法区间；带宽按每条 QUIC 连接计算，不是总量上限。 */
        const val DEFAULT_H3_MAX_TX_MBPS = 30
        const val DEFAULT_H3_MAX_RX_MBPS = 50
        const val MIN_H3_BANDWIDTH_MBPS = 1
        const val MAX_H3_BANDWIDTH_MBPS = 10000

        const val DEFAULT_OUTBOUND_PROTOCOL = "auto"
        const val DEFAULT_H3_CONGESTION = "auto"

        private const val STATS_URL_FORMAT = "http://127.0.0.1:%d/stats"

        /** 默认 SOCKS 端口对应的统计 URL（即 5080），无当前配置档时使用。 */
        fun defaultStatsUrl(): String =
            String.format(Locale.ROOT, STATS_URL_FORMAT, DEFAULT_SOCKS_PORT + STATS_PORT_OFFSET)
    }

    /** 本地 HTTP 统计端口，由 SOCKS 端口派生：easyss 约定 HTTPPort = SocksPort + 1000。 */
    fun statsPort(): Int = (socksPort ?: DEFAULT_SOCKS_PORT) + STATS_PORT_OFFSET

    /** 本地 HTTP 统计端点 URL，如 http://127.0.0.1:5080/stats。 */
    fun statsUrl(): String = String.format(Locale.ROOT, STATS_URL_FORMAT, statsPort())

    /** 交给 native 的基础超时（秒），等价 easyss 的 `-t/--timeout`：缺失或越界（手改）返回 0，由 libeasyss 自身默认值兜底。 */
    fun timeoutSeconds(): Int =
        timeout?.takeIf { it in MIN_TIMEOUT_SECONDS..MAX_TIMEOUT_SECONDS } ?: 0

    /** 规整后的出口协议；旧值 `native`、`quic` 与空白按 libeasyss 的别名规则迁移。 */
    fun outboundProtocol(): String = normalizeOutboundProtocol(outbound)

    fun h3CongestionMode(): String = normalizeH3Congestion(h3Congestion)

    /** 档案缺失或手改越界时，按客户端默认值下发，避免向 native 传入非法速率。 */
    fun effectiveH3MaxTxMbps(): Int =
        h3MaxTxMbps?.takeIf { it in MIN_H3_BANDWIDTH_MBPS..MAX_H3_BANDWIDTH_MBPS }
            ?: DEFAULT_H3_MAX_TX_MBPS

    fun effectiveH3MaxRxMbps(): Int =
        h3MaxRxMbps?.takeIf { it in MIN_H3_BANDWIDTH_MBPS..MAX_H3_BANDWIDTH_MBPS }
            ?: DEFAULT_H3_MAX_RX_MBPS
}

/** 出口协议统一为 libeasyss 接受的规范值；`native`/空白是旧默认，`quic` 是 `h3` 的别名。 */
fun normalizeOutboundProtocol(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "h2" -> "h2"
    "h3", "quic" -> "h3"
    else -> "auto"
}

/** 拥塞模式统一为小写规范值；未知值回落 `auto`，避免把拼错的值交给会拒绝它的 native。 */
fun normalizeH3Congestion(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).takeIf { it in H3_CONGESTIONS } ?: Profile.DEFAULT_H3_CONGESTION

private val H3_CONGESTIONS = setOf("auto", "bbr", "brutal")

internal data class NativeTransportSettings(
    val outboundProtocol: String,
    val h3Congestion: String,
    val h3MaxTxMbps: Long,
    val h3MaxRxMbps: Long,
)

internal fun Profile.nativeTransportSettings(): NativeTransportSettings = NativeTransportSettings(
    outboundProtocol = outboundProtocol(),
    h3Congestion = h3CongestionMode(),
    h3MaxTxMbps = effectiveH3MaxTxMbps().toLong(),
    h3MaxRxMbps = effectiveH3MaxRxMbps().toLong(),
)

/** 解析表单里的超时（秒）：忽略首尾空白，空串返回 0 表示未配置，由 native 默认值兜底。
 * 非整数或超出 [Profile.MIN_TIMEOUT_SECONDS]..[Profile.MAX_TIMEOUT_SECONDS] 返回 `null`，调用方须当作输入错误上报。 */
fun parseTimeoutSeconds(raw: String): Int? {
    val text = raw.trim()
    if (text.isEmpty()) return 0
    val seconds = text.toIntOrNull() ?: return null
    return seconds.takeIf { it in Profile.MIN_TIMEOUT_SECONDS..Profile.MAX_TIMEOUT_SECONDS }
}

/** 解析 HTTP/3 带宽（Mbps）：只接受 1–10000 的整数；空串也非法，因为界面始终保存具体值。 */
fun parseH3BandwidthMbps(raw: String): Int? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    return text.toIntOrNull()?.takeIf {
        it in Profile.MIN_H3_BANDWIDTH_MBPS..Profile.MAX_H3_BANDWIDTH_MBPS
    }
}

/** 解析表单里的端口：忽略首尾空白，空串或非 1..65535 的整数返回 `null`。
 * 允许留空的调用方（本地 SOCKS 端口）要另看原文才能区分「未配置」与「非法」。 */
fun parsePortOrNull(raw: String): Int? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    return text.toIntOrNull()?.takeIf { it in 1..65535 }
}

/** 由配置档构造 AAR 版 easyss 的 SimpleConfig。纯函数：辅助文件（自定义 CA、直连/代理规则）由 [ProfileConfigWriter] 预先写出，
 * [paths] 指明位置且故意必填——忘了写文件的调用方不能静默启动一份丢掉这些文件的配置。 */
internal fun Profile.buildSimpleConfig(paths: ProfileConfigPaths): SimpleConfig {
    val config = SimpleConfig()
    val transport = nativeTransportSettings()

    config.setServer(server)
    config.setServerPort(serverPort?.toLong() ?: 443L)
    config.setPassword(password)
    config.setMethod(encryption)
    config.setProxyRule(proxyRule)
    config.setOutboundProto(transport.outboundProtocol)
    config.setH3Congestion(transport.h3Congestion)
    config.setH3MaxTxMbps(transport.h3MaxTxMbps)
    config.setH3MaxRxMbps(transport.h3MaxRxMbps)
    config.setLogLevel(logLevel)
    config.setEnableQUIC(enableQuic)
    config.setIPV6Rule(ipv6Rule)

    var sni = serverNameIndication
    if (sni.isBlank()) {
        sni = server
    }
    config.setSN(sni)

    config.setLocalPort((socksPort ?: Profile.DEFAULT_SOCKS_PORT).toLong())

    // 与 easyss 的 `-t/--timeout` 是同一个旋钮：所有 idle/dial 超时由它派生，0 沿用 native 默认值。
    config.setTimeout(timeoutSeconds().toLong())

    if (paths.customCa != null) {
        config.setCAPath(paths.customCa)
    }

    if (paths.directFile != null) {
        config.setDirectFile(paths.directFile)
    }

    if (paths.proxyFile != null) {
        config.setProxyFile(paths.proxyFile)
    }

    return config
}
