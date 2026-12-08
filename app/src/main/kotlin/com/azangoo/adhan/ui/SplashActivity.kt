package com.azangoo.adhan.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.data.OnboardingGate
import com.azangoo.adhan.data.SettingsStore

/**
 * The first screen of a cold start: system splash, then the artwork, then a fade into the app.
 *
 * Plain Activity is deliberate. The pre-31 parent of the splash theme is not an AppCompat theme,
 * and AppCompatActivity would throw on it; the splash owns nothing that needs AppCompat anyway.
 * Handing the system splash over to the layout means the artwork is already drawn when the icon
 * animates out, so there is no flash of background colour between the two.
 *
 * The splash doubles as the one-shot welcome splash the wizard launches on a fresh install
 * ([Intents.EXTRA_WELCOME]): it shows a welcome line over the same artwork for a little longer,
 * then continues to the main screen. A normal cold start instead routes through the onboarding gate
 * so a not-yet-onboarded fresh install opens the wizard rather than the main screen.
 */
class SplashActivity : android.app.Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val transition = Runnable { continueFromSplash() }
    private var baseProgressMargin = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate: it swaps the launching theme for the content theme.
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Returning to a task that already runs must not replay the splash over it.
        if (!isTaskRoot && intent?.action == Intent.ACTION_MAIN &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true
        ) {
            finish()
            return
        }

        setContentView(R.layout.activity_splash)

        // The artwork runs under the bars; without androidx.activity this is the way to opt in.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val root = findViewById<ViewGroup>(R.id.splash_root)
        val progress = findViewById<ProgressBar>(R.id.splash_progress)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            // The layout's own 40dp stays the floor and the navigation-bar inset goes on top of it.
            // Read once: repeated dispatches would otherwise add the inset again and again.
            if (baseProgressMargin < 0) {
                baseProgressMargin = (progress.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
            }
            val barInset = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            (progress.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin =
                baseProgressMargin + barInset
            progress.requestLayout()
            insets
        }

        val welcome = intent?.getBooleanExtra(Intents.EXTRA_WELCOME, false) ?: false
        if (welcome) {
            findViewById<TextView>(R.id.splash_welcome).apply {
                text = getString(
                    R.string.onboarding_welcome_greeting,
                    getString(R.string.onboarding_welcome_title),
                    getString(R.string.onboarding_welcome_message)
                )
                visibility = android.view.View.VISIBLE
            }
        }
        handler.postDelayed(transition, if (welcome) WELCOME_MILLIS else SPLASH_MILLIS)
    }

    @Suppress("DEPRECATION")
    private fun continueFromSplash() {
        if (intent?.getBooleanExtra(Intents.EXTRA_WELCOME, false) == true) {
            // Back must never return to the welcome splash.
            startActivity(Intents.main(this))
        } else {
            val settings = SettingsStore.get(this)
            when (OnboardingGate.route(
                settings.onboardingVersion,
                settings.freshInstallConfirmed,
                settings.hasCoordinates
            )) {
                OnboardingGate.Route.WIZARD -> startActivity(Intents.onboarding(this))
                OnboardingGate.Route.MAIN -> startActivity(Intents.main(this))
            }
        }
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        // A callback outliving the screen would open the app behind the user's back.
        handler.removeCallbacks(transition)
        super.onDestroy()
    }

    private companion object {
        const val SPLASH_MILLIS = 1_200L
        const val WELCOME_MILLIS = 1_800L
    }
}
