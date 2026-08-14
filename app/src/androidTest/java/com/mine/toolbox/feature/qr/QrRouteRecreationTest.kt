package com.mine.toolbox.feature.qr

import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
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
import java.util.concurrent.atomic.AtomicInteger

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

    @Test fun in_flight_permission_rehydrates_new_route_and_grant_starts_scanner_once() {
        val fake = FakeQrRouteDependencies()
        val starts = AtomicInteger()
        compose.runOnIdle {
            QrRouteTestActivity.content = {
                QrToolRoute(fake.dependencies(), scanner = { active, ready, _, _ ->
                    LaunchedEffect(active) {
                        if (active) {
                            starts.incrementAndGet()
                            ready()
                        }
                    }
                })
            }
        }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-tab-scan").performClick()
        compose.onNodeWithTag("qr-start-scan").performClick()
        val result = compose.runOnIdle { fake.permissionRequests.removeFirst() }
        compose.activityRule.scenario.recreate()
        compose.runOnIdle { result(true) }
        compose.waitUntil(5_000) { starts.get() == 1 }
        compose.runOnIdle { assertEquals(1, starts.get()) }
        compose.onNodeWithTag("qr-tab-generate").performClick()
        compose.onNodeWithTag("qr-input").assertTextContains("")
    }

    @Test fun in_flight_denials_after_recreation_keep_ordinary_then_permanent_classification() {
        val fake = FakeQrRouteDependencies()
        compose.runOnIdle { QrRouteTestActivity.content = { QrToolRoute(fake.dependencies()) } }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("qr-tab-scan").performClick()
        compose.onNodeWithTag("qr-start-scan").performClick()
        val first = compose.runOnIdle { fake.permissionRequests.removeFirst() }
        compose.activityRule.scenario.recreate()
        fake.rationale = true
        compose.runOnIdle { first(false) }
        compose.onNodeWithTag("qr-retry-permission").assertIsDisplayed().performClick()
        val second = compose.runOnIdle { fake.permissionRequests.removeFirst() }
        compose.activityRule.scenario.recreate()
        fake.rationale = false
        compose.runOnIdle { second(false) }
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
