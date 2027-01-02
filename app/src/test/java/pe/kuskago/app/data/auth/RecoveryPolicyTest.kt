package pe.kuskago.app.data.auth

import org.junit.Assert.assertThrows
import org.junit.Test

class RecoveryPolicyTest {
    private val binding = RecoveryBinding("uid-a", "persona@example.com", "equipo-a")
    private fun identity(uid: String = "uid-a", project: String = "equipo-a", verified: Boolean = true) =
        RecoveryIdentity(uid, "persona@example.com", project, verified)

    @Test fun verifiedEmailFromAnotherUidDoesNotOwnLocalData() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requireSameAccount(binding, identity(uid = "uid-b")) }
    }
    @Test fun uidFromAnotherProjectDoesNotOwnLocalData() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requireSameAccount(binding, identity(project = "otro-equipo")) }
    }
    @Test fun passwordWithoutVerifiedEmailCannotFinishLink() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requireVerified(identity(verified = false)) }
    }
    @Test fun verifiedUidAndProjectAreAccepted() {
        RecoveryPolicy.requireSameAccount(binding, identity())
    }
    @Test fun smsCannotAccidentallyFallBackToEmailOrSend() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requireChannel(RecoveryChannel.SMS) }
    }
    @Test fun emailCanBeUsedForRecovery() {
        RecoveryPolicy.requireChannel(RecoveryChannel.EMAIL)
        RecoveryPolicy.requireEmail("persona@example.com")
    }
    @Test fun authenticationReasonsStayDistinctAndUnknownContentIsNotDisplayed() {
        org.junit.Assert.assertEquals(RecoveryFailure.UNVERIFIED, RecoveryPolicy.loginFailure("NotAllowed").failure)
        org.junit.Assert.assertEquals(RecoveryFailure.LOCKED_OUT, RecoveryPolicy.loginFailure("LockedOut").failure)
        org.junit.Assert.assertEquals(RecoveryFailure.INVALID_CREDENTIALS, RecoveryPolicy.loginFailure("Failed").failure)
        val unknown = RecoveryPolicy.loginFailure("private-server-detail")
        org.junit.Assert.assertEquals(RecoveryFailure.UNKNOWN, unknown.failure)
        org.junit.Assert.assertFalse(unknown.message.orEmpty().contains("private-server-detail"))
    }
}
