package com.dantelin.healthjournal.ios

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.i18n.AppLanguage
import com.dantelin.healthjournal.i18n.En
import com.dantelin.healthjournal.i18n.ZhHans
import com.dantelin.healthjournal.i18n.ZhHant
import com.dantelin.healthjournal.i18n.stringsFor
import com.dantelin.healthjournal.ui.App
import com.dantelin.healthjournal.ui.Navigator
import com.dantelin.healthjournal.ui.PlatformActions
import kotlin.test.Test

/** The shared screens drawn by Compose on iOS, driven like the Android emulator test. System pickers are faked. */
@OptIn(ExperimentalTestApi::class)
class AppFlowTest {
    private class FakePlatform : PlatformActions {
        var picked = 0
        override suspend fun pickFiles(): List<NewAttachment> {
            picked++
            return listOf(NewAttachment("scan.pdf", "%PDF-1.4\nfake".encodeToByteArray()))
        }
        override suspend fun takePhoto(): NewAttachment? = null
        override fun openAttachment(filename: String, bytes: ByteArray) = Unit
        override suspend fun exportBackup(password: String): String? = null
        override suspend fun importBackup(password: String): String? = null
        override suspend fun importServerDatabase(): String? = null
        override val lockSupported = false
        override var lockEnabled = false
        override var language by mutableStateOf(AppLanguage.EN)
    }

    @Test
    fun mainFlow() = runComposeUiTest {
        val repository = testRepository()
        val platform = FakePlatform()
        val s = En
        val navigator = Navigator() // outside setContent, so a language change keeps the current screen
        setContent { App(repository, platform, stringsFor(platform.language, "en-AU"), navigator) }

        fun waitFor(text: String, substring: Boolean = false) =
            waitUntil("text '$text' shown", 10_000) { onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

        // Add a family member.
        onNodeWithContentDescription(s.settings).performClick()
        onNodeWithText(s.addMember).performClick()
        onNodeWithTag("memberName").performTextInput("Test Kid")
        onNodeWithText(s.saveMember).performClick()
        waitFor("Test Kid")
        onNodeWithContentDescription(s.back).performClick()

        // New record with temperature, a quick symptom and a (fake) picked document.
        onNodeWithText(s.newRecord, useUnmergedTree = true).performClick()
        waitFor("Test Kid", substring = true)
        onNodeWithText(s.symptomLabel("cough"), substring = true).performScrollTo().performClick()
        onNodeWithTag("temperature").performScrollTo().performTextInput("38.2 °C")
        onNodeWithText(s.pickFiles).performScrollTo().performClick()
        waitFor("scan.pdf", substring = true)
        onNodeWithText(s.save).performClick()
        waitFor(s.copyLast)
        onNodeWithText("38.2 °C", substring = true).assertExists()
        onNodeWithText("Cough", substring = true).assertExists()

        // Copy the last record.
        onNodeWithText(s.copyLast).performClick()
        waitFor(s.checkCopiedRecord)
        onNodeWithText(s.save).performClick()
        waitFor(s.copyLast)
        waitUntil("two records", 10_000) { onAllNodesWithText("38.2 °C", substring = true).fetchSemanticsNodes().size == 2 }
        onAllNodesWithText("38.2 °C", substring = true).assertCountEquals(2)

        // History and sleep report open.
        onNodeWithContentDescription(s.history).performClick()
        waitFor(s.calendar)
        onNodeWithContentDescription(s.back).performClick()
        onNodeWithContentDescription(s.sleepReport).performClick()
        waitFor(s.last30Days)
        onNodeWithContentDescription(s.back).performClick()

        // Languages: the Settings dropdown is covered by the Android emulator test; here the choice
        // is set directly and the screens must redraw in that language.
        onNodeWithContentDescription(s.settings).performClick()
        waitFor(s.membersCount(1))
        runOnIdle { platform.language = AppLanguage.ZH_HANS }
        waitFor(ZhHans.settings)
        onNodeWithText(ZhHans.membersCount(1)).assertExists()
        runOnIdle { platform.language = AppLanguage.ZH_HANT }
        waitFor(ZhHant.settings)
        onNodeWithText(ZhHant.transferEntry).performClick()
        waitFor(ZhHant.exportButton)
    }
}
