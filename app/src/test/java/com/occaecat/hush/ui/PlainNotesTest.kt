package com.occaecat.hush.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PlainNotesTest {
    @Test
    fun markdownBecomesPlainText() {
        assertEquals(
            "• More than one pair. See docs.\n• Bold and code",
            plainNotes("- More than one pair. See [docs](https://example.org).\n* **Bold** and `code`"),
        )
    }

    @Test
    fun aLeadingWhatsNewHeadingIsDropped() {
        assertEquals("• One\n\nAlso since 0.17.0\n• Two", plainNotes("\n## What’s new\n\n- One\n\n\n\n## Also since 0.17.0\n- Two\n"))
        assertEquals("• One", plainNotes("# what's NEW\n- One"))
    }

    @Test
    fun anyOtherFirstHeadingStays() {
        assertEquals("Fixes\n• One", plainNotes("## Fixes\n- One"))
        // Not a heading: an ordinary first line that happens to say it.
        assertEquals("What's new\n• One", plainNotes("What's new\n- One"))
    }
}
