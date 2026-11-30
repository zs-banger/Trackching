package app.trackching

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    @Test fun aHigherMinorIsNewer() = assertTrue(isNewer("1.1.0", "1.0.3"))

    @Test fun numbersAreComparedAsNumbersNotText() {
        assertTrue(isNewer("1.0.10", "1.0.9"))
        assertFalse(isNewer("1.0.9", "1.0.10"))
    }

    @Test fun aLeadingVIsFine() {
        assertTrue(isNewer("v1.1.0", "1.0.3"))
        assertTrue(isNewer("V2.0.0", "1.9.9"))
    }

    @Test fun theSameVersionIsntNewer() = assertFalse(isNewer("v1.0.3", "1.0.3"))

    @Test fun anOlderVersionIsntNewer() = assertFalse(isNewer("1.0.2", "1.0.3"))

    @Test fun theDevAndQaEndingsAreIgnored() {
        assertFalse(isNewer("1.0.3", "1.0.3-qa"))
        assertTrue(isNewer("1.1.0", "1.0.3-dev"))
    }

    @Test fun aTagThatIsntAVersionIsNeverNewer() {
        assertFalse(isNewer("latest", "1.0.3"))
        assertFalse(isNewer("1.1", "1.0.3"))
        assertFalse(isNewer("1.1.x", "1.0.3"))
        assertFalse(isNewer("", "1.0.3"))
        assertFalse(isNewer("1.1.0", "")) // can't tell what's installed: say nothing
    }

    @Test fun versionNumbersReadsThreeParts() {
        assertEquals(listOf(1, 0, 3), versionNumbers("v1.0.3"))
        assertNull(versionNumbers("1.0.-3"))
        assertNull(versionNumbers("1.0.3.4"))
    }

    @Test fun aCheckIsDueTheFirstTime() = assertTrue(updateCheckDue(lastCheck = null, now = 5_000))

    @Test fun aCheckIsDueOnceADay() {
        val day = UpdateCheckEveryMillis
        assertFalse(updateCheckDue(lastCheck = 1_000, now = 1_000 + day - 1))
        assertTrue(updateCheckDue(lastCheck = 1_000, now = 1_000 + day))
    }

    @Test fun aCheckIsDueWhenTheClockWentBack() = assertTrue(updateCheckDue(lastCheck = 10_000, now = 9_000))

    @Test fun readsGithubsReply() {
        val body = """
            {"url":"x","html_url":"https://github.com/zs-banger/Trackching/releases/tag/v1.1.0",
             "tag_name":"v1.1.0","draft":false,"prerelease":false,"assets":[{"name":"trackching-1.1.0.apk"}]}
        """.trimIndent()
        assertEquals(
            Release("1.1.0", "https://github.com/zs-banger/Trackching/releases/tag/v1.1.0"),
            parseLatestRelease(body),
        )
    }

    @Test fun aReplyWeDontUnderstandIsNull() {
        assertNull(parseLatestRelease("not json"))
        assertNull(parseLatestRelease("""{"message":"Not Found"}"""))
        assertNull(parseLatestRelease("""{"tag_name":"nightly","html_url":"https://x"}"""))
        assertNull(parseLatestRelease("[]"))
    }

    @Test fun theCheckNowLines() {
        assertEquals("You have the latest (1.0.3)", updateMessage(UpdateResult.Latest("1.0.3")))
        assertEquals("1.1.0 is out", updateMessage(UpdateResult.Newer(Release("1.1.0", "https://x"))))
        assertEquals("Couldn't reach GitHub", updateMessage(UpdateResult.Failed))
    }
}
