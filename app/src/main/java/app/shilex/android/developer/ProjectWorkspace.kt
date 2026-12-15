package app.shilex.android.developer

import android.content.Context
import app.shilex.android.data.Settings
import java.io.File

/** Private on-device project workspace. Files are confined to JARVIS app storage. */
class ProjectWorkspace(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "developer-workspace").canonicalFile

    private fun requireCodingEnabled() {
        check(Settings(appContext).termuxCodingEnabled) {
            "Termux Coding Mode is OFF. Turn it on in Settings → Developer tools to modify coding projects."
        }
    }

    fun createProject(name: String): File {
        requireCodingEnabled()
        require(validSegment(name))
        root.mkdirs()
        val folder = resolve(name)
        require(folder.mkdirs() || folder.isDirectory) { "Could not create project folder." }
        return folder
    }

    fun write(project: String, relativePath: String, content: ByteArray): File {
        requireCodingEnabled()
        require(validSegment(project) && DeveloperAgentPath.valid(relativePath))
        root.mkdirs()
        require(content.size <= MAX_FILE_BYTES) { "File exceeds the 2 MiB safety limit." }
        val projectRoot = resolve(project).canonicalFile
        require(projectRoot.path.startsWith(root.path + File.separator))
        projectRoot.mkdirs()
        val target = File(projectRoot, relativePath).canonicalFile
        require(target.path.startsWith(projectRoot.path + File.separator)) { "Path escapes project directory." }
        target.parentFile?.mkdirs()
        target.writeBytes(content)
        return target
    }

    fun read(project: String, relativePath: String): ByteArray {
        require(validSegment(project) && DeveloperAgentPath.valid(relativePath))
        val projectRoot = resolve(project).canonicalFile
        val target = File(projectRoot, relativePath).canonicalFile
        require(target.path.startsWith(projectRoot.path + File.separator))
        require(target.isFile && target.length() <= MAX_FILE_BYTES)
        return target.readBytes()
    }

    fun listProjects(): List<String> = if (root.isDirectory) root.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted().orEmpty() else emptyList()
    fun rootDirectory(): File = root

    private fun resolve(name: String) = File(root, name).canonicalFile
    private fun validSegment(value: String) = value.matches(Regex("[A-Za-z0-9_.-]{1,64}")) && value != "." && value != ".."

    companion object { private const val MAX_FILE_BYTES = 2 * 1024 * 1024 }
}

object DeveloperAgentPath {
    fun valid(path: String): Boolean = path.isNotBlank() && path.length <= 220 &&
        !path.startsWith('/') && path.split('/', '\\').none { it.isBlank() || it == ".." } &&
        path.matches(Regex("[A-Za-z0-9_./-]+"))
}
