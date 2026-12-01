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
             "tag_name":"v1.1.0","draft":false,"prerelease":false,"body":"### Added\n- Updates",
             "assets":[{"name":"trackching-1.1.0-mapping.txt","size":900},{"name":"trackching-1.1.0.apk","size":3145728,
               "browser_download_url":"https://github.com/d/trackching-1.1.0.apk","digest":"sha256:ab12"}]}
        """.trimIndent()
        assertEquals(
            Release(
                "1.1.0", "https://github.com/zs-banger/Trackching/releases/tag/v1.1.0", "### Added\n- Updates", 3_145_728,
                apkUrl = "https://github.com/d/trackching-1.1.0.apk", apkDigest = "sha256:ab12",
            ),
            parseLatestRelease(body),
        )
    }

    @Test fun aReleaseWithoutOurApkHasNoSize() {
        val body = """{"tag_name":"v1.1.0","html_url":"https://x","assets":[{"name":"app-release.apk","size":5}]}"""
        assertNull(parseLatestRelease(body)?.apkSize)
    }

    @Test fun aFieldOfTheWrongShapeIsNull() =
        assertNull(parseLatestRelease("""{"tag_name":{"a":1},"html_url":"https://x"}"""))

    private val saved = mapOf(
        "updates_latest" to "1.1.0",
        "updates_page" to "https://x",
        "updates_notes" to "### Added",
        "updates_apk_size" to "3000000",
    )

    @Test fun homeShowsANewerVersion() =
        assertEquals(Release("1.1.0", "https://x", "### Added", 3_000_000), updateToShow(saved, "1.0.3"))

    @Test fun homeHidesItOnceInstalled() {
        assertNull(updateToShow(saved, "1.1.0"))
        assertNull(updateToShow(saved, "1.2.0"))
    }

    @Test fun homeHidesItWhenTheSwitchIsOff() = assertNull(updateToShow(saved + ("updates_check" to "false"), "1.0.3"))

    @Test fun homeHidesItWithoutAnApk() = assertNull(updateToShow(saved + ("updates_apk_size" to ""), "1.0.3"))

    @Test fun laterHidesThatVersionButNotTheNext() {
        assertNull(updateToShow(saved + ("updates_later" to "1.1.0"), "1.0.3"))
        assertEquals("1.2.0", updateToShow(saved + ("updates_later" to "1.1.0") + ("updates_latest" to "1.2.0"), "1.0.3")?.version)
    }

    // P7-12: the update is a HEADS UP line, built from the saved check.

    @Test fun theUpdateLineComesFromTheSavedCheck() {
        val line = updateToShow(saved, "1.0.3")?.let { updateInsight(it) }
        assertEquals("update:1.1.0", line?.key)
        assertEquals("Trackching 1.1.0 is out", line?.title)
        assertEquals("3.0 MB · see what's new", line?.detail)
        assertEquals(InsightTarget.Update, line?.target)
        assertEquals(Tier.Soon, line?.tier)
    }

    @Test fun theUpdateLineGoesOnceThatVersionIsInstalled() =
        assertNull(updateToShow(saved, "1.1.0")?.let { updateInsight(it) })

    @Test fun theUpdateLineFollowsTheDownload() {
        val release = updateToShow(saved, "1.0.3")!!
        assertEquals("Downloading… 40%", updateInsight(release, InstallState.Downloading(40)).detail)
        assertEquals("Downloading…", updateInsight(release, InstallState.Downloading(null)).detail)
    }

    @Test fun theUpdateLineIsFirstInSoon() {
        fun line(key: String, rule: InsightRule) = Insight(key, rule, key, "", InsightTarget.Ious)
        val overdue = line("overdue:iou-1", InsightRule.Overdue)
        val dueSoon = line("due-soon:iou-2", InsightRule.DueSoon)
        val backup = line("backup:none", InsightRule.Backup)
        val update = updateInsight(updateToShow(saved, "1.0.3")!!)
        assertEquals(listOf(overdue, update, dueSoon, backup), withUpdate(listOf(overdue, dueSoon, backup), update))
        assertEquals(listOf(overdue), withUpdate(listOf(overdue), null))
    }

    @Test fun downloadSizes() {
        assertEquals("3.1 MB", downloadSize(3_145_728))
        assertEquals("15.0 MB", downloadSize(14_960_000))
        assertEquals("850 KB", downloadSize(850_000))
    }

    @Test fun notesBecomePlainLines() {
        assertEquals(
            listOf(NoteLine("Added", heading = true), NoteLine("• Updates", heading = false), NoteLine("Thanks", heading = false)),
            noteLines("### Added\n- Updates\n\nThanks\n"),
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
