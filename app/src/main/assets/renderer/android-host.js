// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 DigiGate

/*---------------------------------------------------------------------------------------------
 *  The JS half of the Android host — hand-written, not generated. See MANIFEST.md.
 *
 *  It does five things and nothing else:
 *
 *    1. installs `window.markreader` as a `DocumentHost`, on top of the `@JavascriptInterface`
 *       object Kotlin injects as `__mdrHost`;
 *    2. builds the one `DocumentView` this page holds, and forwards the events Compose has to
 *       draw from — the outline, the active heading, the match count — out through `__mdrHost`;
 *    3. exposes `window.__mdrPage` for Kotlin to drive through `evaluateJavascript`;
 *    4. builds standalone HTML files for export, off the same engine the view draws with but
 *       without touching it — see `buildExportHtml`;
 *    5. reads and restores the reading position as a source line — see "the reading line".
 *
 *  **The two directions are deliberately separate objects.** `window.markreader` is the
 *  contract in `host.ts` — the narrow surface the shared document module is allowed to assume,
 *  which on Android is `capabilities`, `openExternal`, `openPath` and `readFile`. `__mdrPage`
 *  is this page's own control surface, which is nobody's contract and can change freely, and the
 *  event forwarding above is its inbound half and equally ours to change. The desktop bridge
 *  conflates them because there the shell *is* the page; here the shell is Compose, so keeping
 *  them apart is what stops app concerns leaking into the host contract.
 *
 *  `showInFolder` is absent, not stubbed. Android has no file manager to reveal into, and the
 *  contract says a host that cannot do something omits it — `capabilitiesOf()` then reports
 *  `revealInFolder: false` and `document.ts` makes the click inert instead of throwing.
 *
 *  Ownership of the document is Kotlin's. `openPath` does not read the file here even though
 *  `readFile` could: SAF permission, the encoding decision, recents and the resume position all
 *  live on the Kotlin side, and a document that changed underneath them would be invisible.
 *  So the flow is always page -> `openPath` -> Kotlin reads -> `__mdrPage.showDocument`.
 *--------------------------------------------------------------------------------------------*/

import { getConfig, parseConfig, setConfig, setHostDefaults } from './config.js';
import { DocumentView } from './document.js';
import { MarkdownItEngine } from './engine.js';
import { NO_CAPABILITIES } from './host.js';
import { prepareForDocument } from './lazy.js';
import { getPlugins } from './plugins.js';
import { setDocumentHtml } from './sanitizer.js';
import { asLocalResourceUri, getResourceOrigin, setResourceOrigin } from './util.js';

/**
 * Where document resources are served from, and the one string this file shares with
 * `DocumentResourceHandler.kt`. The path prefix keeps the SAF space clear of `/assets/`, which
 * is the renderer's own files.
 */
const RESOURCE_PREFIX = '/__mdr';

/**
 * Stand-in for the Kotlin bridge, so this page still loads in a plain browser — `npm run
 * serve:esm` in the desktop repo, with the page copied in — instead of throwing at module
 * scope. Not a fallback for a real device: if this is what is installed there, the
 * `addJavascriptInterface` call did not happen and nothing will work.
 */
const NO_BRIDGE = {
	ready: () => console.warn('[host] no Kotlin bridge; running detached'),
	rendered: path => console.info('[host] rendered', path),
	openPath: path => console.info('[host] openPath', path),
	openExternal: url => console.info('[host] openExternal', url),
	outline: json => console.info('[host] outline', json),
	activeHeading: slug => console.info('[host] activeHeading', slug),
	findState: (index, total) => console.info('[host] findState', index, total),
	readingLine: (path, line) => console.info('[host] readingLine', path, line),
	jumpedFrom: (path, line) => console.info('[host] jumpedFrom', path, line),
	exported: (id, html) => console.info('[host] exported', id, html?.length ?? 'failed'),
};

const bridge = window.__mdrHost ?? NO_BRIDGE;

// The host knows its own origin and says so, rather than being sniffed for. Whatever is set
// here has to be reachable under the page's CSP — it is, as `'self'`.
setResourceOrigin(location.origin + RESOURCE_PREFIX);

/**
 * Reading defaults for a phone, replacing the desktop set `config.js` ships.
 *
 * 14px over 22px in a Segoe-first stack is a mouse-and-keyboard reading size. These are the
 * baseline the reader's stored settings are then applied over, which is why they go in through
 * `setHostDefaults` and not `setConfig`.
 */
setHostDefaults({
	fontSize: 16,
	lineHeight: 26,
	fontFamily: 'system-ui, -apple-system, "Roboto", "Noto Sans", "Droid Sans", sans-serif',
});

// --------------------------------------------------------------------------- the host

/** @type {import('./host.js').DocumentHost} */
const host = {
	// Stated, not probed. Android has no file manager to reveal into, no native window behind
	// the page, and no watcher on a SAF tree.
	capabilities: NO_CAPABILITIES,

	/**
	 * A same-origin fetch, not a second bridge — which is the whole reason the page is served
	 * by `WebViewAssetLoader` rather than `loadDataWithBaseURL`. Document text and document
	 * images then travel one seam, so `DocumentResourceHandler.kt` is the only thing that has
	 * to know what a virtual path means.
	 *
	 * Goes through the renderer's own `asLocalResourceUri` rather than reimplementing it, so
	 * there is exactly one place a path becomes a URL.
	 */
	async readFile(filePath) {
		try {
			const response = await fetch(asLocalResourceUri(filePath));
			return response.ok ? { path: filePath, text: await response.text() } : undefined;
		} catch (error) {
			// Reaches logcat through WebChromeClient.onConsoleMessage.
			console.error(`readFile ${filePath}: ${error}`);
			return undefined;
		}
	},

	async openPath(filePath) {
		bridge.openPath(filePath);
	},

	/**
	 * The scheme allowlist is on the Kotlin side, in `ExternalLinks.kt`. `document.ts` checks
	 * `^(https?|mailto):` before it calls and the sanitizer strips `javascript:` before that,
	 * but a link in an untrusted document must not be the thing that decides what the platform
	 * launches — so the last check is the one that cannot be routed around.
	 */
	async openExternal(url) {
		bridge.openExternal(url);
	},

	// showInFolder: deliberately absent.
};

/*
 * `defineProperty`, not assignment, and non-writable. Named access on the window object
 * exposes every element id as a global, so a document with an element id of `markreader`
 * would otherwise shadow the host. Stage 1 of the spike lost an hour to exactly that with
 * mermaid. `addJavascriptInterface` already makes `__mdrHost` a real own property, so that
 * half is safe; this half is ours to get right.
 */
Object.defineProperty(window, 'markreader', {
	value: Object.freeze(host),
	enumerable: true,
	writable: false,
	configurable: false,
});

// --------------------------------------------------------------------------- the view

const view = new DocumentView({
	root: document.getElementById('markdown-body'),
	host,
});

/*
 * Kotlin already knows which document it pushed; what it cannot see is whether the pixels
 * landed. Two frames after the render, they have. That is the signal a loading state is
 * dismissed on, and the one the spike measured first paint with.
 */
view.on('document', doc => {
	if (doc) {
		requestAnimationFrame(() => requestAnimationFrame(() => bridge.rendered(doc.path)));
	}
});

/*
 * The outline and the find state are the two things Compose has to draw that only the page
 * knows, so they leave as events rather than being asked for. `document.js` recomputes both on
 * every render — a theme switch, a live reload, a document opened by following a link — and
 * Kotlin has no way to notice that happened.
 *
 * The outline crosses as JSON because it is a list. The other two are primitives, which
 * `addJavascriptInterface` marshals on its own, so wrapping them in an object would only give
 * the Kotlin side something to parse.
 *
 * The active heading is `undefined` in a document with no headings at all; `''` carries that
 * across, because a `@JavascriptInterface` String parameter is a poor place to learn the
 * difference between a missing argument and a null one.
 *
 * The find state's query is dropped: the app is holding the query, and it is only ever told
 * the answer to something it asked. What it cannot know is the count.
 */
view.on('headings', headings => bridge.outline(JSON.stringify(headings)));
view.on('activeHeading', slug => bridge.activeHeading(slug ?? ''));
view.on('find', state => bridge.findState(state.index, state.total));

/**
 * The code font, held here rather than in `config.js`.
 *
 * The app has a code-font setting and the shared configuration has no key for one — code takes
 * `--vscode-editor-font-family` from the theme shim, which is a *palette* value. Adding a key
 * to `config.ts` is desktop work, and desktop has no bundled monospace to point it at, so this
 * host carries the setting alone: `parseConfig` would drop it, which is why it is read off the
 * raw payload in `applyConfig` and kept here instead of going through `setConfig`.
 *
 * Undefined until the app sends one, which leaves the theme's own stack in place.
 *
 * @type {string | undefined}
 */
let codeFontFamily;

/**
 * The one setting `parseConfig` does not validate, validated the same way it would be.
 *
 * Optional chaining because callers pass a payload that may not be an object at all, and a
 * `null` from `JSON.parse` would otherwise throw here rather than being ignored.
 *
 * @returns {string | undefined} the family, or undefined for anything that is not one.
 */
function validCodeFontFamily(raw) {
	const family = raw?.codeFontFamily;
	return typeof family === 'string' && family.trim().length > 0 ? family : undefined;
}

/**
 * Writes the three typography custom properties `markdown.css` reads, and the one it reads for
 * code.
 *
 * Nothing in the renderer does this today — `fontSize`, `lineHeight` and `fontFamily` are in
 * `config.ts` and are read by no one, so `markdown.css` falls back to its own `14px` — which is
 * a desktop-sized default on a phone. Delete this and its call sites the moment the shared
 * renderer applies its own configuration.
 *
 * The code family goes on the **body**, not on `<html>` with the other three. `theme.css`
 * declares `--vscode-editor-font-family` on `body.vscode-dark` and `body.vscode-light`, and a
 * custom property declared on a nearer ancestor wins — so a value set on `<html>` would be
 * shadowed by the theme and silently do nothing. An inline style on the body beats a class rule.
 */
function applyTypography() {
	const config = getConfig();
	const style = document.documentElement.style;
	style.setProperty('--markdown-font-size', `${config.fontSize}px`);
	style.setProperty('--markdown-line-height', `${config.lineHeight}px`);
	style.setProperty('--markdown-font-family', config.fontFamily);
	if (codeFontFamily) {
		document.body.style.setProperty('--vscode-editor-font-family', codeFontFamily);
	}
}

// ---------------------------------------------------------------------- the reading line

/*
 * The reading position, as a source line rather than a pixel offset, so it survives a rotation,
 * a font change and a switch to raw mode. The engine marks each block with the source line it
 * starts on (`data-line`); a position between two blocks is interpolated between their lines, the
 * way VS Code's preview syncs its scroll to the editor. The line is fractional for that reason,
 * and the last block runs to the end of the source, so a code file, which is one fenced block,
 * still resolves to the line being read.
 */

/** Headroom above the reading line, so a restored line is not flush against the chrome. */
const READING_LINE_HEADROOM = 18;

/** How long the scroll has to rest before the reading line is reported. */
const READING_LINE_REPORT_DELAY_MS = 250;

/** How long a restored line is held in place while late images and diagrams change the layout. */
const READING_LINE_PIN_MS = 3000;

/**
 * How much of the visible reading area `scrollPage` moves. Less than all of it, so the last lines
 * of one screen are still in view on the next. Kotlin's `PAGE_STEP_SHARE` is the same number.
 */
const PAGE_STEP_SHARE = 0.9;

/**
 * The blocks that carry a source line, in document order, with the line each starts on. A fenced
 * block's line is on its `<code>`, so its `<pre>` stands in for it. A list's own line is the same
 * as its first item's, which is the better element to measure; and a block that is not drawn has
 * no position to measure.
 *
 * @returns {{ element: Element, line: number }[]}
 */
function lineBlocks() {
	const root = view.root;
	const blocks = [];
	for (const element of root.querySelectorAll('[data-line]')) {
		const line = Number(element.getAttribute('data-line'));
		if (!Number.isFinite(line) || element.tagName === 'UL' || element.tagName === 'OL') {
			continue;
		}
		const measured = element.tagName === 'CODE' && element.parentElement?.tagName === 'PRE'
			? element.parentElement
			: element;
		if (measured.getClientRects().length > 0) {
			blocks.push({ element: measured, line });
		}
	}
	return blocks;
}

/** How many lines the showing document's source has: where the last block ends. */
function sourceLineCount() {
	const text = view.currentDocument?.text ?? '';
	let count = 1;
	for (let i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) {
		count++;
	}
	return count;
}

/**
 * The block a position falls in, and where the next one starts: its line and its top, in the
 * scroll area's coordinates. The last block runs to the end of the source and its own bottom.
 */
function spanAfter(blocks, index) {
	const block = blocks[index];
	const next = blocks.slice(index + 1).find(candidate => candidate.line > block.line);
	return next
		? { line: next.line, top: view.scroll.fromTop(next.element.getBoundingClientRect().top) }
		: { line: Math.max(block.line + 1, sourceLineCount()), top: view.scroll.fromTop(block.element.getBoundingClientRect().bottom) };
}

/*
 * Inside a fenced code block, lines are measured off the text rather than interpolated: a block
 * is one element however long it is, and wrapped lines make its lines uneven, so a code file read
 * by interpolation drifts by dozens of lines. The fence is the block's own line, so its first line
 * of code is the line after it.
 */

/** The `<code>` of a fenced block, or undefined for any other block. */
function codeOf(block) {
	return block.element.tagName === 'PRE' ? block.element.querySelector('code') ?? undefined : undefined;
}

/** The text node `offset` characters into `element`, and the offset within it. */
function textPosition(element, offset) {
	const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
	let remaining = offset;
	let last;
	for (let node = walker.nextNode(); node; node = walker.nextNode()) {
		if (remaining < node.length) {
			return { node, offset: remaining };
		}
		remaining -= node.length;
		last = node;
	}
	return remaining === 0 && last ? { node: last, offset: last.length } : undefined;
}

/** How many characters into `element` a position in one of its text nodes is. */
function textOffset(element, target, offset) {
	const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
	let total = 0;
	for (let node = walker.nextNode(); node; node = walker.nextNode()) {
		if (node === target) {
			return total + offset;
		}
		total += node.length;
	}
	return undefined;
}

/** The client top of the start of line `n` of `code`, counted from 0, or undefined past its end. */
function topOfCodeLine(code, n) {
	const text = code.textContent ?? '';
	let offset = 0;
	for (let i = 0; i < n; i++) {
		const newline = text.indexOf('\n', offset);
		if (newline < 0) {
			return undefined;
		}
		offset = newline + 1;
	}
	if (offset >= text.length) {
		return undefined;
	}
	const position = textPosition(code, offset);
	if (!position) {
		return undefined;
	}
	const range = document.createRange();
	range.setStart(position.node, position.offset);
	range.setEnd(position.node, Math.min(position.node.length, position.offset + 1));
	const rect = range.getClientRects()[0] ?? range.getBoundingClientRect();
	return rect.height > 0 ? rect.top : undefined;
}

/** The source line at client height `clientY` in a fenced block, or undefined outside one. */
function codeLineAt(block, clientY) {
	const code = codeOf(block);
	if (!code) {
		return undefined;
	}
	const pre = block.element;
	const x = pre.getBoundingClientRect().left + (parseFloat(getComputedStyle(pre).paddingLeft) || 0) + 2;
	const caret = document.caretRangeFromPoint?.(x, clientY);
	if (!caret || !code.contains(caret.startContainer)) {
		return undefined;
	}
	const offset = textOffset(code, caret.startContainer, caret.startOffset);
	if (offset === undefined) {
		return undefined;
	}
	const text = code.textContent ?? '';
	let n = 0;
	for (let i = text.indexOf('\n'); i >= 0 && i < offset; i = text.indexOf('\n', i + 1)) {
		n++;
	}
	const top = topOfCodeLine(code, n);
	if (top === undefined) {
		return undefined;
	}
	const bottom = topOfCodeLine(code, n + 1) ?? code.getBoundingClientRect().bottom;
	const fraction = bottom > top ? Math.min(1, Math.max(0, (clientY - top) / (bottom - top))) : 0;
	return block.line + 1 + n + fraction;
}

/** The client top of source line `line` in a fenced block, or undefined if it is not in one. */
function codeLineTop(block, line) {
	const code = codeOf(block);
	const n = Math.floor(line) - block.line - 1;
	if (!code || n < 0) {
		return undefined;
	}
	const top = topOfCodeLine(code, n);
	if (top === undefined) {
		return undefined;
	}
	const bottom = topOfCodeLine(code, n + 1) ?? code.getBoundingClientRect().bottom;
	return top + (line - Math.floor(line)) * Math.max(0, bottom - top);
}

/** The rows of a `CodeViewer` rendering, or null for any other viewer. */
function codeLineRows() {
	return view.root.querySelector('.mr-code-view')
		? view.root.querySelectorAll('.mr-code-line')
		: null;
}

/**
 * The 0-based source line at the top of the reading area in `CodeViewer`.
 *
 * Binary search keeps a 10,000-line file to a dozen layout reads instead of walking every row.
 * `CodeViewer` puts 1-based numbers on its gutter spans for CSS display; row order itself is
 * 0-based and matches Kotlin's `ReadingPosition`.
 */
function codeViewReadingLine(rows) {
	if (rows.length === 0) {
		return 0;
	}
	if (view.scroll.fromTop(rows[0].getBoundingClientRect().top) > READING_LINE_HEADROOM) {
		return 0;
	}
	let low = 0;
	let high = rows.length - 1;
	while (low < high) {
		const mid = (low + high + 1) >> 1;
		if (view.scroll.fromTop(rows[mid].getBoundingClientRect().top) <= READING_LINE_HEADROOM) {
			low = mid;
		} else {
			high = mid - 1;
		}
	}
	const rect = rows[low].getBoundingClientRect();
	const top = view.scroll.fromTop(rect.top);
	const height = rect.height;
	const fraction = height > 0 ? Math.min(1, Math.max(0, (READING_LINE_HEADROOM - top) / height)) : 0;
	return low + fraction;
}

/** Scrolls so that 0-based source line `line` of `CodeViewer` sits at the reading line. */
function revealCodeViewLine(rows, line) {
	if (rows.length === 0) {
		return;
	}
	const index = Math.min(rows.length - 1, Math.max(0, Math.floor(line)));
	const rect = rows[index].getBoundingClientRect();
	const fraction = Math.min(1, Math.max(0, line - Math.floor(line)));
	const target = view.scroll.fromTop(rect.top) + fraction * rect.height - READING_LINE_HEADROOM;
	view.scroll.scrollTo(Math.max(0, view.scroll.scrollTop + target));
}

/** The source line at the top of the reading area, with the fraction of the way to the next. */
function readingLine() {
	const rows = codeLineRows();
	if (rows) {
		return codeViewReadingLine(rows);
	}
	const blocks = lineBlocks();
	let index = -1;
	for (let i = 0; i < blocks.length; i++) {
		if (view.scroll.fromTop(blocks[i].element.getBoundingClientRect().top) <= READING_LINE_HEADROOM) {
			index = i;
		} else {
			break;
		}
	}
	if (index < 0) {
		return 0;
	}
	const block = blocks[index];
	const rect = block.element.getBoundingClientRect();
	const top = view.scroll.fromTop(rect.top);
	const inCode = codeLineAt(block, rect.top + READING_LINE_HEADROOM - top);
	if (inCode !== undefined) {
		return inCode;
	}
	const next = spanAfter(blocks, index);
	const height = next.top - top;
	const fraction = height > 0 ? Math.min(1, Math.max(0, (READING_LINE_HEADROOM - top) / height)) : 0;
	return block.line + fraction * (next.line - block.line);
}

/** Scrolls so that source line `line` is at the top of the reading area. */
function revealLine(line) {
	const rows = codeLineRows();
	if (rows) {
		revealCodeViewLine(rows, line);
		return;
	}
	const blocks = lineBlocks();
	let index = -1;
	for (let i = 0; i < blocks.length && blocks[i].line <= line; i++) {
		index = i;
	}
	if (index < 0) {
		return;
	}
	const block = blocks[index];
	const codeTop = codeLineTop(block, line);
	if (codeTop !== undefined) {
		view.scroll.scrollTo(Math.max(0, view.scroll.scrollTop + view.scroll.fromTop(codeTop) - READING_LINE_HEADROOM));
		return;
	}
	const top = view.scroll.fromTop(block.element.getBoundingClientRect().top);
	const next = spanAfter(blocks, index);
	const fraction = next.line > block.line ? (line - block.line) / (next.line - block.line) : 0;
	const target = top + Math.min(1, Math.max(0, fraction)) * (next.top - top) - READING_LINE_HEADROOM;
	view.scroll.scrollTo(Math.max(0, view.scroll.scrollTop + target));
}

/** Scrolls to a share of the way down the document, for a line the document no longer has. */
function revealProgress(progress) {
	const area = document.scrollingElement;
	const max = area.scrollHeight - area.clientHeight;
	view.scroll.scrollTo(Math.max(0, Math.min(1, progress)) * Math.max(0, max));
}

/**
 * Holds a restored position while the document settles. Images load after the first paint, and
 * each one above the reading line pushes it down. Any touch, wheel or key lets go: from then on
 * the position is the reader's.
 */
let releasePin = () => {};

function pinWhileSettling(reveal) {
	releasePin();
	reveal();
	const observer = new ResizeObserver(() => reveal());
	observer.observe(view.root);
	const timer = setTimeout(() => releasePin(), READING_LINE_PIN_MS);
	const release = () => releasePin();
	const events = ['touchstart', 'pointerdown', 'wheel', 'keydown'];
	for (const name of events) {
		window.addEventListener(name, release, { capture: true, passive: true });
	}
	releasePin = () => {
		observer.disconnect();
		clearTimeout(timer);
		for (const name of events) {
			window.removeEventListener(name, release, { capture: true });
		}
		releasePin = () => {};
	};
}

let reportTimer = 0;

/** Reports the reading line now, if a document is showing. */
function reportReadingLine() {
	clearTimeout(reportTimer);
	reportTimer = 0;
	const doc = view.currentDocument;
	if (doc) {
		bridge.readingLine(doc.path, readingLine());
	}
}

view.scroll.onScroll(() => {
	clearTimeout(reportTimer);
	reportTimer = setTimeout(reportReadingLine, READING_LINE_REPORT_DELAY_MS);
});

/** Less than this, in CSS pixels, is not a jump: the reader is still looking at the same place. */
const MIN_LINK_JUMP_PX = 48;

/**
 * Whether following a link to `slug` moves the reader. Not when the target is missing, as the
 * renderer then does nothing, nor when it is at the reading line already or the scroll cannot
 * reach it, as with a heading's own link. Finds the target the way `revealSlug` does.
 */
function linkMoves(slug) {
	let decoded = slug;
	try {
		decoded = decodeURIComponent(slug);
	} catch {
		// A malformed escape: the renderer's fallback finds nothing either.
	}
	const target = view.elementById(slug) ?? view.elementById(decoded);
	if (!target) {
		return false;
	}
	const area = document.scrollingElement;
	const max = Math.max(0, area.scrollHeight - area.clientHeight);
	const from = view.scroll.scrollTop;
	const to = Math.min(max, Math.max(0, from + view.scroll.fromTop(target.getBoundingClientRect().top)));
	return Math.abs(to - from) >= MIN_LINK_JUMP_PX;
}

/*
 * A link to another place in this document is a jump the app cannot see: the renderer follows it
 * by itself. Reported before it moves, from the capture phase, so the line is the one left
 * behind and the app can offer to go back to it.
 */
view.root.addEventListener('click', event => {
	const anchor = event.target instanceof Element ? event.target.closest('a') : null;
	const href = anchor?.getAttribute('data-href') ?? anchor?.getAttribute('href') ?? '';
	const doc = view.currentDocument;
	if (doc && href.startsWith('#') && href.length > 1 && linkMoves(href.slice(1))) {
		bridge.jumpedFrom(doc.path, readingLine());
	}
}, { capture: true });

// Leaving the app does not wait for the scroll to rest.
document.addEventListener('visibilitychange', () => {
	if (document.visibilityState === 'hidden' && reportTimer) {
		reportReadingLine();
	}
});

// -------------------------------------------------------------------- export rendering

/**
 * KaTeX's stylesheet, which `lazy.js` links into this page the first time *any* document has
 * needed math — and never unlinks. 1.4 MB with its fonts inlined, so an export decides for
 * itself rather than copying whatever the page happens to be carrying.
 */
const KATEX_STYLESHEET = 'css/katex.css';

/**
 * How large a document image may be before an export leaves it out.
 *
 * The exported file has to carry its images as data, and a reader would rather have a document
 * with one picture missing than one the share sheet refuses to hand on.
 */
const MAX_INLINE_BYTES = 4 * 1024 * 1024;

/**
 * A standalone HTML file, rendered by the engine the reader draws with.
 *
 * Export used to run a Markdown implementation of its own — commonmark, parsing the source a
 * second time and rendering it against a hand-written stylesheet — so "export what you see" was
 * only ever approximately true, and became less true as the reader moved into this page. What
 * leaves the app now is the same markdown-it configuration, the same plugin set, the same
 * sanitiser and the same stylesheets.
 *
 * **It renders into a detached container with an engine of its own, and never touches the
 * `DocumentView` above.** Export is not a view of the reader: it has its own text (the format's
 * rendered form, which in raw mode is not what is on screen), its own settings, and it must not
 * move the reading position, drop a live find or repaint anything.
 *
 * It is here rather than in the shared renderer because the *file format* — inlined stylesheets,
 * inlined images, no script — is a host's answer to what a document looks like once it has left
 * the app, and desktop has no export to share the answer with. If it grows one, this moves
 * across, the way `codeFontFamily` will when `config.ts` gains a key for it.
 *
 * **Three things on screen are deliberately not in the file.** Mermaid diagrams export as their
 * source: hydrating one is `DocumentView`'s, and repeating that loop here would be a second
 * mermaid pipeline — the fallback `<pre>` the renderer emits beside every diagram is exactly
 * what it is for. The bundled reading fonts are not embedded, because they are this APK's and
 * every stack the app sends ends in a generic. And the copy buttons the reader hydrates are an
 * affordance for a page with script, which this file does not have.
 *
 * @param request {{ path?: string, title?: string, text?: string, format?: string, settings?: unknown }}
 * @returns {Promise<string>} a complete HTML document.
 */
async function buildExportHtml(request) {
	const text = String(request.text ?? '');
	const path = String(request.path ?? '');
	const isCode = request.format === 'code';
	// The app's settings, validated exactly as `applyConfig` validates them, over this page's
	// own baseline — so an export is correct even when the reader that would have applied them
	// is not on screen, which is what raw mode looks like from in here.
	const settings = { ...getConfig(), ...parseConfig(request.settings) };
	const codeFont = validCodeFontFamily(request.settings) ?? codeFontFamily;

	const container = document.createElement('div');
	container.className = 'markdown-body';
	container.setAttribute('dir', 'auto');

	if (isCode) {
		container.dataset.viewer = 'code';
		const { CodeViewer } = await import('./viewers/code.js');
		const viewer = new CodeViewer();
		const doc = { path, text, format: 'code' };
		await viewer.prepare(doc);
		viewer.render({ root: container, document: doc, rootPath: undefined });
		// Interactive copy button is dead in a script-free export file.
		container.querySelector('.mr-code-copy')?.remove();
	} else {
		// Loads highlight.js and KaTeX if this document needs them, exactly as a render would. It is
		// also what makes the stylesheet decision in `exportStylesheets` correct.
		await prepareForDocument(text);

		const output = new MarkdownItEngine(getPlugins()).render(text, { documentPath: path });
		// The same seam every rendering goes through; see `sanitizer.js`. The resolver is what points
		// an image written as raw HTML at this host, as the engine already did for `![]()` — which is
		// what lets `prepareContentForExport` find it and carry it.
		setDocumentHtml(container, output.html, output.resolveResource);
		await prepareContentForExport(container);
	}

	const dark = settings.theme === 'dark'
		|| (settings.theme !== 'light' && window.matchMedia('(prefers-color-scheme: dark)').matches);
	const bodyClasses = [dark ? 'vscode-dark' : 'vscode-light'];
	if (settings.wordWrap) {
		bodyClasses.push('wordWrap');
	}

	const pageCss = isCode ? EXPORT_CODE_PAGE_CSS : EXPORT_PAGE_CSS;
	return [
		'<!doctype html>',
		`<html lang="en" style="${escapeAttribute(typographyProperties(settings))}">`,
		'<head>',
		'<meta charset="utf-8">',
		'<meta name="viewport" content="width=device-width, initial-scale=1">',
		`<title>${escapeText(String(request.title ?? ''))}</title>`,
		`<style>\n${await exportStylesheets(container)}\n${pageCss}</style>`,
		'</head>',
		`<body class="${escapeAttribute(bodyClasses.join(' '))}"`
			+ `${codeFont ? ` style="${escapeAttribute(`--vscode-editor-font-family: ${codeFont}`)}"` : ''}>`,
		container.outerHTML,
		'</body>',
		'</html>',
		'',
	].join('\n');
}

/**
 * What the host page's own `<style>` block contributes that a shared file still needs.
 *
 * Almost none of it: the rest of that block is the bundled `@font-face` rules, the content inset
 * Compose draws over, and the tap-highlight suppression — all of them statements about this app
 * rather than about the document. `markdown.css` owns the body's padding and needs the margin
 * gone from under it.
 *
 * The measure is ours and is not "what you see": a phone is narrow enough that `markdown.css`'s
 * inline padding is the whole layout, and a browser window is not. Without it an exported
 * document is one line across a desktop display.
 */
const EXPORT_PAGE_CSS = `
html { margin: 0; }
body { margin: 0 auto; max-width: 55rem; }
`;

/** Code and plain-text exports drop the prose measure and unstick the header for printing. */
const EXPORT_CODE_PAGE_CSS = `
html { margin: 0; }
body { margin: 0; padding: 12px 16px; }
.mr-code-header { position: static; }
.mr-code-view[data-language="plaintext"] .mr-code-line { grid-template-columns: minmax(0, 1fr); }
.mr-code-view[data-language="plaintext"] .mr-code-ln { display: none; }
`;

/** The three custom properties `markdown.css` reads, as an inline style for the exported root. */
function typographyProperties(settings) {
	return [
		`--markdown-font-size: ${settings.fontSize}px`,
		`--markdown-line-height: ${settings.lineHeight}px`,
		`--markdown-font-family: ${settings.fontFamily}`,
	].join('; ');
}

/**
 * The document stylesheets, as text, in the order the page loads them.
 *
 * Read off the page's own `<link>` elements rather than from a list kept here, because a list
 * here would be a second copy of `android-host.html`'s `<head>` that nothing would notice had
 * drifted — the export would simply render unstyled in one place. The page's inline `<style>`
 * is skipped for the reason [EXPORT_PAGE_CSS] gives.
 *
 * KaTeX is the one entry decided rather than copied, and it is decided **from the rendering
 * rather than from the source**. `lazy.js` links that stylesheet the first time any document
 * needs math and never unlinks it, so copying the live set would put 1.4 MB into the export of a
 * document with no math in it; and `detectDocumentNeeds` counts any `$` at all as math, which is
 * the right generosity for *loading* KaTeX and much too generous for embedding its stylesheet.
 * A rendered `.katex` element is the exact question, and by here there is a rendering to ask.
 */
async function exportStylesheets(container) {
	const hrefs = Array.from(document.querySelectorAll('link[rel="stylesheet"]'))
		.map(link => link.getAttribute('href'))
		.filter(href => href && !href.endsWith(KATEX_STYLESHEET));
	if (container.querySelector('.katex')) {
		hrefs.push(KATEX_STYLESHEET);
	}
	const sheets = await Promise.all(hrefs.map(async href => {
		try {
			const response = await fetch(new URL(href, location.href));
			return response.ok ? await response.text() : '';
		} catch (error) {
			// Reaches logcat through WebChromeClient.onConsoleMessage.
			console.error(`export stylesheet ${href}: ${error}`);
			return '';
		}
	}));
	return sheets.filter(Boolean).join('\n');
}

/**
 * Makes the rendered markup stand on its own, away from the host that served it.
 *
 * Both halves are about the same thing: the renderer resolves a document's own references
 * against an origin only this app answers on, and that origin is meaningless — and misleading,
 * in an app with no `INTERNET` permission — in a file someone has shared or printed.
 *
 *  - **Images become data URIs.** They have never survived an export: the commonmark path left
 *    them as document-relative paths against a `null` base URL, so every one of them was a
 *    broken image in the PDF too. Anything too large, or that fails to read, loses its `src`
 *    and keeps its alt text.
 *  - **Every other reference to this host is dropped.** Raw HTML can name a document resource
 *    from more places than an image's `src` — a `srcset`, a `<picture>`'s `<source>`, a video
 *    and its poster — and the renderer points all of them here. None of those is carried: a
 *    `<picture>` falls back to its `<img>`, which is, and media is too large to inline.
 *  - **`data-resolved-path` is dropped.** It names a path in the virtual space this session
 *    minted, which no other reader of the file can resolve and which nothing without script
 *    would read anyway.
 */
async function prepareContentForExport(root) {
	for (const element of root.querySelectorAll('[data-resolved-path]')) {
		element.removeAttribute('data-resolved-path');
	}

	const prefix = getResourceOrigin() + '/';
	for (const image of root.querySelectorAll('img')) {
		const source = image.getAttribute('src') ?? '';
		if (!source.startsWith(prefix)) {
			continue;
		}
		const inlined = await asDataUri(source);
		if (inlined) {
			image.setAttribute('src', inlined);
		} else {
			image.removeAttribute('src');
		}
	}

	// After the images, so an inlined `src` is no longer a match. `includes`, not `startsWith`:
	// a `srcset` is a list, and this host may be any entry in it.
	for (const name of HOST_RESOURCE_ATTRIBUTES) {
		for (const element of root.querySelectorAll(`[${name}]`)) {
			if ((element.getAttribute(name) ?? '').includes(prefix)) {
				element.removeAttribute(name);
			}
		}
	}
}

/**
 * The attributes `sanitizer.js` rewrites to point at this host, on any element. `data-src` is
 * not one: it holds what the document wrote, before the rewrite.
 */
const HOST_RESOURCE_ATTRIBUTES = ['src', 'srcset', 'poster'];

/** A document resource as a `data:` URI, or undefined if it is unreadable or too large. */
async function asDataUri(url) {
	try {
		const response = await fetch(url);
		if (!response.ok) {
			return undefined;
		}
		const blob = await response.blob();
		if (blob.size > MAX_INLINE_BYTES) {
			console.warn(`export: ${url} is ${blob.size} bytes and was left out`);
			return undefined;
		}
		return await new Promise((resolve, reject) => {
			const reader = new FileReader();
			reader.addEventListener('load', () => resolve(String(reader.result)));
			reader.addEventListener('error', () => reject(reader.error));
			reader.readAsDataURL(blob);
		});
	} catch (error) {
		console.error(`export image ${url}: ${error}`);
		return undefined;
	}
}

/**
 * Escapes text for element content.
 *
 * The document's own markup is sanitised HTML and is inserted as such; this is for the values
 * *this* file writes around it — a title taken from a file name, and the styles and classes
 * built above. Nothing here is attacker-controlled by design, which is exactly why it is escaped
 * rather than trusted: a file name is provider-supplied, and the one place a document could
 * reach this is through its own name.
 */
function escapeText(value) {
	return value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

/** As {@link escapeText}, plus the quote that would close the attribute. */
function escapeAttribute(value) {
	return escapeText(value).replace(/"/g, '&quot;');
}

/** Settings the markdown-it engine is constructed with, so a change has to rebuild it. */
const ENGINE_SETTINGS = ['breaks', 'linkify', 'typographer'];

/** Settings that only change the output of a render. */
const RENDER_SETTINGS = ['frontMatter'];

// -------------------------------------------------------------- the page's own surface

const page = {
	/**
	 * @param json {string} a JSON `{ path, text, format?, rootPath?, preserveScroll? }`. Kotlin
	 *   hands it across as a string rather than an expression, so nothing is injected into the
	 *   page.
	 */
	showDocument(json) {
		const payload = JSON.parse(json);
		releasePin();
		// Root-relative links (`/README.md`) resolve against the folder, when there is one.
		view.setRootPath(payload.rootPath ?? undefined);
		const doc = { path: payload.path, text: payload.text };
		if (typeof payload.format === 'string' && payload.format.length > 0) {
			doc.format = payload.format;
		}
		view.setDocument(doc, { preserveScroll: payload.preserveScroll === true });
	},

	/**
	 * Room to leave at the top of the document for the chrome Compose draws over it.
	 *
	 * Android-only, and not part of the shared host contract: the desktop shell sizes its own
	 * toolbar offset in `app.css`. Applied as document padding so it scrolls away with the
	 * content when the chrome collapses.
	 *
	 * @param json {string} a JSON `{ top }`, in CSS pixels.
	 */
	setContentInset(json) {
		const top = Number(JSON.parse(json).top) || 0;
		document.documentElement.style.setProperty('--mr-content-inset-top', `${Math.max(0, top)}px`);
	},

	/**
	 * How much of the top of the page the chrome is covering *now*, which is not the inset: the
	 * inset is the room the expanded chrome needs and stays put, and this shrinks as the chrome
	 * collapses. The renderer measures the reading line, the headroom above a revealed heading
	 * and where a find match is centred from below it.
	 *
	 * @param json {string} a JSON `{ top }`, in CSS pixels.
	 */
	setCoveredTop(json) {
		view.setCoveredTop(Number(JSON.parse(json).top) || 0);
	},

	/**
	 * @param json {string} a JSON settings object, in the shape `config.ts` persists, plus this
	 *   host's own `codeFontFamily`. The shared keys are validated by `parseConfig`, which drops
	 *   unknown ones and falls back per-setting — the same check the desktop app applies to
	 *   settings that have been on disk, and Kotlin's DataStore is no more trustworthy than a file
	 *   someone hand-edited. `codeFontFamily` is one `parseConfig` would drop, so it is taken off
	 *   the raw payload and checked here.
	 */
	applyConfig(json) {
		const raw = JSON.parse(json);
		const before = getConfig();
		const after = setConfig(parseConfig(raw));

		codeFontFamily = validCodeFontFamily(raw) ?? codeFontFamily;

		applyTypography();
		view.applyTheme();
		view.setWordWrap(after.wordWrap);

		if (ENGINE_SETTINGS.some(key => before[key] !== after[key])) {
			view.rebuildEngine();
		} else if (RENDER_SETTINGS.some(key => before[key] !== after[key])) {
			view.render();
		}
	},

	/**
	 * Finds `query` in the rendering, paints every match and marks the nearest one as current.
	 * **It does not scroll**: the reader keeps their place while typing, and `stepFind` is what
	 * moves.
	 *
	 * **The match set is the page's, not Kotlin's.** Matches are DOM ranges over the rendered
	 * document, and this is the only side that has the rendering — so what goes back out is a
	 * count and an index, through the `find` event above, and the search bar is drawn from that.
	 *
	 * Highlighting needs the CSS Custom Highlight API, which `document.js` feature-detects. Below
	 * that the count and the navigation still work and nothing is painted, which is a poor search
	 * but not a broken one.
	 *
	 * @param json {string} a JSON `{ query }`.
	 */
	runFind(json) {
		view.runFind(String(JSON.parse(json).query ?? ''));
	},

	/**
	 * Moves to another match, wrapping at either end. The first step after a query goes to the
	 * match nearest the reading position, and a match already in view is not scrolled to.
	 *
	 * @param json {string} a JSON `{ delta }` — `1` for the next match, `-1` for the previous.
	 */
	stepFind(json) {
		releasePin();
		view.stepFind(Number(JSON.parse(json).delta) || 0);
	},

	/**
	 * Drops the query and its highlights, because the search affordance closed.
	 *
	 * `openFind` has no counterpart here on purpose: it re-runs whatever query the *page* was
	 * last given, and the app is the one holding the query — the search bar's text survives the
	 * bar closing, so opening it sends `runFind` and there is nothing for a second door to do.
	 */
	closeFind() {
		view.closeFind();
	},

	/**
	 * Scrolls a heading into view, for the table of contents. Lets go of a restored position.
	 *
	 * The headroom left above the target is the renderer's (`REVEAL_OFFSET`), measured from below
	 * whatever `setCoveredTop` last said the chrome covers.
	 *
	 * @param json {string} a JSON `{ slug }`, one of the slugs the outline reported.
	 */
	revealSlug(json) {
		releasePin();
		view.revealSlug(String(JSON.parse(json).slug ?? ''));
	},

	/**
	 * Puts the reader back where they were: at a source line, or a share of the way down when the
	 * document no longer has that line. Held while late images settle; see `pinWhileSettling`.
	 *
	 * @param json {string} a JSON `{ line }` or `{ progress }`. `line` is a source line of the
	 *   text this page was given, with a fraction.
	 */
	restorePosition(json) {
		const request = JSON.parse(json);
		const line = Number(request.line);
		if (Number.isFinite(line)) {
			pinWhileSettling(() => revealLine(line));
		} else {
			pinWhileSettling(() => revealProgress(Number(request.progress) || 0));
		}
	},

	/**
	 * Reports the reading line now, without waiting for the scroll to rest: the app is about to
	 * jump back and needs to know where the reader is leaving from.
	 */
	reportReadingLine() {
		reportReadingLine();
	},

	/**
	 * Scrolls about a screen, for Page Up, Page Down and the volume keys. The screen is what the
	 * chrome leaves visible, so nothing scrolls out from under the top bar unread. Lets go of a
	 * restored position, as a key pressed inside the page would.
	 *
	 * @param json {string} a JSON `{ direction }` — `1` for down, `-1` for up.
	 */
	scrollPage(json) {
		releasePin();
		const direction = Math.sign(Number(JSON.parse(json).direction) || 0);
		const step = view.scroll.height * PAGE_STEP_SHARE;
		view.scroll.scrollTo(Math.max(0, view.scroll.scrollTop + direction * step), 'smooth');
	},

	/**
	 * Renders a document as a standalone HTML file and hands it back through `__mdrHost`.
	 *
	 * **The only method here that answers.** Everything else this page is asked to do either
	 * changes what is on screen or is reported through an event that fires again on its own;
	 * an export is a question with one answer, asked once. It cannot come back through
	 * `evaluateJavascript`'s return value because the render awaits the modules the document
	 * needs, and a promise crosses that boundary as `{}` — so the reply carries the id it was
	 * asked with, and Kotlin matches them up.
	 *
	 * A failure replies with `null` rather than not replying: a caller waiting on a rendering
	 * that threw would otherwise sit there until its timeout with nothing in the log but a
	 * console error.
	 *
	 * @param json {string} a JSON `{ id, path, text, format?, title, settings }`. `text` is the
	 *   format's source, which is not always what is on screen — exporting from raw mode still
	 *   exports the rendered document.
	 */
	exportDocument(json) {
		const request = JSON.parse(json);
		const id = String(request.id ?? '');
		void (async () => {
			let html = null;
			try {
				html = await buildExportHtml(request);
			} catch (error) {
				console.error(`export ${request.path}: ${error}`);
			}
			bridge.exported(id, html);
		})();
	},
};

Object.defineProperty(window, '__mdrPage', {
	value: Object.freeze(page),
	enumerable: false,
	writable: false,
	configurable: false,
});

// ------------------------------------------------------------------------------ start

applyTypography();
view.applyTheme();
view.setWordWrap(getConfig().wordWrap);

/*
 * Last. Kotlin holds any document it has been asked to open until this fires — one emitted
 * before the view exists would be dropped silently, which is a nasty thing to debug on a
 * device with no console.
 */
bridge.ready();
