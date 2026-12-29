package com.foleyit.itflow.ui.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveClipboardTest {
    @Test
    fun `clears the password it copied`() {
        assertTrue(SensitiveClipboard.shouldClear("Password abc", "Password abc"))
    }

    @Test
    fun `clears when the background app cannot read the clipboard`() {
        assertTrue(SensitiveClipboard.shouldClear(null, "Password abc"))
    }

    @Test
    fun `leaves a later copy that it can see`() {
        assertFalse(SensitiveClipboard.shouldClear("Username", "Password abc"))
        assertFalse(SensitiveClipboard.shouldClear("Password def", "Password abc"))
    }
}
