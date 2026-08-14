package com.mine.toolbox.feature.qr

import org.junit.Assert.assertEquals
import org.junit.Test

class QrRouteSessionTest {
    @Test fun permission_result_is_delivered_once_whether_it_arrives_before_or_after_attach() {
        val before = QrRouteSession()
        val beforeEvents = mutableListOf<Pair<Boolean, Boolean>>()
        before.beginPermissionRequest()
        before.deliverPermissionResult(true)
        before.attach({}, { granted, requestedBefore -> beforeEvents += granted to requestedBefore }, {})
        before.attach({}, { granted, requestedBefore -> beforeEvents += granted to requestedBefore }, {})
        assertEquals(listOf(true to false), beforeEvents)

        val after = QrRouteSession()
        val afterEvents = mutableListOf<Pair<Boolean, Boolean>>()
        after.beginPermissionRequest()
        after.attach({}, { granted, requestedBefore -> afterEvents += granted to requestedBefore }, {})
        after.deliverPermissionResult(false)
        after.deliverPermissionResult(false)
        assertEquals(listOf(false to false), afterEvents)
    }
}
