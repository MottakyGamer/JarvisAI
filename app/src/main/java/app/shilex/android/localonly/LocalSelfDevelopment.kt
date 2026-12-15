package app.shilex.android.localonly

import java.io.File

/** Safe staging helpers: never edits the installed APK or live source without an explicit commit. */
object LocalSelfDevelopment {
    data class StagedChange(val stagingDirectory: File, val backupDirectory: File, val files: List<String>)

    fun validateRelativePath(path: String): Boolean = path.isNotBlank() && path.length <= 240 &&
        !path.startsWith('/') && path.split('/', '\\').none { it == ".." || it.isBlank() } &&
        path.matches(Regex("[A-Za-z0-9_./-]+"))

    fun stage(root: File, relativePath: String, newContents: ByteArray): File {
        require(validateRelativePath(relativePath)) { "Invalid relative path." }
        require(newContents.size <= 2 * 1024 * 1024) { "Staged file exceeds 2 MiB." }
        val canonicalRoot = root.canonicalFile
        val target = File(canonicalRoot, relativePath).canonicalFile
        require(target.path.startsWith(canonicalRoot.path + File.separator)) { "Path escapes project root." }
        val staging = File(canonicalRoot, ".jarvis-staging/$relativePath").canonicalFile
        require(staging.path.startsWith(File(canonicalRoot, ".jarvis-staging").canonicalPath + File.separator))
        staging.parentFile?.mkdirs()
        staging.writeBytes(newContents)
        return staging
    }
}
