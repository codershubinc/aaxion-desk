package com.codershubinc.aaxion_desk.core.fileclassifier

import java.util.Locale

/**
 * Pure Devicon SVG URL resolver for file icons.
 */
object DeviconHelper {

    private const val DEVICON_BASE_URL = "https://cdn.jsdelivr.net/gh/devicons/devicon@latest/icons"

    fun getDeviconUrl(fileName: String, extension: String): String? {
        val ext = extension.lowercase(Locale.ROOT)
        val lowerName = fileName.lowercase(Locale.ROOT)

        val iconPath = when {
            ext in setOf("kt", "kts") -> "kotlin/kotlin-original.svg"
            ext in setOf("ts", "tsx") -> "typescript/typescript-original.svg"
            ext in setOf("js", "jsx", "mjs", "cjs") -> "javascript/javascript-original.svg"
            ext in setOf("py", "pyw") -> "python/python-original.svg"
            ext == "java" -> "java/java-original.svg"
            ext == "rs" -> "rust/rust-original.svg"
            ext == "go" -> "go/go-original.svg"
            ext in setOf("cpp", "cc", "cxx", "hpp") -> "cplusplus/cplusplus-original.svg"
            ext in setOf("c", "h") -> "c/c-original.svg"
            ext == "cs" -> "csharp/csharp-original.svg"
            ext in setOf("html", "htm") -> "html5/html5-original.svg"
            ext in setOf("css", "scss", "sass", "less") -> "css3/css3-original.svg"
            ext == "json" -> "json/json-original.svg"
            ext in setOf("md", "markdown") || lowerName.startsWith("readme") -> "markdown/markdown-original.svg"
            ext == "dockerfile" || lowerName == "dockerfile" || lowerName == "containerfile" || lowerName == ".dockerignore" -> "docker/docker-original.svg"
            lowerName.startsWith(".git") -> "git/git-original.svg"
            lowerName in setOf("makefile", "gnumakefile", ".bashrc", ".zshrc", ".profile") -> "bash/bash-original.svg"
            ext in setOf("yaml", "yml") -> "yaml/yaml-original.svg"
            ext == "sql" -> "mysql/mysql-original.svg"
            ext == "php" -> "php/php-original.svg"
            ext == "rb" || lowerName in setOf("gemfile", "rakefile") -> "ruby/ruby-original.svg"
            ext == "swift" -> "swift/swift-original.svg"
            ext == "dart" -> "dart/dart-original.svg"
            ext == "lua" -> "lua/lua-original.svg"
            else -> null
        }

        return iconPath?.let { "$DEVICON_BASE_URL/$it" }
    }
}
