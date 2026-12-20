package app.habitlab.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AboutInfoTest {
    @Test fun aboutVersionMatchesTheAndroidVersionName() {
        val gradle = repoFile("composeApp/build.gradle.kts").readText()
        val versionName = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(gradle)?.groupValues?.get(1)
        assertEquals(versionName, APP_VERSION)
    }

    @Test fun pendingDecisionsMirrorTheDecisionsDoc() {
        val doc = repoFile("docs/DECISIONS.md").readText()
        val waiting = doc.substringAfter("## Waiting on you").substringBefore("## Decided")
        val titles = Regex("""^\d+\.\s+\*\*(.+?)\.\*\*""", RegexOption.MULTILINE).findAll(waiting).map { it.groupValues[1] }.toList()
        assertEquals(19, PENDING_DECISIONS.size)
        assertEquals(titles, PENDING_DECISIONS.map { it.first })
        assertTrue(RECENT_DECISIONS.isNotEmpty())
    }

    @Test fun changelogVersionsMatchWebAndDoc() {
        val android = repoFile("composeApp/src/commonMain/kotlin/app/habitlab/ui/AboutInfo.kt").readText()
        val block = android.substringAfter("internal val CHANGELOG_ENTRIES").substringBefore("/** Mirrors \"Decided\"")
        val androidVersions = Regex(""""(\d+\.\d+\.\d+)"\s+to""").findAll(block).map { it.groupValues[1] }.toList()
        val web = repoFile("sync-server/src/main/resources/webapp/app.js").readText()
        val webBlock = web.substringAfter("const CHANGES").substringBefore("const RECENTLY_DECIDED")
        val webVersions = Regex("""\['([0-9.]+)',""").findAll(webBlock).map { it.groupValues[1] }.toList()
        assertEquals(androidVersions, webVersions)
        assertTrue(androidVersions.isNotEmpty())
        val changelog = repoFile("CHANGELOG.md").readText()
        androidVersions.forEach { assertTrue(changelog.contains(it), "CHANGELOG.md mentions $it") }
    }
}
