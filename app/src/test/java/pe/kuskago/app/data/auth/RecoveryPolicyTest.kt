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
    private val pending = PendingRecovery("persona@example.com", "equipo-a", "local-owner-snapshot", 2000L)
    @Test fun pendingLinkRequiresVerifiedRemoteIdentity() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requirePendingOwner(pending, "local-owner-snapshot", identity(verified = false), 1000L) }
    }
    @Test fun pendingLinkCannotMoveToAnotherMailbox() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requirePendingOwner(pending, "local-owner-snapshot", identity().copy(email = "other@example.com"), 1000L) }
    }
    @Test fun pendingLinkCannotMoveToAnotherProject() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requirePendingOwner(pending, "local-owner-snapshot", identity(project = "other"), 1000L) }
    }
    @Test fun pendingLinkCannotSurviveLocalOwnerChange() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requirePendingOwner(pending, "changed-owner", identity(), 1000L) }
    }
    @Test fun expiredPendingLinkCannotAuthenticate() {
        assertThrows(RecoveryException::class.java) { RecoveryPolicy.requirePendingOwner(pending, "local-owner-snapshot", identity(), 2000L) }
    }
    @Test fun provenLocalOwnerAndVerifiedMailboxCanCompletePendingLink() {
        RecoveryPolicy.requirePendingOwner(pending, "local-owner-snapshot", identity(), 1000L)
    }
}
