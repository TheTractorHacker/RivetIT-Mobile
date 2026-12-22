package com.foleyit.itflow.data.api

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.Headers

class ProfileUpdateRequestTest {

    @Test
    fun `a rejected password change does not end the session`() {
        val headers = ApiService::class.java.methods.first { it.name == "updateProfile" }
            .getAnnotation(Headers::class.java)?.value.orEmpty()
        assertTrue(headers.any { it.startsWith(ApiClient.KEEP_SESSION_ON_401) })
    }

    @Test
    fun `totp_code is sent only when given`() {
        fun json(r: UpdateProfileRequest) = JsonParser.parseString(Gson().toJson(r)).asJsonObject
        assertFalse(json(UpdateProfileRequest("n", "e@example.test")).has("totp_code"))
        assertEquals("123456", json(UpdateProfileRequest("n", "e@example.test", totpCode = "123456"))["totp_code"].asString)
    }
}
