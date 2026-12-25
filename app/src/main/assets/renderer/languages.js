// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 DigiGate
/*---------------------------------------------------------------------------------------------
 *  Language detection for source code and plain-text files.
 *
 *  Kept dependency-free so `FormatResolver` can test paths without pulling Shiki into memory.
 *  Detection mirrors VS Code's order: exact filename, extension, first-line shebang, then
 *  `plaintext`.
 *--------------------------------------------------------------------------------------------*/
import { basename, extname } from './paths.js';
/** Shiki grammar IDs bundled as individual lazy chunks. */
export const SHIKI_LANGUAGES = [
    'astro',
    'bat',
    'c',
    'clojure',
    'cmake',
    'cpp',
    'csharp',
    'css',
    'dart',
    'diff',
    'docker',
    'dotenv',
    'elixir',
    'fsharp',
    'go',
    'graphql',
    'groovy',
    'haskell',
    'html',
    'ini',
    'java',
    'javascript',
    'json',
    'jsonc',
    'jsx',
    'julia',
    'kotlin',
    'latex',
    'less',
    'lua',
    'make',
    'markdown',
    'nginx',
    'nix',
    'objective-c',
    'perl',
    'php',
    'powershell',
    'prisma',
    'proto',
    'python',
    'r',
    'ruby',
    'rust',
    'scala',
    'scss',
    'shellscript',
    'sql',
    'svelte',
    'swift',
    'terraform',
    'toml',
    'tsx',
    'typescript',
    'vue',
    'wasm',
    'xml',
    'yaml',
    'zig',
];
const LABELS = {
    astro: 'Astro',
    bat: 'Batch',
    c: 'C',
    clojure: 'Clojure',
    cmake: 'CMake',
    cpp: 'C++',
    csharp: 'C#',
    css: 'CSS',
    dart: 'Dart',
    diff: 'Diff',
    docker: 'Dockerfile',
    dotenv: 'Dotenv',
    elixir: 'Elixir',
    fsharp: 'F#',
    go: 'Go',
    graphql: 'GraphQL',
    groovy: 'Groovy',
    haskell: 'Haskell',
    html: 'HTML',
    ini: 'INI',
    java: 'Java',
    javascript: 'JavaScript',
    json: 'JSON',
    jsonc: 'JSON with Comments',
    jsx: 'JavaScript React',
    julia: 'Julia',
    kotlin: 'Kotlin',
    latex: 'LaTeX',
    less: 'Less',
    lua: 'Lua',
    make: 'Makefile',
    markdown: 'Markdown',
    nginx: 'Nginx',
    nix: 'Nix',
    'objective-c': 'Objective-C',
    perl: 'Perl',
    php: 'PHP',
    plaintext: 'Plain Text',
    powershell: 'PowerShell',
    prisma: 'Prisma',
    proto: 'Protocol Buffers',
    python: 'Python',
    r: 'R',
    ruby: 'Ruby',
    rust: 'Rust',
    scala: 'Scala',
    scss: 'SCSS',
    shellscript: 'Shell Script',
    sql: 'SQL',
    svelte: 'Svelte',
    swift: 'Swift',
    terraform: 'Terraform',
    toml: 'TOML',
    tsx: 'TypeScript React',
    typescript: 'TypeScript',
    vue: 'Vue',
    wasm: 'WebAssembly',
    xml: 'XML',
    yaml: 'YAML',
    zig: 'Zig',
};
/** Exact lowercased filenames that identify a code or plain-text document without an extension. */
const FILENAMES = {
    makefile: 'make',
    gnumakefile: 'make',
    dockerfile: 'docker',
    containerfile: 'docker',
    'cmakelists.txt': 'cmake',
    'cargo.lock': 'toml',
    gemfile: 'ruby',
    rakefile: 'ruby',
    vagrantfile: 'ruby',
    podfile: 'ruby',
    jenkinsfile: 'groovy',
    'nginx.conf': 'nginx',
    '.env': 'dotenv',
    '.bashrc': 'shellscript',
    '.bash_profile': 'shellscript',
    '.zshrc': 'shellscript',
    '.zprofile': 'shellscript',
    '.profile': 'shellscript',
    '.editorconfig': 'ini',
    '.gitconfig': 'ini',
    '.npmrc': 'ini',
    '.prettierrc': 'jsonc',
    '.eslintrc': 'jsonc',
    '.babelrc': 'jsonc',
    'tsconfig.json': 'jsonc',
    'jsconfig.json': 'jsonc',
    '.gitignore': 'plaintext',
    '.gitattributes': 'plaintext',
    '.gitmodules': 'ini',
    '.dockerignore': 'plaintext',
    '.npmignore': 'plaintext',
    '.eslintignore': 'plaintext',
    '.prettierignore': 'plaintext',
    license: 'plaintext',
    licence: 'plaintext',
    copying: 'plaintext',
    notice: 'plaintext',
    authors: 'plaintext',
    readme: 'plaintext',
    changelog: 'plaintext',
    contributing: 'plaintext',
    todo: 'plaintext',
    procfile: 'plaintext',
    'go.mod': 'plaintext',
    'go.sum': 'plaintext',
    'requirements.txt': 'plaintext',
};
/**
 * Lowercased extensions (without leading dot) claimed by the code/text viewer.
 * Markdown extensions are deliberately absent here: `MarkdownViewer` claims them at higher
 * priority, and explicit `format: 'code'` still gets `markdown` highlighting via `CODE_EXT`.
 */
const EXTENSIONS = {
    // Plain text & data
    txt: 'plaintext',
    text: 'plaintext',
    log: 'plaintext',
    out: 'plaintext',
    csv: 'plaintext',
    tsv: 'plaintext',
    srt: 'plaintext',
    vtt: 'plaintext',
    lock: 'plaintext',
    // Web & JS/TS
    js: 'javascript',
    mjs: 'javascript',
    cjs: 'javascript',
    jsx: 'jsx',
    ts: 'typescript',
    mts: 'typescript',
    cts: 'typescript',
    tsx: 'tsx',
    html: 'html',
    htm: 'html',
    xhtml: 'html',
    css: 'css',
    scss: 'scss',
    sass: 'scss',
    less: 'less',
    vue: 'vue',
    svelte: 'svelte',
    astro: 'astro',
    gql: 'graphql',
    graphql: 'graphql',
    // Systems & native
    c: 'c',
    h: 'c',
    cc: 'cpp',
    cpp: 'cpp',
    cxx: 'cpp',
    hh: 'cpp',
    hpp: 'cpp',
    hxx: 'cpp',
    rs: 'rust',
    go: 'go',
    zig: 'zig',
    swift: 'swift',
    m: 'objective-c',
    mm: 'objective-c',
    wat: 'wasm',
    wast: 'wasm',
    // JVM, .NET & functional
    java: 'java',
    kt: 'kotlin',
    kts: 'kotlin',
    scala: 'scala',
    sc: 'scala',
    groovy: 'groovy',
    gradle: 'groovy',
    cs: 'csharp',
    fs: 'fsharp',
    fsx: 'fsharp',
    clj: 'clojure',
    cljs: 'clojure',
    cljc: 'clojure',
    edn: 'clojure',
    ex: 'elixir',
    exs: 'elixir',
    hs: 'haskell',
    dart: 'dart',
    // Scripting & scientific
    py: 'python',
    pyw: 'python',
    pyi: 'python',
    rb: 'ruby',
    php: 'php',
    phtml: 'php',
    pl: 'perl',
    pm: 'perl',
    lua: 'lua',
    r: 'r',
    jl: 'julia',
    // Shell, build & infra
    sh: 'shellscript',
    bash: 'shellscript',
    zsh: 'shellscript',
    ksh: 'shellscript',
    ps1: 'powershell',
    psm1: 'powershell',
    psd1: 'powershell',
    bat: 'bat',
    cmd: 'bat',
    dockerfile: 'docker',
    mk: 'make',
    cmake: 'cmake',
    nix: 'nix',
    tf: 'terraform',
    tfvars: 'terraform',
    hcl: 'terraform',
    // Config, schema & markup
    json: 'json',
    jsonc: 'jsonc',
    geojson: 'json',
    yaml: 'yaml',
    yml: 'yaml',
    toml: 'toml',
    xml: 'xml',
    xsl: 'xml',
    xsd: 'xml',
    plist: 'xml',
    csproj: 'xml',
    svg: 'xml',
    ini: 'ini',
    cfg: 'ini',
    conf: 'ini',
    properties: 'ini',
    env: 'dotenv',
    sql: 'sql',
    prisma: 'prisma',
    proto: 'proto',
    diff: 'diff',
    patch: 'diff',
    tex: 'latex',
    latex: 'latex',
    sty: 'latex',
    cls: 'latex',
};
/** Extensions recognized for highlighting when opened in `CodeViewer`, e.g. via `format: 'code'`. */
const EXTRA_HIGHLIGHT_EXTENSIONS = {
    md: 'markdown',
    markdown: 'markdown',
    mdown: 'markdown',
    mkdn: 'markdown',
    mkd: 'markdown',
    mdwn: 'markdown',
    mdtxt: 'markdown',
    mdtext: 'markdown',
};
const SHEBANG_INTERPRETERS = {
    sh: 'shellscript',
    bash: 'shellscript',
    zsh: 'shellscript',
    dash: 'shellscript',
    ash: 'shellscript',
    ksh: 'shellscript',
    python: 'python',
    python3: 'python',
    python2: 'python',
    node: 'javascript',
    nodejs: 'javascript',
    deno: 'typescript',
    bun: 'typescript',
    'ts-node': 'typescript',
    tsx: 'typescript',
    ruby: 'ruby',
    perl: 'perl',
    php: 'php',
    lua: 'lua',
    pwsh: 'powershell',
    powershell: 'powershell',
    rscript: 'r',
    elixir: 'elixir',
};
function matchByFilename(name) {
    const lower = name.toLowerCase();
    const exact = FILENAMES[lower];
    if (exact) {
        return exact;
    }
    if (lower.startsWith('.env.')) {
        return 'dotenv';
    }
    if (lower.startsWith('dockerfile.')) {
        return 'docker';
    }
    return undefined;
}
function matchByShebang(firstLine) {
    const match = /^#!\s*(?:\/usr\/bin\/env\s+(?:-\S+\s+)*|(?:\S*\/))?([a-zA-Z0-9_.+-]+)/.exec(firstLine);
    if (!match) {
        return undefined;
    }
    const interpreter = match[1].toLowerCase().replace(/\.exe$/, '');
    if (SHEBANG_INTERPRETERS[interpreter]) {
        return SHEBANG_INTERPRETERS[interpreter];
    }
    // Handles versioned binaries such as `python3.12` or `ruby3.3`.
    const base = interpreter.replace(/[\d.]+$/, '');
    return SHEBANG_INTERPRETERS[base];
}
export function detectLanguage(path, firstLine) {
    const name = basename(path);
    const byName = matchByFilename(name);
    if (byName) {
        return { id: byName, label: LABELS[byName] };
    }
    const ext = extname(path).slice(1).toLowerCase();
    if (ext) {
        const byExt = EXTENSIONS[ext] ?? EXTRA_HIGHLIGHT_EXTENSIONS[ext];
        if (byExt) {
            return { id: byExt, label: LABELS[byExt] };
        }
    }
    if (firstLine) {
        const byShebang = matchByShebang(firstLine);
        if (byShebang) {
            return { id: byShebang, label: LABELS[byShebang] };
        }
    }
    return { id: 'plaintext', label: LABELS.plaintext };
}
/** Whether `path` names a code or plain-text file claimed by `CodeViewer`. */
export function isCodeOrTextPath(path) {
    const name = basename(path);
    if (matchByFilename(name) !== undefined) {
        return true;
    }
    const ext = extname(path).slice(1).toLowerCase();
    return ext.length > 0 && Object.prototype.hasOwnProperty.call(EXTENSIONS, ext);
}
//# sourceMappingURL=languages.js.map