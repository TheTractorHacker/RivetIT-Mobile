package com.foleyit.itflow.data

import com.foleyit.itflow.data.Capabilities.Feature
import com.foleyit.itflow.data.repo.FeatureBadges
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class FeatureSupportTest {
    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    private fun caps(b: FeatureBadges) = Capabilities(isAdmin = true, missing = b.missing.value)

    @Test fun `a 404 hides only that feature until it answers again`() {
        val b = FeatureBadges()
        b.probed(Feature.APPROVALS, http(404))
        assertFalse(caps(b).canUseApprovals())
        assertTrue(caps(b).canUseTasks()); assertTrue(caps(b).canRequest())
        b.probed(Feature.APPROVALS, null)
        assertTrue(caps(b).canUseApprovals())
    }

    @Test fun `no permission or no network does not hide a feature`() {
        val b = FeatureBadges()
        b.probed(Feature.TASKS, http(403))
        b.probed(Feature.TASKS, java.io.IOException("offline"))
        assertTrue(caps(b).canUseTasks())
    }
}
