package ir.mmd.dodota

import com.squareup.moshi.Moshi
import ir.mmd.dodota.data.model.DodotaBackupPayload
import ir.mmd.dodota.data.model.ReminderBackupItem
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.GitHubReleaseDto
import ir.mmd.dodota.util.SecurityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class PhaseACoreLogicTest {

    @Test
    fun pbkdf2PinHash_usesUniqueSaltAndVerifiesCorrectly() {
        val hashA = SecurityHelper.hashPin("4829")
        val hashB = SecurityHelper.hashPin("4829")

        assertTrue(hashA.startsWith("pbkdf2_v1\$120000\$"))
        assertNotEquals(hashA, hashB)
        assertFalse(SecurityHelper.needsPinRehash(hashA))

        assertTrue(SecurityHelper.verifyPin("4829", hashA))
        assertTrue(SecurityHelper.verifyPin("4829", hashB))
        assertFalse(SecurityHelper.verifyPin("0000", hashA))
    }

    @Test
    fun legacySha256Pin_verifiesAndFlagsForRehash() {
        val legacyInput = "DODOTA_FINANCE_SECURE_SALT_2026:1234"
        val legacyHash = MessageDigest.getInstance("SHA-256")
            .digest(legacyInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        assertTrue(SecurityHelper.needsPinRehash(legacyHash))
        assertTrue(SecurityHelper.verifyPin("1234", legacyHash))
        assertFalse(SecurityHelper.verifyPin("9999", legacyHash))
    }

    @Test
    fun recoveryCode_hashesWithPbkdf2AndSupportsLegacyPlaintext() {
        val code = "DODOTA-7X9K-3M2W"
        val hashed = SecurityHelper.hashRecoveryCode(code)

        assertTrue(SecurityHelper.isRecoveryCodeHashed(hashed))
        assertTrue(SecurityHelper.verifyRecoveryCode("dodota-7x9k-3m2w", hashed))
        assertFalse(SecurityHelper.verifyRecoveryCode("DODOTA-0000-0000", hashed))

        // Legacy plaintext recovery code support
        assertFalse(SecurityHelper.isRecoveryCodeHashed(code))
        assertTrue(SecurityHelper.verifyRecoveryCode("  dodota-7x9k-3m2w ", code))
    }

    @Test
    fun evaluateTriggerTime_flagsPastTimeWithoutAutoShifting() {
        val pastDue = System.currentTimeMillis() - 86_400_000L
        val evalPast = AlarmHelper.evaluateTriggerTime(
            dueDateMillis = pastDue,
            offsetDays = 0,
            hour = 9,
            minute = 0
        )
        assertTrue(evalPast.isInPast)

        val futureDue = System.currentTimeMillis() + 3 * 86_400_000L
        val evalFuture = AlarmHelper.evaluateTriggerTime(
            dueDateMillis = futureDue,
            offsetDays = 1,
            hour = 9,
            minute = 30
        )
        assertFalse(evalFuture.isInPast)
        assertTrue(evalFuture.triggerMillis > System.currentTimeMillis())
    }

    @Test
    fun moshiCodegen_serializesWithoutKotlinJsonAdapterFactory() {
        val moshi = Moshi.Builder().build()

        val releaseAdapter = moshi.adapter(GitHubReleaseDto::class.java)
        val parsedRelease = releaseAdapter.fromJson("""{"tag_name":"v1.2.3","draft":false,"prerelease":false}""")
        assertNotNull(parsedRelease)
        assertEquals("v1.2.3", parsedRelease?.tagName)

        val backupAdapter = moshi.adapter(DodotaBackupPayload::class.java)
        val payload = DodotaBackupPayload(
            reminders = listOf(
                ReminderBackupItem(
                    id = 7L,
                    title = "چک اجاره",
                    dueDateTimeMillis = 1_800_000_000_000L,
                    snoozedUntilMillis = 1_800_000_600_000L
                )
            )
        )
        val json = backupAdapter.toJson(payload)
        val decoded = backupAdapter.fromJson(json)
        assertNotNull(decoded)
        assertEquals(1_800_000_600_000L, decoded?.reminders?.firstOrNull()?.snoozedUntilMillis)
    }
}
