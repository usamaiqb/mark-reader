package com.markreader.ui.reader

import androidx.annotation.StringRes
import com.markreader.R

/**
 * Everything the reader's menu can offer, one entry per action.
 *
 * [key] is stable and never shown: it is what a saved user arrangement of the menu (hide or
 * reorder) would store, so renaming an entry here must not change its key.
 */
enum class ReaderActionId(val key: String) {
    Contents("contents"),
    Search("search"),
    JumpBack("jump_back"),
    ViewMode("view_mode"),
    Surface("surface"),
    WrapCode("wrap_code"),
    KeepScreenOn("keep_screen_on"),
    Edit("edit"),
    Export("export"),
    Settings("settings"),
}

/** The groups the menu draws, in the order it draws them. */
enum class ReaderActionSection(@param:StringRes val titleRes: Int) {
    Read(R.string.reader_menu_section_read),
    View(R.string.reader_menu_section_view),
    File(R.string.reader_menu_section_file),
    App(R.string.reader_menu_section_app),
}

/**
 * One tile in the menu.
 *
 * @param checked null for a plain action; true or false for a toggle, which the menu draws filled
 *   when on.
 */
data class ReaderAction(
    val id: ReaderActionId,
    val section: ReaderActionSection,
    @param:StringRes val labelRes: Int,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
)

/**
 * The actions the menu opens on, most wanted first; the rest follow in menu order.
 *
 * A list of ids rather than a flag on each action, so a user's own choice can replace it later.
 */
val DefaultQuickActionIds: List<ReaderActionId> = listOf(
    ReaderActionId.Contents,
    ReaderActionId.Search,
    ReaderActionId.Edit,
    ReaderActionId.Surface,
)

/**
 * What the menu opens on: up to [count] of [actions], the [preferred] ones first in that order,
 * then the rest in menu order, so a document without a table of contents still fills its rows.
 *
 * Whatever does not fit waits behind "More". When everything fits, there is no "More".
 */
fun quickReaderActions(
    actions: List<ReaderAction>,
    count: Int,
    preferred: List<ReaderActionId> = DefaultQuickActionIds,
): List<ReaderAction> {
    val byId = actions.associateBy { it.id }
    val first = preferred.mapNotNull { byId[it] }
    return (first + (actions - first.toSet())).take(count)
}

/** What the reader knows about the open document when it builds its menu. */
data class ReaderActionState(
    val canShowOutline: Boolean,
    val canToggleViewMode: Boolean,
    val isRawMode: Boolean,
    val isSurfaceDark: Boolean,
    val isDrawnByPage: Boolean,
    val isCodeWrapEnabled: Boolean,
    val canEdit: Boolean,
    /** There is a place this document was jumped away from. */
    val canJumpBack: Boolean = false,
    /** The saved setting that keeps the screen from dimming while a document is open. */
    val isKeepScreenOn: Boolean = false,
)

/**
 * The actions a document offers, in menu order.
 *
 * The one place this is decided, so a format that offers something new changes this function and
 * nothing in the menu. An action that could never do anything for this document is left out rather
 * than shown disabled: a source file can never leave its mode, so a disabled toggle would never
 * enable.
 */
fun readerActionsFor(state: ReaderActionState): List<ReaderAction> = buildList {
    if (state.canShowOutline) {
        add(ReaderAction(ReaderActionId.Contents, ReaderActionSection.Read, R.string.toc_title))
    }
    // Search runs on both surfaces, so nothing gates it.
    add(ReaderAction(ReaderActionId.Search, ReaderActionSection.Read, R.string.viewer_search))
    // Every document can be jumped around in, so this is disabled until it has been, not absent.
    add(
        ReaderAction(
            ReaderActionId.JumpBack,
            ReaderActionSection.Read,
            R.string.action_jump_back,
            enabled = state.canJumpBack
        )
    )

    if (state.canToggleViewMode) {
        add(
            ReaderAction(
                ReaderActionId.ViewMode,
                ReaderActionSection.View,
                if (state.isRawMode) R.string.viewer_view_rendered else R.string.viewer_view_raw
            )
        )
    }
    // An action rather than a toggle: the flip lasts for the session, not across documents, and a
    // filled tile would promise a saved preference. Named for where it goes.
    add(
        ReaderAction(
            ReaderActionId.Surface,
            ReaderActionSection.View,
            if (state.isSurfaceDark) {
                R.string.viewer_switch_to_light_surface
            } else {
                R.string.viewer_switch_to_dark_surface
            }
        )
    )
    // Code blocks wrap in the page's rendering only; the text view has no code blocks to wrap.
    if (state.isDrawnByPage) {
        add(
            ReaderAction(
                ReaderActionId.WrapCode,
                ReaderActionSection.View,
                R.string.viewer_wrap_code_blocks,
                checked = state.isCodeWrapEnabled
            )
        )
    }

    // A toggle, unlike the surface: it is the saved setting, the same one Settings shows.
    add(
        ReaderAction(
            ReaderActionId.KeepScreenOn,
            ReaderActionSection.View,
            R.string.reader_keep_screen_on,
            checked = state.isKeepScreenOn
        )
    )

    if (state.canEdit) {
        add(ReaderAction(ReaderActionId.Edit, ReaderActionSection.File, R.string.action_edit))
    }
    add(ReaderAction(ReaderActionId.Export, ReaderActionSection.File, R.string.viewer_export_and_share))

    add(ReaderAction(ReaderActionId.Settings, ReaderActionSection.App, R.string.action_settings))
}
