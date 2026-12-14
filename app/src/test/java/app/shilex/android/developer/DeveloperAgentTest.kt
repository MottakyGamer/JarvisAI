package app.shilex.android.developer

import org.junit.Assert.*
import org.junit.Test

class DeveloperAgentTest {
    @Test fun androidPlanUsesBuildAndTestCommands() {
        val plan = DeveloperAgent.androidProject("~/projects/demo")
        assertEquals("./gradlew assembleDebug", plan.build)
        assertEquals("./gradlew test", plan.test)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsTraversal() {
        DeveloperAgent.androidProject("~/projects/../private")
    }
    @Test fun workspacePathsRejectAbsoluteAndTraversal() {
        assertFalse(DeveloperAgentPath.valid("/sdcard/file"))
        assertFalse(DeveloperAgentPath.valid("src/../../secret"))
        assertTrue(DeveloperAgentPath.valid("src/main/Main.kt"))
    }
}
