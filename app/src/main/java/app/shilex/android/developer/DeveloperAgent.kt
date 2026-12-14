package app.shilex.android.developer

/** Reusable, local development plans. Plans are proposals; dispatch still requires exact approval. */
object DeveloperAgent {
    data class Plan(val title: String, val workingDirectory: String, val inspect: List<String>, val build: String?, val test: String?)

    fun androidProject(path: String): Plan {
        require(validProjectPath(path))
        return Plan("Android project", path, listOf("pwd", "ls -la", "git status --short"), "./gradlew assembleDebug", "./gradlew test")
    }

    fun pythonProject(path: String): Plan {
        require(validProjectPath(path))
        return Plan("Python project", path, listOf("pwd", "ls -la", "python --version"), "python -m compileall .", "python -m unittest discover")
    }

    fun nodeProject(path: String): Plan {
        require(validProjectPath(path))
        return Plan("Node.js project", path, listOf("pwd", "ls -la", "node --version", "npm --version"), "npm run build", "npm test")
    }

    fun gitStatus(path: String): String {
        require(validProjectPath(path)); return "git status --short"
    }

    private fun validProjectPath(path: String): Boolean = path.length in 1..200 &&
        path.matches(Regex("[A-Za-z0-9_./~+ -]+")) && path.split('/').none { it == ".." }
}
