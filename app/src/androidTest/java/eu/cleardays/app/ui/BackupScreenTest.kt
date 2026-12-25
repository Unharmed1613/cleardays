package eu.cleardays.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleardays.app.R
import eu.cleardays.app.backup.CloudService
import eu.cleardays.app.backup.HttpReply
import eu.cleardays.app.core.EventDate
import eu.cleardays.app.core.EventType
import eu.cleardays.app.ui.backup.BackupViewModel
import eu.cleardays.app.ui.theme.ClearDaysTheme
import android.net.Uri
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fixture = Fixture()
    private val file = File(fixture.context.cacheDir, "backup-screen-test.zip")

    @After
    fun tearDown() {
        fixture.close()
        file.delete()
    }

    private fun open() {
        compose.setContent { ClearDaysTheme { AppNavigation(null, {}, fixture) } }
        compose.waitFor(fixture.text(R.string.app_name))
        compose.onNodeWithContentDescription(fixture.text(R.string.more_options)).performClick()
        compose.onNodeWithText(fixture.text(R.string.settings)).performClick()
        compose.waitFor(fixture.text(R.string.backup_hint))
        compose.onNodeWithText(fixture.text(R.string.backup)).performClick()
        compose.waitFor(fixture.text(R.string.save_file))
    }

    private fun model() = fixture.run { BackupViewModel(backups, cloud, settings, undo, context.contentResolver, scope) }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test
    fun googleBackupIsOffUntilSwitchedOn() {
        open()
        val switch = compose.onNode(isToggleable())
        switch.assertIsOff().performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { fixture.settings.googleBackup.first() } }
        switch.assertIsOn()
    }

    @Test
    fun aFileGoesOutAndComesBack() {
        fixture.addExamples()
        val model = model()
        onMain { model.export(Uri.fromFile(file)) }
        compose.waitUntil(5_000) { model.message == R.string.file_saved }
        onMain { model.open(Uri.fromFile(file)) }
        compose.waitUntil(5_000) { model.incoming?.events?.size == 4 }

        file.writeText("no backup")
        onMain { model.open(Uri.fromFile(file)) }
        compose.waitUntil(5_000) { model.message == R.string.not_a_backup }
        onMain { model.open(Uri.fromFile(File("/nowhere"))) }
        compose.waitUntil(5_000) { model.message == R.string.file_not_read }
    }

    @Test
    fun connectedItShowsTheAccountAndDisconnects() {
        fixture.add(EventType.COUNTDOWN, "Heiligabend", EventDate(24, 12, 2026))
        fixture.service = eu.cleardays.app.backup.Http {
            HttpReply(200, """{"access_token":"a","refresh_token":"r","email":"a@example.com","entries":[]}""".toByteArray())
        }
        runBlocking {
            val url = fixture.cloud.begin(CloudService.DROPBOX)!!
            fixture.cloud.finish(Uri.parse(url).getQueryParameter("state"), "code")
        }
        open()
        compose.waitFor("a@example.com")
        compose.onNodeWithText(fixture.text(R.string.disconnect)).performScrollTo().performClick()
        compose.waitFor(fixture.text(R.string.disconnect_text))
        compose.onAllNodes(hasText(fixture.text(R.string.disconnect)))[1].performClick()
        compose.waitFor(fixture.text(R.string.connect))
    }

    @Test
    fun withoutANetworkTheChoiceSaysSo() {
        runBlocking {
            val url = fixture.cloud.begin(CloudService.DROPBOX)!!
            fixture.cloud.finish(Uri.parse(url).getQueryParameter("state"), "code")
        }
        open()
        compose.waitFor(fixture.text(R.string.connect_failed))
        assertEquals(null, runBlocking { fixture.cloud.state.first().connection })
        assertTrue(CloudService.DROPBOX in fixture.cloud.offered)
    }
}
