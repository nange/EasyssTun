package com.easysstun

import android.content.Intent
import android.os.Build
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * 覆盖配置档表单：各参数字段保存前去掉首尾空白，超时参数必须落到配置档。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.TIRAMISU])
class ServerProfileActivityTest {

    @Before
    fun setUp() {
        PreferenceManager.getDefaultSharedPreferences(
            ApplicationProvider.getApplicationContext()
        ).edit().clear().commit()
        ProfileStore.resetForTests()
        VpnController.resetForTests()
    }

    @After
    fun tearDown() {
        ProfileStore.resetForTests()
        VpnController.resetForTests()
        PreferenceManager.getDefaultSharedPreferences(
            ApplicationProvider.getApplicationContext()
        ).edit().clear().commit()
    }

    private fun launch(profileId: String? = null): ServerProfileActivity {
        val intent = Intent(ApplicationProvider.getApplicationContext(), ServerProfileActivity::class.java)
        profileId?.let { intent.putExtra("profileId", it) }
        return Robolectric.buildActivity(ServerProfileActivity::class.java, intent).setup().get()
    }

    private fun ServerProfileActivity.field(id: Int): EditText = findViewById(id)

    private fun ServerProfileActivity.fillRequired() {
        field(R.id.profile_server).setText("example.com")
        field(R.id.profile_server_port).setText("443")
        field(R.id.profile_password).setText("secret")
    }

    private fun ServerProfileActivity.save() {
        findViewById<Button>(R.id.save_profile_button).performClick()
    }

    @Test
    fun newProfile_prefillsTheDefaultLocalPort() {
        val activity = launch()

        assertEquals(
            "A new profile must prefill the default local SOCKS port",
            Profile.DEFAULT_SOCKS_PORT.toString(),
            activity.field(R.id.profile_socks_port).text.toString()
        )
    }

    @Test
    fun save_trimsSurroundingWhitespaceOfEveryParameterField() {
        val activity = launch()
        activity.field(R.id.profile_name).setText("  My Server  ")
        activity.field(R.id.profile_server).setText(" example.com ")
        activity.field(R.id.profile_server_port).setText(" 8443 ")
        activity.field(R.id.profile_password).setText(" secret ")
        activity.field(R.id.profile_socks_port).setText(" 2081 ")
        activity.field(R.id.profile_server_name_indication).setText(" sni.example.com ")
        activity.field(R.id.profile_custom_ca).setText("\n-----BEGIN CERTIFICATE-----\nMOCK\n-----END CERTIFICATE-----\n")
        activity.field(R.id.profile_direct_file).setText(" example.org\n")
        activity.field(R.id.profile_proxy_file).setText(" example.net ")
        activity.field(R.id.profile_timeout).setText(" 45 ")
        activity.field(R.id.profile_h3_max_tx_mbps).setText(" 120 ")
        activity.field(R.id.profile_h3_max_rx_mbps).setText(" 240 ")

        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals("My Server", saved.name)
        assertEquals("example.com", saved.server)
        assertEquals(8443, saved.serverPort)
        assertEquals("secret", saved.password)
        assertEquals(2081, saved.socksPort)
        assertEquals("sni.example.com", saved.serverNameIndication)
        assertEquals("-----BEGIN CERTIFICATE-----\nMOCK\n-----END CERTIFICATE-----", saved.customCa)
        assertEquals("example.org", saved.directFile)
        assertEquals("example.net", saved.proxyFile)
        assertEquals(45, saved.timeout)
        assertEquals(120, saved.h3MaxTxMbps)
        assertEquals(240, saved.h3MaxRxMbps)
    }

    @Test
    fun save_storesTimeoutChosenByTheUser() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_timeout).setText(" 45 ")

        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals(45, saved.timeout)
        assertEquals(45, saved.timeoutSeconds())
    }

    @Test
    fun save_allowsBlankTimeoutAsNativeDefault() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_timeout).setText("   ")

        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertNull(saved.timeout)
        assertEquals("A blank timeout must leave libeasyss on its own default", 0, saved.timeoutSeconds())
    }

    @Test
    fun save_rejectsTimeoutOutsideTheNativeRange() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_timeout).setText("5")

        activity.save()

        assertTrue("An invalid timeout must not create a profile", ProfileStore.get(activity).all().isEmpty())
        assertEquals(
            "Timeout must be a whole number of seconds (15–60)",
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun save_rejectsANonNumericServerPort() {
        val activity = launch()
        activity.field(R.id.profile_server).setText("example.com")
        activity.field(R.id.profile_server_port).setText("abc")
        activity.field(R.id.profile_password).setText("secret")

        activity.save()

        assertTrue("An invalid port must not create a profile", ProfileStore.get(activity).all().isEmpty())
        assertEquals(
            activity.getString(R.string.error_port_invalid),
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun save_rejectsAnOutOfRangeLocalSocksPort() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_socks_port).setText("70000")

        activity.save()

        assertTrue("An invalid local port must not create a profile", ProfileStore.get(activity).all().isEmpty())
        assertEquals(
            activity.getString(R.string.error_port_invalid),
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun save_blankLocalSocksPort_fallsBackToTheDefault() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_socks_port).setText("   ")

        activity.save()

        assertEquals(Profile.DEFAULT_SOCKS_PORT, ProfileStore.get(activity).all().single().socksPort)
    }

    @Test
    fun parameterField_isTrimmedWhenItLosesFocus() {
        val activity = launch()
        val server = activity.field(R.id.profile_server)
        server.setText("  example.com  ")

        // 获得焦点时不动文本，避免与光标位置打架。
        server.onFocusChangeListener.onFocusChange(server, true)
        assertEquals("  example.com  ", server.text.toString())
        // 失焦时立即去掉多余空白。
        server.onFocusChangeListener.onFocusChange(server, false)
        assertEquals("example.com", server.text.toString())
    }

    @Test
    fun edit_showsTheStoredTimeout() {
        val profile = Profile(
            id = "timeout-profile",
            name = "Server",
            server = "example.com",
            serverPort = 443,
            password = "secret",
            timeout = 50
        )
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(profile)

        val activity = launch(profileId = profile.id)

        assertEquals("50", activity.field(R.id.profile_timeout).text.toString())
    }

    @Test
    fun edit_roundTripsEverySpinnerValue() {
        val profile = Profile(
            id = "spinner-profile",
            name = "Server",
            server = "example.com",
            serverPort = 443,
            password = "secret",
            encryption = "aes-256-gcm",
            proxyRule = "direct",
            outbound = "h3",
            logLevel = "debug",
            enableQuic = true,
            ipv6Rule = "disable",
            h3Congestion = "brutal",
            h3MaxTxMbps = 120,
            h3MaxRxMbps = 240,
        )
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(profile)

        val activity = launch(profileId = profile.id)
        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals("aes-256-gcm", saved.encryption)
        assertEquals("direct", saved.proxyRule)
        assertEquals("h3", saved.outbound)
        assertEquals("debug", saved.logLevel)
        assertEquals(true, saved.enableQuic)
        assertEquals("disable", saved.ipv6Rule)
        assertEquals("brutal", saved.h3Congestion)
        assertEquals(120, saved.h3MaxTxMbps)
        assertEquals(240, saved.h3MaxRxMbps)
    }

    @Test
    fun newProfile_prefillsAndSavesHttp3Defaults() {
        val activity = launch()

        assertEquals("30", activity.field(R.id.profile_h3_max_tx_mbps).text.toString())
        assertEquals("50", activity.field(R.id.profile_h3_max_rx_mbps).text.toString())
        assertEquals(
            "Outbound protocol should default to auto",
            0,
            activity.findViewById<Spinner>(R.id.profile_outbound).selectedItemPosition,
        )
        assertEquals(
            "HTTP/3 congestion should default to auto",
            0,
            activity.findViewById<Spinner>(R.id.profile_h3_congestion).selectedItemPosition,
        )

        activity.fillRequired()
        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals("auto", saved.outbound)
        assertEquals("auto", saved.h3Congestion)
        assertEquals(30, saved.h3MaxTxMbps)
        assertEquals(50, saved.h3MaxRxMbps)
    }

    @Test
    fun save_storesSelectedTransportAndHttp3Settings() {
        val activity = launch()
        activity.fillRequired()
        activity.findViewById<Spinner>(R.id.profile_outbound).setSelection(1)
        activity.findViewById<Spinner>(R.id.profile_h3_congestion).setSelection(1)
        activity.field(R.id.profile_h3_max_tx_mbps).setText("77")
        activity.field(R.id.profile_h3_max_rx_mbps).setText("88")

        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals("h2", saved.outbound)
        assertEquals("bbr", saved.h3Congestion)
        assertEquals(77, saved.h3MaxTxMbps)
        assertEquals(88, saved.h3MaxRxMbps)
    }

    @Test
    fun edit_legacyNativeOutboundDisplaysAndSavesAuto() {
        val profile = Profile(
            id = "legacy-outbound",
            name = "Server",
            server = "example.com",
            serverPort = 443,
            password = "secret",
            outbound = "native",
        )
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(profile)

        val activity = launch(profileId = profile.id)

        assertEquals(
            "Legacy native outbound should be shown as auto",
            0,
            activity.findViewById<Spinner>(R.id.profile_outbound).selectedItemPosition,
        )
        assertEquals("30", activity.field(R.id.profile_h3_max_tx_mbps).text.toString())
        assertEquals("50", activity.field(R.id.profile_h3_max_rx_mbps).text.toString())

        activity.save()

        assertEquals("auto", ProfileStore.get(activity).all().single().outbound)
    }

    @Test
    fun save_rejectsHttp3BandwidthOutsideTheNativeRange() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_h3_max_tx_mbps).setText("10001")

        activity.save()

        assertTrue("An invalid H3 bandwidth must not create a profile", ProfileStore.get(activity).all().isEmpty())
        assertEquals(
            activity.getString(
                R.string.error_h3_bandwidth_invalid,
                Profile.MIN_H3_BANDWIDTH_MBPS,
                Profile.MAX_H3_BANDWIDTH_MBPS,
            ),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun save_rejectsBlankHttp3Bandwidth() {
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_h3_max_rx_mbps).setText("   ")

        activity.save()

        assertTrue("A blank H3 bandwidth must not create a profile", ProfileStore.get(activity).all().isEmpty())
        assertEquals(
            activity.getString(
                R.string.error_h3_bandwidth_invalid,
                Profile.MIN_H3_BANDWIDTH_MBPS,
                Profile.MAX_H3_BANDWIDTH_MBPS,
            ),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun save_rejectsADuplicateNameIgnoringCaseAndSurroundingSpace() {
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(
            Profile(
                id = "existing",
                name = "Office",
                server = "office.example.com",
                serverPort = 443,
                password = "secret",
            )
        )
        val activity = launch()
        activity.fillRequired()
        activity.field(R.id.profile_name).setText("  office  ")

        activity.save()

        assertEquals(
            "A duplicate name must not create a second profile",
            1,
            ProfileStore.get(activity).all().size
        )
        assertEquals(
            activity.getString(R.string.error_name_duplicate, "office"),
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun save_rejectsADuplicateDefaultName() {
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(
            Profile(
                id = "existing",
                name = "example.com:443",
                server = "example.com",
                serverPort = 443,
                password = "secret",
            )
        )
        val activity = launch()
        activity.fillRequired()

        activity.save()

        assertEquals(
            "A blank name falls back to server:port, which is already taken",
            1,
            ProfileStore.get(activity).all().size
        )
        assertEquals(
            activity.getString(R.string.error_name_duplicate, "example.com:443"),
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun save_allowsEditingAProfileWithoutChangingItsName() {
        val profile = Profile(
            id = "same-name",
            name = "Office",
            server = "example.com",
            serverPort = 443,
            password = "secret",
        )
        ProfileStore.get(ApplicationProvider.getApplicationContext()).add(profile)
        val activity = launch(profileId = profile.id)
        activity.field(R.id.profile_password).setText("new-secret")

        activity.save()

        val saved = ProfileStore.get(activity).all().single()
        assertEquals("Office", saved.name)
        assertEquals("new-secret", saved.password)
    }

    @Test
    fun launchWithAMissingProfileFinishesWithAnError() {
        val activity = launch(profileId = "deleted-before-open")

        assertTrue("the form must not stay open for a deleted profile", activity.isFinishing)
        assertEquals(
            activity.getString(R.string.error_profile_missing),
            ShadowToast.getTextOfLatestToast()
        )
    }

    @Test
    fun saveAfterTheProfileWasDeletedReportsAnErrorInsteadOfSuccess() {
        val profile = Profile(
            id = "deleted-while-open",
            name = "Server",
            server = "example.com",
            serverPort = 443,
            password = "secret",
        )
        val store = ProfileStore.get(ApplicationProvider.getApplicationContext())
        store.add(profile)
        val activity = launch(profileId = profile.id)
        store.delete(profile.id)

        activity.save()

        assertTrue("the form must not stay open after the profile disappeared", activity.isFinishing)
        assertEquals(
            "the user must not be told the profile was updated",
            activity.getString(R.string.error_profile_missing),
            ShadowToast.getTextOfLatestToast()
        )
        assertTrue("the deleted profile must not come back", ProfileStore.get(activity).all().isEmpty())
    }
}
