package com.dantelin.healthjournal.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.services.storage.TestStorage

/**
 * Saves a PNG that Gradle copies off the emulator (connected_android_test_additional_output).
 * With a dialog open there are two roots; the topmost one (the dialog) is captured.
 */
fun ComposeTestRule.shot(name: String) {
    waitForIdle()
    val roots = onAllNodes(isRoot())
    val top = roots.fetchSemanticsNodes().size - 1
    val bitmap = roots[top].captureToImage().asAndroidBitmap()
    TestStorage().openOutputFile("$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
