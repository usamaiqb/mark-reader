// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 DigiGate
import { createHighlighterCore, createJavaScriptRegexEngine, darkPlus, lightPlus, } from './vendor/shiki.js';
const LANG_LOADERS = {
    astro: () => import('./vendor/shiki-langs/astro.js'),
    bat: () => import('./vendor/shiki-langs/bat.js'),
    c: () => import('./vendor/shiki-langs/c.js'),
    clojure: () => import('./vendor/shiki-langs/clojure.js'),
    cmake: () => import('./vendor/shiki-langs/cmake.js'),
    cpp: () => import('./vendor/shiki-langs/cpp.js'),
    csharp: () => import('./vendor/shiki-langs/csharp.js'),
    css: () => import('./vendor/shiki-langs/css.js'),
    dart: () => import('./vendor/shiki-langs/dart.js'),
    diff: () => import('./vendor/shiki-langs/diff.js'),
    docker: () => import('./vendor/shiki-langs/docker.js'),
    dotenv: () => import('./vendor/shiki-langs/dotenv.js'),
    elixir: () => import('./vendor/shiki-langs/elixir.js'),
    fsharp: () => import('./vendor/shiki-langs/fsharp.js'),
    go: () => import('./vendor/shiki-langs/go.js'),
    graphql: () => import('./vendor/shiki-langs/graphql.js'),
    groovy: () => import('./vendor/shiki-langs/groovy.js'),
    haskell: () => import('./vendor/shiki-langs/haskell.js'),
    html: () => import('./vendor/shiki-langs/html.js'),
    ini: () => import('./vendor/shiki-langs/ini.js'),
    java: () => import('./vendor/shiki-langs/java.js'),
    javascript: () => import('./vendor/shiki-langs/javascript.js'),
    json: () => import('./vendor/shiki-langs/json.js'),
    jsonc: () => import('./vendor/shiki-langs/jsonc.js'),
    jsx: () => import('./vendor/shiki-langs/jsx.js'),
    julia: () => import('./vendor/shiki-langs/julia.js'),
    kotlin: () => import('./vendor/shiki-langs/kotlin.js'),
    latex: () => import('./vendor/shiki-langs/latex.js'),
    less: () => import('./vendor/shiki-langs/less.js'),
    lua: () => import('./vendor/shiki-langs/lua.js'),
    make: () => import('./vendor/shiki-langs/make.js'),
    markdown: () => import('./vendor/shiki-langs/markdown.js'),
    nginx: () => import('./vendor/shiki-langs/nginx.js'),
    nix: () => import('./vendor/shiki-langs/nix.js'),
    'objective-c': () => import('./vendor/shiki-langs/objective-c.js'),
    perl: () => import('./vendor/shiki-langs/perl.js'),
    php: () => import('./vendor/shiki-langs/php.js'),
    powershell: () => import('./vendor/shiki-langs/powershell.js'),
    prisma: () => import('./vendor/shiki-langs/prisma.js'),
    proto: () => import('./vendor/shiki-langs/proto.js'),
    python: () => import('./vendor/shiki-langs/python.js'),
    r: () => import('./vendor/shiki-langs/r.js'),
    ruby: () => import('./vendor/shiki-langs/ruby.js'),
    rust: () => import('./vendor/shiki-langs/rust.js'),
    scala: () => import('./vendor/shiki-langs/scala.js'),
    scss: () => import('./vendor/shiki-langs/scss.js'),
    shellscript: () => import('./vendor/shiki-langs/shellscript.js'),
    sql: () => import('./vendor/shiki-langs/sql.js'),
    svelte: () => import('./vendor/shiki-langs/svelte.js'),
    swift: () => import('./vendor/shiki-langs/swift.js'),
    terraform: () => import('./vendor/shiki-langs/terraform.js'),
    toml: () => import('./vendor/shiki-langs/toml.js'),
    tsx: () => import('./vendor/shiki-langs/tsx.js'),
    typescript: () => import('./vendor/shiki-langs/typescript.js'),
    vue: () => import('./vendor/shiki-langs/vue.js'),
    wasm: () => import('./vendor/shiki-langs/wasm.js'),
    xml: () => import('./vendor/shiki-langs/xml.js'),
    yaml: () => import('./vendor/shiki-langs/yaml.js'),
    zig: () => import('./vendor/shiki-langs/zig.js'),
};
let highlighter;
let highlighterPromise;
const loadedLangs = new Set();
const loadingLangs = new Map();
async function getHighlighter() {
    if (highlighter) {
        return highlighter;
    }
    highlighterPromise ??= createHighlighterCore({
        themes: [darkPlus, lightPlus],
        langs: [],
        engine: createJavaScriptRegexEngine({ forgiving: true }),
    }).then(instance => {
        highlighter = instance;
        return instance;
    });
    return highlighterPromise;
}
/** Ensures Shiki and `lang`'s TextMate grammar are loaded before rendering. */
export async function ensureShikiLanguage(lang) {
    if (loadedLangs.has(lang)) {
        return;
    }
    let pending = loadingLangs.get(lang);
    if (!pending) {
        pending = (async () => {
            const [instance, mod] = await Promise.all([getHighlighter(), LANG_LOADERS[lang]()]);
            await instance.loadLanguage(mod.default);
            loadedLangs.add(lang);
        })().finally(() => {
            loadingLangs.delete(lang);
        });
        loadingLangs.set(lang, pending);
    }
    await pending;
}
/**
 * Tokenizes `text` into per-line dual-theme tokens (`dark-plus` and `light-plus`).
 * Returns `undefined` if `lang` is not loaded or tokenization fails, so the caller degrades to
 * plain text instead of breaking the view.
 */
export function tokenizeCode(text, lang) {
    if (!highlighter || !loadedLangs.has(lang)) {
        return undefined;
    }
    try {
        return highlighter.codeToTokensWithThemes(text, {
            lang,
            themes: { dark: 'dark-plus', light: 'light-plus' },
        });
    }
    catch (error) {
        console.error(`Shiki failed to tokenize ${lang}`, error);
        return undefined;
    }
}
//# sourceMappingURL=shiki.js.map