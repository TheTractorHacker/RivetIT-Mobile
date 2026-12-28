package com.foleyit.itflow.data.repo

import com.foleyit.itflow.data.api.ApiClient
import com.foleyit.itflow.data.api.TicketSummary

/** The list endpoint returns at most this many tickets a page. */
private const val PAGE = 50

/** Above this many open tickets the counts would cost too many requests, so they are not shown. */
private const val MAX_PAGES = 4

fun countByDepartment(tickets: List<TicketSummary>): Map<String, Int> =
    tickets.mapNotNull { it.client?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()

/**
 * Open tickets per department name, or null when it cannot be counted exactly (too many, or a request failed).
 * The server sends no per-department totals, so they are added up from the open ticket list.
 */
suspend fun openTicketsByDepartment(): Map<String, Int>? = runCatching {
    val all = mutableListOf<TicketSummary>()
    var page = 1
    while (true) {
        val response = ApiClient.service().getTickets(status = "open", page = page, limit = PAGE)
        if (response.total > PAGE * MAX_PAGES) return null
        all += response.data
        if (response.data.isEmpty() || all.size >= response.total) break
        if (++page > MAX_PAGES) return null
    }
    countByDepartment(all.distinctBy { it.id })
}.getOrNull()
