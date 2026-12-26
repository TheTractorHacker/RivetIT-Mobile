package com.foleyit.itflow.ui

import com.foleyit.itflow.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Test

class DepartmentTicketRouteTest {
    @Test fun departmentRouteCarriesTheDepartmentId() {
        assertEquals("tickets/create/client/7", Screen.CreateTicketForClient.go(7))
        assertEquals("tickets/create/client/{id}", Screen.CreateTicketForClient.route)
    }
}
