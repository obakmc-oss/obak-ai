package com.obak.ai.coding

import java.io.File

data class ProjectFile(
    val path: String,
    val content: String
)

object ProjectSaver {

    private val fileHeader = Regex("(?m)^###\\s*FILE:\\s*(.+)$")

    /** Gemini এর উত্তর থেকে ফাইলের তালিকা বের করে। */
    fun parse(raw: String): List<ProjectFile> {
        val matches = fileHeader.findAll(raw).toList()
        if (matches.isEmpty()) return emptyList()

        val files = mutableListOf<ProjectFile>()
        for (i in matches.indices) {
            val current = matches[i]
            val start = current.range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else raw.length
            val path = current.groupValues[1].trim()
            val body = raw.substring(start, end).trim()
            val content = stripCodeFence(body)
            if (path.isNotEmpty() && content.isNotEmpty()) {
                files.add(ProjectFile(path, content))
            }
        }
        return files
    }

    /** ```kotlin ... ``` এর মতো মার্কডাউন ফেন্স সরায়। */
    private fun stripCodeFence(text: String): String {
        var t = text.trim()
        if (t.startsWith("```")) {
            val firstNewline = t.indexOf('\n')
            if (firstNewline >= 0) {
                t = t.substring(firstNewline + 1)
            }
            if (t.endsWith("```")) {
                t = t.substring(0, t.length - 3)
            }
        }
        return t.trim()
    }

    /**
     * ফাইলের পথ নিরাপদ কিনা দেখে। প্রজেক্টের বাইরে যায় এমন পথ (../, / দিয়ে শুরু, Windows ড্রাইভ) বাতিল।
     * নিরাপদ হলে প্রজেক্টের ভেতরের আপেক্ষিক পথ ফেরত দেয়, নাহলে null।
     */
    fun safeRelativePath(path: String): String? {
        val p = path.trim().replace('\\', '/')
        if (p.isEmpty() || p.startsWith("/") || p.contains(':')) return null

        val parts = p.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null

        return parts.joinToString("/")
    }

    /**
     * ফাইলগুলো সংরক্ষণ করে। projectName হলো প্রজেক্টের ফোল্ডার।
     * নিরাপদ নয় এমন পথের ফাইল বাদ যায়। ফেরত দেয় প্রজেক্ট ফোল্ডারের পথ।
     */
    fun save(baseDir: File, projectName: String, files: List<ProjectFile>): File {
        val safeName = projectName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
        val root = File(baseDir, safeName)
        root.mkdirs()

        val rootPath = root.canonicalPath + File.separator
        for (f in files) {
            val rel = safeRelativePath(f.path) ?: continue
            val target = File(root, rel)
            if (!target.canonicalPath.startsWith(rootPath)) continue

            target.parentFile?.mkdirs()
            target.writeText(f.content)
        }
        return root
    }
}