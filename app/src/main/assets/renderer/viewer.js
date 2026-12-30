// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 DigiGate
import { isCodeOrTextPath } from './languages.js';
import { isMarkdownPath } from './paths.js';
/**
 * Resolves a document to the viewer that should render it.
 *
 * Explicit `doc.format` overrides win first (used by virtual documents and future "view as"
 * toggles), followed by the highest-priority registered matcher, and finally the fallback
 * viewer for files opened explicitly without a matching extension.
 */
export class FormatResolver {
    byId = new Map();
    ordered = [];
    fallbackId;
    register(registration) {
        const existing = this.byId.get(registration.id);
        if (existing) {
            const index = this.ordered.indexOf(existing);
            if (index !== -1) {
                this.ordered.splice(index, 1);
            }
        }
        this.byId.set(registration.id, registration);
        // Keep highest priority first while preserving registration order on ties.
        const insertAt = this.ordered.findIndex(item => item.priority < registration.priority);
        if (insertAt === -1) {
            this.ordered.push(registration);
        }
        else {
            this.ordered.splice(insertAt, 0, registration);
        }
    }
    setFallback(id) {
        this.fallbackId = id;
    }
    get(id) {
        return this.byId.get(id);
    }
    /** Every viewer that claims `path`, highest priority first. */
    matchAll(path) {
        return this.ordered.filter(reg => reg.matches(path));
    }
    /** The viewer that should render `doc`, or undefined if none is registered. */
    resolve(doc) {
        if (doc.format) {
            return this.byId.get(doc.format);
        }
        const matched = this.ordered.find(reg => reg.matches(doc.path));
        if (matched) {
            return matched;
        }
        return this.fallbackId ? this.byId.get(this.fallbackId) : undefined;
    }
    /**
     * Whether a local link to `path` should open inside the reader rather than falling back to
     * the host's file manager. Deliberately ignores the fallback viewer so links to binary
     * assets still reveal in folder.
     */
    canOpen(path) {
        return this.ordered.some(reg => reg.matches(path));
    }
}
export function createDefaultFormatResolver() {
    const resolver = new FormatResolver();
    resolver.register({
        id: 'markdown',
        priority: 100,
        matches: isMarkdownPath,
        async load() {
            const { MarkdownViewer } = await import('./viewers/markdown.js');
            return new MarkdownViewer();
        },
    });
    resolver.register({
        id: 'code',
        priority: 50,
        matches: isCodeOrTextPath,
        async load() {
            const { CodeViewer } = await import('./viewers/code.js');
            return new CodeViewer();
        },
    });
    resolver.setFallback('code');
    return resolver;
}
//# sourceMappingURL=viewer.js.map