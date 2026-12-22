package com.foleyit.itflow.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build renames or removes fields of any class the shrinker rules do not keep, and
 * Gson then reads nothing into it. The rules keep data.api; this keeps every class Gson reads
 * inside it. Debug builds are not shrunk, so they never show this fault.
 */
class ReadClassesAreKeptTest {
    private val main = File("src/main/java/com/foleyit/itflow")
    private val sources = main.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test
    fun everyClassReadByGsonIsKeptByTheShrinker() {
        assertTrue("run from the app module", sources.isNotEmpty())
        val read = sources.flatMap { file ->
            Regex("""fromJson\([^\n]*?(\w+)::class\.java""").findAll(file.readText()).map { it.groupValues[1] }.toList()
        }.toSet() - "Map"
        val kept = sources.filter { it.parentFile?.path?.replace('\\', '/')?.endsWith("data/api") == true }
            .joinToString("\n") { it.readText() }
        assertEquals(emptyList<String>(), read.filterNot { Regex("""class $it\b""").containsMatchIn(kept) })
        assertTrue(File("proguard-rules.pro").readText().contains("-keep class com.foleyit.itflow.data.api.**"))
    }
}
