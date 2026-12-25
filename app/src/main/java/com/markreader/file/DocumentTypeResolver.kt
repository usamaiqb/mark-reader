package com.markreader.file

/**
 * The single place that decides what a document is.
 *
 * Two tiers, cheapest first. The display name and the provider's MIME type place almost
 * every file without looking at a byte; content is consulted only to overrule them, when
 * what arrived is not text at all.
 *
 * The name beats the MIME type where both speak, because storage providers routinely
 * report `text/plain` or `application/octet-stream` for everything they are handed.
 */
object DocumentTypeResolver {

    /**
     * Type from the hints alone. Never returns [DocumentType.Binary] — whether the bytes
     * are text is not a question a file name can answer. Callers holding the content
     * should use [resolve] instead.
     */
    fun resolveFromHints(fileName: String, mimeType: String? = null): DocumentType =
        recognize(fileName, mimeType) ?: DocumentType.PlainText

    /**
     * As [resolveFromHints], but **null when neither hint places the file** rather than falling
     * back to [DocumentType.PlainText].
     *
     * The difference matters to callers that must not treat "unknown" as text. A reader can open
     * an unrecognised file as plain text and be right most of the time; something deciding
     * whether to decode bytes or stream them cannot, because the unrecognised case there is a
     * PNG, not a README.
     */
    fun recognize(fileName: String, mimeType: String? = null): DocumentType? {
        val name = fileName.substringAfterLast('/').lowercase()
        val byName = byExactName(name)
            ?: name.substringAfterLast('.', "").takeIf { name.contains('.') && it.isNotEmpty() }
                ?.let(::byExtension)
        return byName ?: byMimeType(mimeType)
    }

    private fun byExactName(name: String): DocumentType? = when {
        name in EXACT_NAMES -> EXACT_NAMES[name]
        name.startsWith(".env.") -> DocumentType.SourceCode("dotenv")
        name.startsWith("dockerfile.") -> DocumentType.SourceCode("docker")
        else -> null
    }

    /**
     * Type from the hints, with [content] overruling them when it does not look like text.
     * A `.md` file full of NUL bytes is binary whatever its name claims.
     */
    fun resolve(fileName: String, mimeType: String?, content: String): DocumentType =
        if (isProbablyBinary(content)) {
            DocumentType.Binary
        } else {
            resolveFromHints(fileName, mimeType)
        }

    /**
     * The blob tier. NUL anywhere, or more than 5% unprintable characters in the opening
     * sample, and the file is not something to render as text.
     */
    fun isProbablyBinary(text: String): Boolean {
        if (text.contains('\u0000')) return true
        val sample = text.take(BINARY_SAMPLE_CHARS)
        if (sample.isEmpty()) return false
        val nonPrintable = sample.count { it < ' ' && it != '\n' && it != '\r' && it != '\t' }
        return nonPrintable > sample.length / BINARY_UNPRINTABLE_RATIO
    }

    /** Backs [OPENABLE_MIME_TYPES]; see there for what the three groups are for. */
    internal fun openableMimeTypes(): Array<String> = (
        listOf("text/*") +
            MIME_TYPES.keys.filterNot { it.startsWith("text/") } +
            "application/octet-stream"
        ).toTypedArray()

    private fun byExtension(extension: String): DocumentType? = when (extension) {
        in MARKDOWN_EXTENSIONS -> DocumentType.Markdown
        in CSV_EXTENSIONS -> DocumentType.Csv
        in PLAIN_TEXT_EXTENSIONS -> DocumentType.PlainText
        else -> SOURCE_CODE_EXTENSIONS[extension]?.let { DocumentType.SourceCode(it) }
    }

    private fun byMimeType(mimeType: String?): DocumentType? {
        val bare = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return MIME_TYPES[bare]
    }

    private const val BINARY_SAMPLE_CHARS = 2000
    private const val BINARY_UNPRINTABLE_RATIO = 20

    private val MARKDOWN_EXTENSIONS = setOf(
        "md", "markdown", "mdown", "mkd", "mkdn", "mdwn", "mdtxt", "mdtext", "workbook"
    )

    private val CSV_EXTENSIONS = setOf("csv")

    private val PLAIN_TEXT_EXTENSIONS = setOf("txt", "text", "log", "out", "tsv", "srt", "vtt", "lock")

    private val SOURCE_CODE_EXTENSIONS = mapOf(
        "java" to "java",
        "kt" to "kotlin",
        "kts" to "kotlin",
        "py" to "python",
        "pyw" to "python",
        "pyi" to "python",
        "js" to "javascript",
        "mjs" to "javascript",
        "cjs" to "javascript",
        "jsx" to "javascript",
        "ts" to "typescript",
        "mts" to "typescript",
        "cts" to "typescript",
        "tsx" to "typescript",
        "c" to "c",
        "h" to "c",
        "cpp" to "cpp",
        "cc" to "cpp",
        "cxx" to "cpp",
        "hh" to "cpp",
        "hpp" to "cpp",
        "hxx" to "cpp",
        "cs" to "csharp",
        "fs" to "fsharp",
        "fsx" to "fsharp",
        "swift" to "swift",
        "m" to "objective-c",
        "mm" to "objective-c",
        "go" to "go",
        "rs" to "rust",
        "zig" to "zig",
        "wat" to "wasm",
        "wast" to "wasm",
        "rb" to "ruby",
        "php" to "php",
        "phtml" to "php",
        "pl" to "perl",
        "pm" to "perl",
        "lua" to "lua",
        "r" to "r",
        "jl" to "julia",
        "scala" to "scala",
        "sc" to "scala",
        "groovy" to "groovy",
        "gradle" to "groovy",
        "clj" to "clojure",
        "cljs" to "clojure",
        "cljc" to "clojure",
        "edn" to "clojure",
        "ex" to "elixir",
        "exs" to "elixir",
        "hs" to "haskell",
        "dart" to "dart",
        "json" to "json",
        "jsonc" to "jsonc",
        "geojson" to "json",
        "yaml" to "yaml",
        "yml" to "yaml",
        "toml" to "toml",
        "html" to "html",
        "htm" to "html",
        "xhtml" to "html",
        "xml" to "xml",
        "xsl" to "xml",
        "xsd" to "xml",
        "plist" to "xml",
        "csproj" to "xml",
        "svg" to "xml",
        "css" to "css",
        "scss" to "scss",
        "sass" to "scss",
        "less" to "less",
        "vue" to "vue",
        "svelte" to "svelte",
        "astro" to "astro",
        "gql" to "graphql",
        "graphql" to "graphql",
        "sql" to "sql",
        "prisma" to "prisma",
        "proto" to "proto",
        "sh" to "bash",
        "bash" to "bash",
        "zsh" to "bash",
        "ksh" to "bash",
        "ps1" to "powershell",
        "psm1" to "powershell",
        "psd1" to "powershell",
        "bat" to "bat",
        "cmd" to "bat",
        "dockerfile" to "docker",
        "mk" to "makefile",
        "cmake" to "cmake",
        "nix" to "nix",
        "tf" to "terraform",
        "tfvars" to "terraform",
        "hcl" to "terraform",
        "ini" to "ini",
        "cfg" to "ini",
        "conf" to "ini",
        "properties" to "ini",
        "env" to "dotenv",
        "diff" to "diff",
        "patch" to "diff",
        "tex" to "latex",
        "latex" to "latex",
        "sty" to "latex",
        "cls" to "latex"
    )

    private val EXACT_NAMES = mapOf(
        "makefile" to DocumentType.SourceCode("makefile"),
        "gnumakefile" to DocumentType.SourceCode("makefile"),
        "dockerfile" to DocumentType.SourceCode("docker"),
        "containerfile" to DocumentType.SourceCode("docker"),
        "cmakelists.txt" to DocumentType.SourceCode("cmake"),
        "cargo.lock" to DocumentType.SourceCode("toml"),
        "gemfile" to DocumentType.SourceCode("ruby"),
        "rakefile" to DocumentType.SourceCode("ruby"),
        "vagrantfile" to DocumentType.SourceCode("ruby"),
        "podfile" to DocumentType.SourceCode("ruby"),
        "jenkinsfile" to DocumentType.SourceCode("groovy"),
        "nginx.conf" to DocumentType.SourceCode("nginx"),
        ".env" to DocumentType.SourceCode("dotenv"),
        ".bashrc" to DocumentType.SourceCode("bash"),
        ".bash_profile" to DocumentType.SourceCode("bash"),
        ".zshrc" to DocumentType.SourceCode("bash"),
        ".zprofile" to DocumentType.SourceCode("bash"),
        ".profile" to DocumentType.SourceCode("bash"),
        ".editorconfig" to DocumentType.SourceCode("ini"),
        ".gitconfig" to DocumentType.SourceCode("ini"),
        ".gitmodules" to DocumentType.SourceCode("ini"),
        ".npmrc" to DocumentType.SourceCode("ini"),
        ".prettierrc" to DocumentType.SourceCode("jsonc"),
        ".eslintrc" to DocumentType.SourceCode("jsonc"),
        ".babelrc" to DocumentType.SourceCode("jsonc"),
        "tsconfig.json" to DocumentType.SourceCode("jsonc"),
        "jsconfig.json" to DocumentType.SourceCode("jsonc"),
        ".gitignore" to DocumentType.PlainText,
        ".gitattributes" to DocumentType.PlainText,
        ".dockerignore" to DocumentType.PlainText,
        ".npmignore" to DocumentType.PlainText,
        ".eslintignore" to DocumentType.PlainText,
        ".prettierignore" to DocumentType.PlainText,
        "license" to DocumentType.PlainText,
        "licence" to DocumentType.PlainText,
        "copying" to DocumentType.PlainText,
        "notice" to DocumentType.PlainText,
        "authors" to DocumentType.PlainText,
        "readme" to DocumentType.PlainText,
        "changelog" to DocumentType.PlainText,
        "contributing" to DocumentType.PlainText,
        "todo" to DocumentType.PlainText,
        "procfile" to DocumentType.PlainText,
        "go.mod" to DocumentType.PlainText,
        "go.sum" to DocumentType.PlainText,
        "requirements.txt" to DocumentType.PlainText
    )

    private val MIME_TYPES = mapOf(
        "text/markdown" to DocumentType.Markdown,
        "text/x-markdown" to DocumentType.Markdown,
        "text/csv" to DocumentType.Csv,
        "text/comma-separated-values" to DocumentType.Csv,
        "text/html" to DocumentType.SourceCode("html"),
        "text/css" to DocumentType.SourceCode("css"),
        "text/javascript" to DocumentType.SourceCode("javascript"),
        "text/xml" to DocumentType.SourceCode("xml"),
        "text/x-java-source" to DocumentType.SourceCode("java"),
        "text/x-python" to DocumentType.SourceCode("python"),
        "text/x-yaml" to DocumentType.SourceCode("yaml"),
        "application/json" to DocumentType.SourceCode("json"),
        "application/xml" to DocumentType.SourceCode("xml"),
        "application/javascript" to DocumentType.SourceCode("javascript"),
        "application/x-yaml" to DocumentType.SourceCode("yaml"),
        "application/x-sh" to DocumentType.SourceCode("bash")
    )
}

/**
 * The picker's filter, derived from the resolver's own MIME table so the two cannot drift.
 *
 * The `text/` wildcard subsumes every `text/` entry in one line. `application/octet-stream`
 * is the escape hatch for providers that type nothing at all — the resolver's blob tier is
 * what catches the genuinely binary files it lets through.
 */
val OPENABLE_MIME_TYPES: Array<String> = DocumentTypeResolver.openableMimeTypes()
