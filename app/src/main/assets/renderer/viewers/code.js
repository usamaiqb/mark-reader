// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 DigiGate
import { detectLanguage } from '../languages.js';
/**
 * Files larger than this render as plain text so huge logs or minified bundles never stall
 * the webview while tokenizing.
 */
export const HIGHLIGHT_MAX_BYTES = 512 * 1024;
export const HIGHLIGHT_MAX_LINES = 10_000;
/** Shiki FontStyle bitmask (`@shikijs/vscode-textmate`). */
const FONT_ITALIC = 1;
const FONT_BOLD = 2;
const FONT_UNDERLINE = 4;
const FONT_STRIKETHROUGH = 8;
export class CodeViewer {
    id = 'code';
    shiki;
    shikiPromise;
    async prepare(doc) {
        const normalized = normalizeText(doc.text);
        const match = detectLanguage(doc.path, firstLineOf(normalized));
        if (match.id === 'plaintext' || isTooLargeToHighlight(normalized)) {
            return;
        }
        const shiki = await this.loadShiki();
        await shiki.ensureShikiLanguage(match.id);
    }
    render(ctx) {
        const normalized = normalizeText(ctx.document.text);
        const match = detectLanguage(ctx.document.path, firstLineOf(normalized));
        const tooLarge = match.id !== 'plaintext' && isTooLargeToHighlight(normalized);
        const tokenized = match.id !== 'plaintext' && !tooLarge && this.shiki
            ? this.shiki.tokenizeCode(normalized, match.id)
            : undefined;
        const rawLines = splitLines(normalized);
        const lineCount = rawLines.length;
        const tokenLines = tokenized ? trimTrailingEmptyTokenLine(tokenized, lineCount) : undefined;
        const container = document.createElement('div');
        container.className = 'mr-code-view';
        container.dataset.language = match.id;
        container.appendChild(createHeader(match.label, lineCount, tooLarge, ctx.document.text));
        const linesEl = document.createElement('div');
        linesEl.className = 'mr-code-lines';
        linesEl.setAttribute('role', 'region');
        linesEl.setAttribute('aria-label', `${match.label} source`);
        const digits = Math.max(2, String(lineCount).length);
        linesEl.style.setProperty('--mr-gutter-width', `calc(${digits}ch + 24px)`);
        const fragment = document.createDocumentFragment();
        for (let i = 0; i < lineCount; i++) {
            const row = document.createElement('div');
            row.className = 'mr-code-line';
            // Rendered via CSS `::before { content: attr(data-line) }` so line numbers stay
            // excluded from text selection, clipboard copy, and `TreeWalker` find matches.
            const gutter = document.createElement('span');
            gutter.className = 'mr-code-ln';
            gutter.dataset.line = String(i + 1);
            gutter.setAttribute('aria-hidden', 'true');
            const src = document.createElement('span');
            src.className = 'mr-code-src';
            const tokens = tokenLines?.[i];
            if (tokens && tokens.length > 0) {
                appendTokens(src, tokens);
            }
            else {
                const text = rawLines[i];
                if (text.length > 0) {
                    src.textContent = text;
                }
            }
            row.appendChild(gutter);
            row.appendChild(src);
            fragment.appendChild(row);
        }
        linesEl.appendChild(fragment);
        container.appendChild(linesEl);
        ctx.root.replaceChildren(container);
        return { headings: [] };
    }
    loadShiki() {
        this.shikiPromise ??= import('../shiki.js').then(mod => {
            this.shiki = mod;
            return mod;
        });
        return this.shikiPromise;
    }
}
function normalizeText(text) {
    return text.replace(/\r\n?/g, '\n');
}
function firstLineOf(normalized) {
    const newline = normalized.indexOf('\n');
    return newline === -1 ? normalized : normalized.slice(0, newline);
}
function splitLines(normalized) {
    if (normalized.length === 0) {
        return [''];
    }
    const lines = normalized.split('\n');
    // Drop the single empty slot after a POSIX trailing newline so a 10-line file shows 10 lines.
    if (lines.length > 1 && lines[lines.length - 1] === '') {
        lines.pop();
    }
    return lines;
}
function trimTrailingEmptyTokenLine(tokenized, expectedCount) {
    if (tokenized.length === expectedCount + 1 && tokenized[tokenized.length - 1].length === 0) {
        return tokenized.slice(0, expectedCount);
    }
    return tokenized;
}
function isTooLargeToHighlight(normalized) {
    if (normalized.length > HIGHLIGHT_MAX_BYTES) {
        return true;
    }
    let lines = 1;
    for (let i = 0; i < normalized.length; i++) {
        if (normalized.charCodeAt(i) === 10 && ++lines > HIGHLIGHT_MAX_LINES) {
            return true;
        }
    }
    return false;
}
function appendTokens(target, tokens) {
    for (const token of tokens) {
        const span = document.createElement('span');
        span.className = 'mr-code-tok';
        const dark = token.variants.dark;
        const light = token.variants.light;
        if (dark?.color) {
            span.style.setProperty('--shiki-dark', dark.color);
        }
        if (light?.color) {
            span.style.setProperty('--shiki-light', light.color);
        }
        const style = dark?.fontStyle ?? light?.fontStyle ?? 0;
        if (style > 0) {
            if (style & FONT_ITALIC) {
                span.classList.add('mr-tok-i');
            }
            if (style & FONT_BOLD) {
                span.classList.add('mr-tok-b');
            }
            if (style & FONT_UNDERLINE) {
                span.classList.add('mr-tok-u');
            }
            if (style & FONT_STRIKETHROUGH) {
                span.classList.add('mr-tok-s');
            }
        }
        span.textContent = token.content;
        target.appendChild(span);
    }
}
function createHeader(label, lineCount, tooLarge, rawText) {
    const header = document.createElement('div');
    header.className = 'mr-code-header';
    // Excluded from DocumentView's find-in-document walker so metadata never shows up as hits.
    header.dataset.findIgnore = 'true';
    const lang = document.createElement('span');
    lang.className = 'mr-code-lang';
    lang.textContent = label;
    const meta = document.createElement('span');
    meta.className = 'mr-code-meta';
    const linesLabel = lineCount === 1 ? '1 line' : `${lineCount.toLocaleString('en-US')} lines`;
    meta.textContent = tooLarge ? `${linesLabel} · highlighting skipped for large file` : linesLabel;
    const copy = document.createElement('button');
    copy.type = 'button';
    copy.className = 'mr-code-copy';
    copy.textContent = 'Copy';
    copy.setAttribute('aria-label', 'Copy file contents');
    copy.addEventListener('click', async () => {
        try {
            await navigator.clipboard.writeText(rawText);
        }
        catch {
            const textarea = document.createElement('textarea');
            textarea.value = rawText;
            textarea.style.position = 'fixed';
            textarea.style.opacity = '0';
            document.body.appendChild(textarea);
            textarea.select();
            document.execCommand('copy');
            textarea.remove();
        }
        copy.textContent = 'Copied';
        copy.classList.add('copied');
        setTimeout(() => {
            copy.textContent = 'Copy';
            copy.classList.remove('copied');
        }, 2000);
    });
    header.appendChild(lang);
    header.appendChild(meta);
    header.appendChild(copy);
    return header;
}
//# sourceMappingURL=code.js.map