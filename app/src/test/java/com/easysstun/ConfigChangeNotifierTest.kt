package com.easysstun

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S, Build.VERSION_CODES.TIRAMISU])
class ConfigChangeNotifierTest {

    @Test
    fun registerReceivesOwnConfigChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var received = 0
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                received++
            }
        }

        ConfigChangeNotifier.register(context, receiver)
        try {
            ConfigChangeNotifier.notifyChanged(context)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, received)
        } finally {
            context.unregisterReceiver(receiver)
        }
    }
}
