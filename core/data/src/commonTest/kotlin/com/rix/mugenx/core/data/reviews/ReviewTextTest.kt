package com.rix.mugenx.core.data.reviews

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewTextTest {

    @Test
    fun `tmdb markdown and html`() {
        val raw = "**Great** film.\r\n\r\n\r\n<em>Really</em> _good_, see [here](https://x.y).<br/>Line &amp; more"
        assertEquals("Great film.\n\nReally good, see here.\nLine & more", ReviewText.clean(raw))
        assertEquals("Finding enlightenment\n\nA man", ReviewText.clean("_**Finding enlightenment**_\r\n\r\nA man"))
    }

    @Test
    fun `anilist tags, quotes and spoilers`() {
        val raw = """>#####___This review is spoiler-free.___
>#####*(Note: about the series.)*

~~~<p align="justify"><h1>**A journey**</h1></p>~~~
img220(https://i.imgur.com/x.png)
************
The ending ~!she dies!~ was great. youtube(abc123)
# ~~~Contains spoilers ~~~"""
        assertEquals(
            "This review is spoiler-free.\n(Note: about the series.)\n\nA journey\n\nThe ending [spoiler] was great.\nContains spoilers",
            ReviewText.clean(raw),
        )
    }
}
