package com.codershubinc.aaxion_desk.core.file

data class BreadcrumbSegment(
    val name: String,
    val fullPath: String,
    val isRoot: Boolean = false,
    val isExternal: Boolean = false
)

object DrivePathHelper {

    fun normalizePath(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty() || trimmed == "/") return "/"
        return trimmed.trimEnd('/')
    }

    /**
     * Resolves a user-typed absolute or relative path against [currentPath], handling `.` and `..` segments.
     */
    fun resolveInputPath(currentPath: String, input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return normalizePath(currentPath)

        val baseParts = if (trimmed.startsWith("/")) {
            emptyList()
        } else {
            normalizePath(currentPath).split("/").filter { it.isNotEmpty() }
        }
        val stack = baseParts.toMutableList()
        for (segment in trimmed.split("/")) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.add(segment)
            }
        }
        return if (stack.isEmpty()) "/" else "/" + stack.joinToString("/")
    }

    fun canNavigateUp(currentPath: String): Boolean {
        val normalized = normalizePath(currentPath)
        return normalized != "/" && normalized.isNotEmpty()
    }

    fun getParentPath(currentPath: String): String {
        val normalized = normalizePath(currentPath)
        if (normalized == "/" || normalized.isEmpty()) return "/"
        return normalized.substringBeforeLast("/", "").ifEmpty { "/" }
    }

    fun isAncestor(ancestor: String, path: String): Boolean {
        val normAncestor = normalizePath(ancestor)
        val normPath = normalizePath(path)
        if (normAncestor == normPath) return false
        if (normAncestor == "/") return true
        return normPath.startsWith("$normAncestor/")
    }

    /**
     * Builds breadcrumb segments for [currentPath], collapsing Linux external mount prefixes
     * (`/run/media/<user>/<volume>`, `/media/<user>/<volume>`, `/mnt/<volume>`) so the root
     * external chip displays `<volume>` while preserving exact full filesystem paths.
     */
    fun buildBreadcrumbSegments(currentPath: String): List<BreadcrumbSegment> {
        val normalized = normalizePath(currentPath)
        val parts = normalized.split("/").filter { it.isNotEmpty() }

        val collapsedPrefixCount = when {
            parts.size >= 4 && parts[0] == "run" && parts[1] == "media" -> 4
            parts.size >= 3 && parts[0] == "media" -> 3
            parts.size >= 2 && parts[0] == "mnt" -> 2
            else -> 0
        }

        if (collapsedPrefixCount > 0) {
            val volumeName = parts[collapsedPrefixCount - 1]
            var acc = "/" + parts.take(collapsedPrefixCount).joinToString("/")
            val list = mutableListOf(
                BreadcrumbSegment(
                    name = volumeName,
                    fullPath = acc,
                    isRoot = true,
                    isExternal = true
                )
            )
            for (i in collapsedPrefixCount until parts.size) {
                acc += "/${parts[i]}"
                list.add(
                    BreadcrumbSegment(
                        name = parts[i],
                        fullPath = acc,
                        isRoot = false,
                        isExternal = true
                    )
                )
            }
            return list
        }

        val isExt = normalized.startsWith("/media") ||
            normalized.startsWith("/mnt") ||
            normalized.startsWith("/run/media") ||
            normalized.startsWith("/storage") ||
            normalized.contains("/external")

        val list = mutableListOf(
            BreadcrumbSegment(
                name = if (isExt) "External" else "Root",
                fullPath = "/",
                isRoot = true,
                isExternal = isExt
            )
        )

        var acc = ""
        for (part in parts) {
            acc += "/$part"
            list.add(
                BreadcrumbSegment(
                    name = part,
                    fullPath = acc,
                    isRoot = false,
                    isExternal = isExt
                )
            )
        }
        return list
    }
}
