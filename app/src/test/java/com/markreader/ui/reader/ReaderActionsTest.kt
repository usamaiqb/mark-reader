package com.markreader.ui.reader

import com.markreader.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderActionsTest {

    /** A rendered Markdown document that can be edited: every action is on offer. */
    private val markdown = ReaderActionState(
        canShowOutline = true,
        canToggleViewMode = true,
        isRawMode = false,
        isSurfaceDark = false,
        isDrawnByPage = true,
        isCodeWrapEnabled = true,
        canEdit = true,
    )

    private fun ids(state: ReaderActionState) = readerActionsFor(state).map { it.id }

    private fun action(state: ReaderActionState, id: ReaderActionId) =
        readerActionsFor(state).single { it.id == id }

    @Test
    fun `a rendered Markdown document offers everything, in section order`() {
        assertEquals(ReaderActionId.entries, ids(markdown))
        val sections = readerActionsFor(markdown).map { it.section }
        assertEquals(sections.sorted(), sections)
    }

    @Test
    fun `plain text has no outline, no mode to switch and no code to wrap`() {
        val plainText = markdown.copy(
            canShowOutline = false,
            canToggleViewMode = false,
            isDrawnByPage = false,
        )

        assertEquals(
            listOf(
                ReaderActionId.Search,
                ReaderActionId.JumpBack,
                ReaderActionId.Surface,
                ReaderActionId.KeepScreenOn,
                ReaderActionId.Edit,
                ReaderActionId.Export,
                ReaderActionId.Settings,
            ),
            ids(plainText)
        )
    }

    @Test
    fun `a file that cannot be edited offers no Edit`() {
        assertFalse(ReaderActionId.Edit in ids(markdown.copy(canEdit = false)))
    }

    @Test
    fun `the view mode tile names the mode it switches to`() {
        assertEquals(R.string.viewer_view_raw, action(markdown, ReaderActionId.ViewMode).labelRes)
        assertEquals(
            R.string.viewer_view_rendered,
            action(markdown.copy(isRawMode = true), ReaderActionId.ViewMode).labelRes
        )
    }

    @Test
    fun `the surface tile names the surface it switches to, and is not a toggle`() {
        val light = action(markdown, ReaderActionId.Surface)
        val dark = action(markdown.copy(isSurfaceDark = true), ReaderActionId.Surface)

        assertEquals(R.string.viewer_switch_to_dark_surface, light.labelRes)
        assertEquals(R.string.viewer_switch_to_light_surface, dark.labelRes)
        assertNull(light.checked)
    }

    @Test
    fun `wrap code is a toggle that follows the setting`() {
        assertTrue(action(markdown, ReaderActionId.WrapCode).checked == true)
        assertTrue(
            action(markdown.copy(isCodeWrapEnabled = false), ReaderActionId.WrapCode).checked == false
        )
    }

    @Test
    fun `keep screen on is a toggle that follows the setting, on every surface`() {
        assertTrue(action(markdown, ReaderActionId.KeepScreenOn).checked == false)
        assertTrue(action(markdown.copy(isKeepScreenOn = true), ReaderActionId.KeepScreenOn).checked == true)
        assertTrue(ReaderActionId.KeepScreenOn in ids(markdown.copy(isDrawnByPage = false)))
    }

    @Test
    fun `the menu opens on the preferred actions, then the rest in menu order`() {
        val quick = quickReaderActions(readerActionsFor(markdown), count = 12).map { it.id }

        assertEquals(
            listOf(
                ReaderActionId.Contents,
                ReaderActionId.Search,
                ReaderActionId.Edit,
                ReaderActionId.Surface,
                ReaderActionId.JumpBack,
                ReaderActionId.ViewMode,
                ReaderActionId.WrapCode,
                ReaderActionId.KeepScreenOn,
                ReaderActionId.Export,
                ReaderActionId.Settings,
            ),
            quick
        )
    }

    @Test
    fun `a missing preferred action leaves no gap`() {
        val plainText = markdown.copy(
            canShowOutline = false,
            canToggleViewMode = false,
            isDrawnByPage = false,
        )
        val quick = quickReaderActions(readerActionsFor(plainText), count = 4).map { it.id }

        assertEquals(
            listOf(ReaderActionId.Search, ReaderActionId.Edit, ReaderActionId.Surface, ReaderActionId.JumpBack),
            quick
        )
    }

    @Test
    fun `what does not fit is left for More`() {
        val actions = readerActionsFor(markdown)

        assertEquals(4, quickReaderActions(actions, count = 4).size)
        assertEquals(actions.size, quickReaderActions(actions, count = 12).size)
    }

    @Test
    fun `jump back is always offered, and enabled once there is somewhere to go`() {
        assertFalse(action(markdown, ReaderActionId.JumpBack).enabled)
        assertTrue(action(markdown.copy(canJumpBack = true), ReaderActionId.JumpBack).enabled)
    }

    @Test
    fun `action keys are unique`() {
        val keys = ReaderActionId.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}
