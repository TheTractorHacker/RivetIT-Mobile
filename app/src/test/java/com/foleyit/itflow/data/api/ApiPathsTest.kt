package com.foleyit.itflow.data.api

import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * The server runs a direct `/api/v1/<name>.php` request as a bare script that skips the router and
 * answers 200 with an empty body, so every call has to use the routed name without ".php".
 */
class ApiPathsTest {
    @Test fun `no api call addresses a php file directly`() {
        val paths = ApiService::class.java.declaredMethods.flatMap {
            listOfNotNull(it.getAnnotation(GET::class.java)?.value, it.getAnnotation(POST::class.java)?.value)
        }
        assertEquals(emptyList<String>(), paths.filter { it.substringBefore('?').endsWith(".php") })
    }
}
