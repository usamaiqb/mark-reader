package com.markreader.ui.reader

import android.view.KeyEvent
import com.markreader.renderer.RendererAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageKeysTest {

    @Test
    fun `page keys always scroll`() {
        for (volumeKeys in listOf(true, false)) {
            assertEquals(PageStep.Down, pageStepFor(KeyEvent.KEYCODE_PAGE_DOWN, volumeKeys))
            assertEquals(PageStep.Up, pageStepFor(KeyEvent.KEYCODE_PAGE_UP, volumeKeys))
        }
    }

    @Test
    fun `volume keys scroll only when the setting is on`() {
        assertEquals(PageStep.Down, pageStepFor(KeyEvent.KEYCODE_VOLUME_DOWN, volumeKeysScroll = true))
        assertEquals(PageStep.Up, pageStepFor(KeyEvent.KEYCODE_VOLUME_UP, volumeKeysScroll = true))
        assertNull(pageStepFor(KeyEvent.KEYCODE_VOLUME_DOWN, volumeKeysScroll = false))
        assertNull(pageStepFor(KeyEvent.KEYCODE_VOLUME_UP, volumeKeysScroll = false))
    }

    @Test
    fun `other keys are left alone`() {
        assertNull(pageStepFor(KeyEvent.KEYCODE_SPACE, volumeKeysScroll = true))
        assertNull(pageStepFor(KeyEvent.KEYCODE_BACK, volumeKeysScroll = true))
        assertNull(pageStepFor(KeyEvent.KEYCODE_VOLUME_MUTE, volumeKeysScroll = true))
    }

    @Test
    fun `the page steps by the same share of the screen as the text view`() {
        val host = RendererAssets.read("android-host.js")
        val share = Regex("""const PAGE_STEP_SHARE = ([0-9.]+);""").find(host)?.groupValues?.get(1)

        assertEquals(PAGE_STEP_SHARE, share?.toFloat())
        assertTrue("the page has the method Kotlin calls", "\tscrollPage(json) {" in host)
    }
}
