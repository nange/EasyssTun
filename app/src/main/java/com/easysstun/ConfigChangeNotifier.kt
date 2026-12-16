package com.easysstun

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/** 配置变更的唯一广播出口：setter 只写存储、不会自动重启隧道，运行中的隧道须由调用方显式 [notifyChanged]。 */
internal object ConfigChangeNotifier {

    /** 应用内动作：运行中的 [EasyssVpnService] 只监听这一个动作。 */
    const val ACTION_CONFIG_CHANGED = "com.easysstun.action.CONFIG_CHANGED"

    fun notifyChanged(context: Context) {
        context.sendBroadcast(
            Intent(ACTION_CONFIG_CHANGED).setPackage(context.packageName)
        )
    }

    /** 以非导出方式注册：只接收本应用发出的广播；API 31–32 由签名权限承担系统不支持的 RECEIVER_NOT_EXPORTED 限制。 */
    fun register(context: Context, receiver: BroadcastReceiver) {
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_CONFIG_CHANGED),
            "${context.packageName}.permission.INTERNAL_BROADCAST",
            null,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}
