package com.meowgi.launcher710.ui

import android.content.Context
import android.os.Looper
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.descendants
import androidx.test.core.app.ApplicationProvider
import com.meowgi.launcher710.LauncherActivity
import com.meowgi.launcher710.R
import com.meowgi.launcher710.ui.search.SearchOverlay
import com.meowgi.launcher710.ui.settings.SettingsActivity
import com.meowgi.launcher710.ui.settings.SettingsScreen
import com.meowgi.launcher710.util.LauncherPrefs
import com.meowgi.launcher710.util.PrintqFailure
import com.meowgi.launcher710.util.PrintqOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrintqUiTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = LauncherPrefs(context)
    private val main = shadowOf(Looper.getMainLooper())

    private fun awaitToast(message: String) {
        repeat(200) {
            main.idle()
            if (ShadowToast.getTextOfLatestToast() == message) return
            Thread.sleep(10)
        }
        assertEquals(message, ShadowToast.getTextOfLatestToast())
    }

    private fun openPrinter(activity: SettingsActivity): AlertDialog {
        val title = activity.container.descendants.filterIsInstance<TextView>().single { it.text == "Notes go to" }
        generateSequence<View>(title) { it.parent as? View }.first { it.isClickable }.performClick()
        val list = (ShadowDialog.getLatestDialog() as AlertDialog).listView
        assertEquals(listOf("Google Keep (com.google.android.keep)", "Share sheet (ask each time)",
            "WhatsApp phone number", "Print (printq)"), (0 until list.count).map { list.getItemAtPosition(it) })
        list.performItemClick(list.adapter.getView(3, null, list), 3, list.getItemIdAtPosition(3))
        return ShadowDialog.getLatestDialog() as AlertDialog
    }

    private fun fields(dialog: AlertDialog) = (dialog.window!!.decorView as ViewGroup)
        .descendants.filterIsInstance<EditText>().toList()

    @Test
    fun testPrintAndCancelLeaveWhatsAppSelectedUntilSave() {
        prefs.notesDestinationPhone = "+12345"
        prefs.printqPrinter = "desk"
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        activity.showScreen(SettingsScreen.SEARCH)
        val dialog = openPrinter(activity)
        val (server, token, printer) = fields(dialog)
        assertEquals("https://print.meowgi.dev", server.text.toString())
        assertTrue(token.transformationMethod is PasswordTransformationMethod)
        assertTrue(token.text.isEmpty())
        assertEquals("desk", printer.text.toString())
        printer.setText("new printer")
        val test = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
        test.performClick()
        awaitToast("Set the printer token in Settings")
        assertTrue(test.isEnabled)
        assertTrue(dialog.isShowing)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        main.idle()
        assertEquals("+12345", prefs.notesDestinationPhone)
        assertNull(prefs.notesDestinationApp)
        assertEquals("desk", prefs.printqPrinter)
        assertNull(prefs.printqPendingKey)

        val saveDialog = openPrinter(activity)
        val (url, _, name) = fields(saveDialog)
        url.setText("   ")
        name.setText("  receipt  ")
        saveDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals("https://print.meowgi.dev", prefs.printqServerUrl)
        assertEquals("receipt", prefs.printqPrinter)
        assertEquals("printq", prefs.notesDestinationApp)
        assertNull(prefs.notesDestinationPhone)
        assertTrue(activity.container.descendants.filterIsInstance<TextView>().any { it.text == "Print (printq)" })
    }

    @Test
    fun repeatedEnterWaitsForFailureThenRetriesTheWholeNoteAndDismissesOnSuccess() {
        prefs.notesDestinationApp = "printq"
        prefs.searchWebSuggestions = true
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        val overlay = activity.findViewById<SearchOverlay>(R.id.searchOverlay)
        val input = activity.findViewById<EditText>(R.id.searchInputInBar)
        val suggestions = CopyOnWriteArrayList<String>()
        overlay.webSuggestions.fetcher = { suggestions.add(it); emptyList() }
        val requests = CopyOnWriteArrayList<String>()
        val release = CountDownLatch(1)
        overlay.printqSender = { text ->
            assertFalse(Looper.myLooper() == Looper.getMainLooper())
            requests.add(text)
            if (requests.size == 1) {
                release.await(5, TimeUnit.SECONDS)
                PrintqOutcome.Failed(PrintqFailure.NO_NETWORK)
            } else PrintqOutcome.Printed("j1", "uncertain")
        }
        overlay.show()
        val tail = "x".repeat(120)
        val query = "note line1 / line2↵$tail"
        input.setText(query)
        assertTrue(overlay.descendants.filterIsInstance<TextView>().any { it.text == "📝 Note → Printer" })
        input.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        input.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        release.countDown()
        awaitToast("No network")
        val text = "line1\nline2\n$tail"
        assertEquals(listOf(text), requests)
        assertEquals(View.VISIBLE, overlay.visibility)
        assertEquals(query, input.text.toString())
        input.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        awaitToast("Sent to printer, check the paper")
        assertEquals(listOf(text, text), requests)
        assertEquals(View.GONE, overlay.visibility)
        assertTrue(suggestions.none { it.isNotEmpty() })
    }
}
