package com.foleyit.itflow.data.repo

import com.google.gson.JsonParseException
import retrofit2.HttpException
import java.io.IOException

/**
 * True when a write failed without telling us whether the server did it: a timeout or lost connection, a server or
 * gateway error, or an unreadable reply. A 4xx is a clear refusal. Offering a plain retry after an unclear failure
 * can create the same thing twice.
 */
fun outcomeUnclear(e: Throwable): Boolean = when (e) {
    is IOException, is JsonParseException -> true
    is HttpException -> e.code() >= 500 || e.code() == 408
    else -> false
}
