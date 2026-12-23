package com.rix.mugenx.core.network

import kotlin.test.Test
import kotlin.test.assertEquals

/** The network log must not show the access key a private Worker has in its path. */
class HideAccessKeysTest {
    @Test
    fun `the key in the path of a worker is hidden`() {
        assertEquals(
            "--> GET https://rooms.example.workers.dev/██/version.json",
            hideAccessKeys("--> GET https://rooms.example.workers.dev/0123456789abcdef0123/version.json"),
        )
    }

    @Test
    fun `other addresses stay as they are`() {
        val line = "<-- 200 https://example.com/0123456789abcdef0123/index.json (12ms)"
        assertEquals(line, hideAccessKeys(line))
    }
}
