package app.trackching

import kotlin.test.Test
import kotlinx.datetime.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateInstallTest {
    @Test fun aMatchingDigestPasses() {
        assertTrue(digestMatches("sha256:AB12cd", "ab12CD"))
        assertFalse(digestMatches("sha256:ab12cd", "ab12ce"))
    }

    @Test fun noDigestLeavesItToTheKeyCheck() {
        assertTrue(digestMatches(null, "ab12"))
        assertTrue(digestMatches("", "ab12"))
    }

    private fun problem(
        digestOk: Boolean = true,
        apkPackage: String? = "app.trackching",
        sameKey: Boolean = true,
        apkCode: Long = 5,
        installedCode: Long = 4,
    ) = installProblem(digestOk, apkPackage, "app.trackching", sameKey, apkCode, installedCode)

    @Test fun everythingRightInstalls() = assertNull(problem())

    @Test fun eachCheckSaysWhichOneFailed() {
        assertEquals(InstallProblem.Damaged, problem(digestOk = false))
        assertEquals(InstallProblem.Unreadable, problem(apkPackage = null))
        assertEquals(InstallProblem.NotTrackching, problem(apkPackage = "com.other.app"))
        assertEquals(InstallProblem.OtherKey, problem(sameKey = false))
        assertEquals(InstallProblem.NotNewer, problem(apkCode = 4))
        assertEquals(InstallProblem.NotNewer, problem(apkCode = 3))
    }

    @Test fun aDamagedFileIsReportedFirst() =
        assertEquals(InstallProblem.Damaged, problem(digestOk = false, sameKey = false, apkCode = 1))

    @Test fun backUpFirstAfterAWeek() {
        val today = LocalDate(2026, 12, 10)
        assertTrue(backUpFirst(null, today))
        assertFalse(backUpFirst(LocalDate(2026, 12, 3), today)) // 7 days
        assertTrue(backUpFirst(LocalDate(2026, 12, 2), today))  // 8 days
    }
}
