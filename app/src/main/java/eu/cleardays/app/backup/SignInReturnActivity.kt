package eu.cleardays.app.backup

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import eu.cleardays.app.App
import eu.cleardays.app.MainActivity
import kotlinx.coroutines.launch

/** Where the browser goes after the sign-in with Koofr or Dropbox. Shows nothing itself and leads back into the app. */
class SignInReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        val answer = intent.data
        // Any app can open this one, also with an address that has no such parts.
        if (answer != null && answer.isHierarchical) {
            app.scope.launch {
                app.cloud.finish(answer.getQueryParameter("state"), answer.getQueryParameter("code"), answer.getQueryParameter("error"))
            }
        }
        // To the screen from which the user went to the browser.
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
