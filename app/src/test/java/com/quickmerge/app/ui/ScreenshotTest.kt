package com.quickmerge.app.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import android.graphics.Canvas
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.quickmerge.app.QuickMergeApp
import com.quickmerge.app.data.Account
import com.quickmerge.app.data.RepoRef
import com.quickmerge.app.data.ServerType
import com.quickmerge.app.data.Session
import com.quickmerge.app.security.LockAvailability
import com.quickmerge.app.ui.create.CreatePrScreen
import com.quickmerge.app.ui.home.HomeShell
import com.quickmerge.app.ui.lock.LockScreen
import com.quickmerge.app.ui.login.LoginScreen
import com.quickmerge.app.ui.pr.PrDetailScreen
import com.quickmerge.app.ui.theme.QuickMergeTheme
import com.quickmerge.app.ui.vpn.NetworkScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<QuickMergeApp>()
    private val fake = FakeApi()

    @Before
    fun attachFakeSession() {
        val account = Account(ServerType.DATA_CENTER, "https://bitbucket.sirket.com", "deniz", "x", "")
        app.container.session.attach(Session(account, fake, fake.me))
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            QuickMergeTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
        Thread.sleep(300)
        compose.waitForIdle()
        save(name)
    }

    private fun save(name: String) {
        var bitmap: Bitmap? = null
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val image = bitmap!!
        val dir = File(System.getProperty("user.dir"), "../docs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun lock() = shot("01-lock") { LockScreen(LockAvailability.NOT_ENROLLED, null) {} }

    @Test
    fun login() = shot("02-login") { LoginScreen(app.container.session) {} }

    @Test
    fun inbox() = shot("03-inbox") { HomeShell({}, {}, {}) }

    @Test
    fun inboxDark() = shot("04-inbox-dark", dark = true) { HomeShell({}, {}, {}) }

    @Test
    fun prOverview() = shot("05-pr-overview") { PrDetailScreen(RepoRef("MOB", "android-app"), 412, {}, {}) }

    @Test
    fun prFiles() {
        shot("tmp") { PrDetailScreen(RepoRef("MOB", "android-app"), 412, {}, {}) }
        compose.onNodeWithText("Dosyalar", substring = true).performClick()
        compose.waitForIdle()
        Thread.sleep(300)
        compose.waitForIdle()
        save("06-pr-files")
        File(System.getProperty("user.dir"), "../docs/screenshots/tmp.png").delete()
    }

    @Test
    fun prActivity() {
        shot("tmp2") { PrDetailScreen(RepoRef("MOB", "android-app"), 412, {}, {}) }
        compose.onNodeWithText("Aktivite", substring = true).performClick()
        compose.waitForIdle()
        save("07-pr-activity")
        File(System.getProperty("user.dir"), "../docs/screenshots/tmp2.png").delete()
    }

    @Test
    fun createPr() = shot("08-create-pr") { CreatePrScreen(RepoRef("MOB", "android-app", "android-app"), {}, {}) }

    @Test
    fun network() = shot("09-network") { NetworkScreen() }
}
