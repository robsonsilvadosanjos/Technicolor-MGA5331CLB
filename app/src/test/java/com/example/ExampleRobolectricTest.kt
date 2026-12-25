package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.NetworkInspector
import com.example.data.RouterPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34, 36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `network inspector safely reads active wifi capabilities`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        if (cm != null && activeNetwork != null) {
            val caps = ShadowNetworkCapabilities.newInstance()
            shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(cm).setNetworkCapabilities(activeNetwork, caps)
        }
        val info = NetworkInspector(context).readCurrentNetworkInfo()
        assertTrue("Expected non-null network connection kind", info.connectionKind.label.isNotBlank())
    }

    @Test
    fun `gateway credentials persist across repository instances and clear cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val writer = RouterPreferencesRepository(context)
        writer.saveGatewayCredentials(
            username = "operador",
            password = "SenhaRoteador#2026",
            loginPath = "/cgi-bin/login",
            readPath = "/goform/wifiStatus",
            remember = true
        )

        val reader = RouterPreferencesRepository(context)
        val stored = reader.preferencesFlow.first()
        assertTrue(stored.rememberGatewayCredentials)
        assertEquals("operador", stored.gatewayUsername)
        assertEquals("SenhaRoteador#2026", stored.gatewayPassword)
        assertEquals("/cgi-bin/login", stored.gatewayLoginPath)
        assertEquals("/goform/wifiStatus", stored.gatewayReadPath)

        writer.clearGatewayCredentials()
        val afterClear = reader.preferencesFlow.first()
        assertFalse(afterClear.rememberGatewayCredentials)
        assertEquals("admin", afterClear.gatewayUsername)
        assertEquals("", afterClear.gatewayPassword)
    }

    @Test
    fun `main activity launches and navigates across all tabs`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("topbar_router_phone_link").assertExists()
        composeTestRule.onNodeWithTag("nav_wifi").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wifi_admin_user_input").performScrollTo().performTextReplacement("tecnico")
        composeTestRule.onNodeWithTag("wifi_admin_password_input").performScrollTo().performTextReplacement("Chave123")
        composeTestRule.onNodeWithTag("wifi_remember_credentials_switch").performScrollTo().assertIsOn()
        composeTestRule.onNodeWithTag("wifi_remember_credentials_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wifi_remember_credentials_switch").assertIsOff()
        composeTestRule.onNodeWithTag("wifi_remember_credentials_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wifi_login_web_fallback_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_open_diagnostics_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        composeTestRule.waitForIdle()
    }
}
