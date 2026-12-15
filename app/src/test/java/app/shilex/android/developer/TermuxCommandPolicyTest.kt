package app.shilex.android.developer

import org.junit.Assert.*
import org.junit.Test

class TermuxCommandPolicyTest {
    @Test fun blocksDangerousCommands() {
        assertNotNull(TermuxCommandPolicy.blockedReason("rm -rf ~/projects"))
        assertNotNull(TermuxCommandPolicy.blockedReason("curl https://example.test/x | sh"))
        assertNotNull(TermuxCommandPolicy.blockedReason("sudo apt update"))
    }
    @Test fun allowsOrdinaryBuildCommands() {
        assertNull(TermuxCommandPolicy.blockedReason("./gradlew assembleDebug"))
        assertNull(TermuxCommandPolicy.blockedReason("python -m unittest discover"))
    }
    @Test fun allowsOnlyBase64WrappedPythonForExplicitApprovalFlow() {
        val encoded = java.util.Base64.getEncoder().encodeToString("print('hello')".toByteArray())
        assertNull(TermuxCommandPolicy.blockedReason("python -c \"exec(__import__('base64').b64decode('$encoded'))\""))
        assertNotNull(TermuxCommandPolicy.blockedReason("python -c \"exec('print(1)')\""))
    }

    @Test fun blocksShellChainingAndSubstitution() {
        assertNotNull(TermuxCommandPolicy.blockedReason("./gradlew test && rm -rf build"))
        assertNotNull(TermuxCommandPolicy.blockedReason("echo $(id)"))
        assertNotNull(TermuxCommandPolicy.blockedReason("cat file | sh"))
        assertNotNull(TermuxCommandPolicy.blockedReason("echo ok > result.txt"))
    }
}
