package com.windclicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun `notes lose their markdown`() =
        assertEquals("Titolo\n\n• Nuovo logo\n• Più preciso", Updater.plainText("## Titolo\r\n\r\n- Nuovo **logo**\r\n* Più preciso\r\n"))

    @Test fun `higher version is newer`() = assertTrue(Updater.isNewer("1.2", "1.1"))
    @Test fun `numbers are not compared as text`() = assertTrue(Updater.isNewer("1.10", "1.9"))
    @Test fun `extra patch number is newer`() = assertTrue(Updater.isNewer("1.1.1", "1.1"))
    @Test fun `same version is not newer`() = assertFalse(Updater.isNewer("1.1.0", "1.1"))
    @Test fun `older version is not newer`() = assertFalse(Updater.isNewer("1.0", "1.1"))
}
