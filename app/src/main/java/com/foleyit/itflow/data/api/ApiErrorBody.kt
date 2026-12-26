package com.foleyit.itflow.data.api

/**
 * The server's `{"error": "..."}` reply. It lives in data.api because the shrinker rules keep only
 * this package; a class Gson reads anywhere else loses its fields in the release build.
 */
data class ApiErrorBody(val error: String?)
