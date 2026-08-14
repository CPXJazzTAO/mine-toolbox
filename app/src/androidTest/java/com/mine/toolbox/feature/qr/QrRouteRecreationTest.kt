package com.mine.toolbox.feature.qr

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

internal class QrRouteRecreationTest {
    @get:Rule val compose = createAndroidComposeRule<QrRouteTestActivity>()

    @Test fun permission_history_survives_recreation_while_qr_input_does_not() {
        val fake = FakeQrRouteDependencies()
        compose.runOnIdle { QrRouteTestActivity.content = { QrToolRoute(fake.dependencies()) } }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-tab-scan").performClick()
        compose.onNodeWithTag("qr-start-scan").performClick()
        fake.rationale = true
        compose.runOnIdle { fake.permissionRequests.removeFirst()(false) }
        compose.onNodeWithTag("qr-retry-permission").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-input").performTextReplacement("temporary")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-input").assertTextContains("")
        compose.onNodeWithTag("qr-tab-scan").performClick()
        compose.onNodeWithTag("qr-start-scan").performClick()
        fake.rationale = false
        compose.runOnIdle { fake.permissionRequests.removeFirst()(false) }
        compose.onNodeWithTag("qr-open-settings").assertIsDisplayed()
    }

    @Test fun pending_document_result_after_recreation_is_consumed_without_stale_write() {
        val fake = FakeQrRouteDependencies()
        compose.runOnIdle { QrRouteTestActivity.content = { QrToolRoute(fake.dependencies()) } }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-input").performTextReplacement("not retained")
        compose.onNodeWithTag("qr-generate").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("qr-save").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("qr-save").performScrollTo().performClick()
        val pending = compose.runOnIdle { fake.documentRequests.removeFirst() }
        compose.activityRule.scenario.recreate()
        compose.runOnIdle { pending(Uri.parse("content://test/recreated.png")) }
        compose.onNodeWithTag("qr-input").assertTextContains("")
        compose.runOnIdle { assertEquals(0, fake.openCalls) }
    }
}
