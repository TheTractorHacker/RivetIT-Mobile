package com.foleyit.itflow.data.repo

import com.foleyit.itflow.data.Capabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Counts shown on the navigation entries: approvals waiting on me, and my overdue workflow tasks. */
class FeatureBadges {
    private val _approvals = MutableStateFlow(0)
    private val _overdueTasks = MutableStateFlow(0)
    val approvals: StateFlow<Int> = _approvals.asStateFlow()
    val overdueTasks: StateFlow<Int> = _overdueTasks.asStateFlow()

    private val _missing = MutableStateFlow(emptySet<Capabilities.Feature>())
    val missing: StateFlow<Set<Capabilities.Feature>> = _missing.asStateFlow()

    /** Record what a probe of [feature] told us. Only a 404 means "not on this server"; other failures say nothing. */
    fun probed(feature: Capabilities.Feature, failure: Throwable?) {
        if (failure == null) _missing.value = _missing.value - feature
        else if ((failure as? retrofit2.HttpException)?.code() == 404) _missing.value = _missing.value + feature
    }

    fun setApprovals(n: Int) { _approvals.value = n.coerceAtLeast(0) }
    fun setOverdueTasks(n: Int) { _overdueTasks.value = n.coerceAtLeast(0) }
    fun clear() { setApprovals(0); setOverdueTasks(0); _missing.value = emptySet() }

    companion object { val shared = FeatureBadges() }
}
