package com.dantelin.healthjournal.android

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dantelin.healthjournal.i18n.En
import com.dantelin.healthjournal.i18n.ZhHans
import com.dantelin.healthjournal.i18n.ZhHant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real app on the emulator (phone language English, no screen lock, so no app lock). */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()
    private val s = En

    private fun waitFor(text: String, substring: Boolean = false) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun mainFlow() {
        rule.shot("01-home-empty")

        // Add a family member.
        rule.onNodeWithContentDescription(s.settings).performClick()
        rule.onNodeWithText(s.addMember).performClick()
        rule.onNodeWithTag("memberName").performTextInput("Test Kid")
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()
        rule.shot("02-member-edit")
        rule.onNodeWithText(s.saveMember).performClick()
        waitFor("Test Kid")
        rule.shot("03-settings")
        rule.onNodeWithContentDescription(s.back).performClick()

        // New record with temperature and a quick symptom.
        rule.onNodeWithText(s.newRecord, useUnmergedTree = true).performClick()
        waitFor("Test Kid", substring = true)
        rule.onNodeWithTag("temperature").performTextInput("38.2 °C")
        Espresso.closeSoftKeyboard() // the keyboard moves the layout while it slides away
        rule.waitForIdle()
        val cough = rule.onNodeWithText(s.symptomLabel("cough"), substring = true)
        cough.performScrollTo()
        cough.performClick()
        rule.waitUntil(5_000) { runCatching { cough.assertIsSelected() }.isSuccess }
        rule.shot("04-edit-record")
        rule.onNodeWithText(s.save).performClick()
        waitFor(s.copyLast) // only on the home list
        rule.onNodeWithText("38.2 °C", substring = true).assertExists()
        rule.onNodeWithText("Cough", substring = true).assertExists()
        rule.shot("05-home-one-record")

        // Edit it.
        rule.onNodeWithText("38.2 °C", substring = true).performClick()
        waitFor(s.editRecord)
        rule.onNodeWithTag("notes").performScrollTo()
        rule.onNodeWithTag("notes").performTextInput("Drank water")
        Espresso.closeSoftKeyboard()
        rule.waitForIdle()
        rule.onNodeWithText(s.save).performClick()
        waitFor(s.copyLast)
        rule.onNodeWithText("Drank water", substring = true).assertExists()

        // Copy the last record.
        rule.onNodeWithText(s.copyLast).performClick()
        waitFor(s.checkCopiedRecord)
        rule.shot("06-copy-record")
        rule.onNodeWithText(s.save).performClick()
        waitFor(s.copyLast)
        rule.waitUntil(10_000) { rule.onAllNodesWithText("38.2 °C", substring = true).fetchSemanticsNodes().size == 2 }

        // History calendar and list.
        rule.onNodeWithContentDescription(s.history).performClick()
        waitFor(s.calendar)
        rule.shot("07-history-calendar")
        rule.onNodeWithText(s.listSearch).performClick()
        rule.shot("08-history-list")
        rule.onNodeWithContentDescription(s.back).performClick()

        // Sleep report.
        rule.onNodeWithContentDescription(s.sleepReport).performClick()
        waitFor(s.last30Days)
        rule.shot("09-sleep-report")
        rule.onNodeWithContentDescription(s.back).performClick()

        // Delete one record.
        rule.onAllNodesWithText("38.2 °C", substring = true)[0].performClick()
        waitFor(s.editRecord)
        rule.onNodeWithContentDescription(s.more).performClick()
        rule.onNodeWithText(s.deleteRecord).performClick()
        rule.onNodeWithText(s.delete).performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("38.2 °C", substring = true).fetchSemanticsNodes().size == 1 }
        rule.onAllNodesWithText("38.2 °C", substring = true).assertCountEquals(1)

        // Switch languages: Simplified, Traditional, back to English.
        rule.onNodeWithContentDescription(s.settings).performClick()
        rule.onNodeWithText(s.followSystem).performClick()
        rule.onNodeWithText("简体中文").performClick()
        waitFor(ZhHans.settings)
        rule.onNodeWithText(ZhHans.membersCount(1)).assertExists()
        rule.shot("10-settings-zh-hans")
        rule.onNodeWithText("简体中文").performClick()
        rule.onNodeWithText("繁體中文").performClick()
        waitFor(ZhHant.settings)
        rule.shot("11-settings-zh-hant")
        rule.onNodeWithContentDescription(ZhHant.back).performClick()
        waitFor(ZhHant.copyLast)
        rule.shot("12-home-zh-hant")
        rule.onNodeWithContentDescription(ZhHant.settings).performClick()
        rule.onNodeWithText("繁體中文").performClick()
        rule.onNodeWithText("English").performClick()
        waitFor(s.settings)

        // Transfer screen opens (file pickers are system screens and are tested separately).
        rule.onNodeWithText(s.transferEntry).performClick()
        waitFor(s.exportButton)
        rule.shot("13-transfer")
        rule.onNodeWithText(s.exportButton).performClick()
        waitFor(s.setBackupPassword)
        rule.shot("14-backup-password")
        rule.onNodeWithText(s.cancel).performClick()
    }
}
