package com.azangoo.adhan.data.updater

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.farsitel.bazaar.updater.BazaarUpdater
import com.farsitel.bazaar.updater.InstallDownloadedUpdateResult
import com.farsitel.bazaar.updater.NewVersionState
import com.farsitel.bazaar.updater.NewVersionStateResult
import com.farsitel.bazaar.updater.OnInstallDownloadedUpdateResult
import com.farsitel.bazaar.updater.OnNewVersionStateResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What the settings screen needs to know about a newer release, in one small enum.
 *
 * `UNAVAILABLE` means "we cannot tell", not "no update": Bazaar is missing or answered with an
 * error. The UI shows its own message for it instead of claiming the app is current.
 */
enum class AppUpdate { NONE, AVAILABLE, DOWNLOADED, UNAVAILABLE }

/**
 * Thin wrapper over Bazaar's updater, so the UI never touches vendor types.
 *
 * The vendor sample does not match the shipped 1.2.0 jar, and the SDK answers off the main
 * thread or synchronously on failure, so every call is guarded and every result is posted.
 */
object AppUpdateChecker {

    private const val BAZAAR_PACKAGE = "com.farsitel.bazaar"

    /** 1.2.0 has no timeout of its own; anything slower than this is treated as no answer. */
    private const val ANSWER_TIMEOUT_MS = 8_000L

    private val main = Handler(Looper.getMainLooper())

    /** True only when Bazaar is installed; the SDK does nothing without it, so the row is hidden. */
    fun isSupported(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(BAZAAR_PACKAGE, 0)
        true
    }.getOrDefault(false)

    /**
     * Asks Bazaar what it knows about our latest release: one answer, on the main thread.
     *
     * Only a call that threw before any answer posts `UNAVAILABLE` from here — a single guard
     * keeps a failed call from reporting twice. A service that never binds produces no callback
     * at all, so the watchdog answers for it.
     */
    fun check(context: Context, onResult: (AppUpdate) -> Unit) {
        // The SDK's service connection keeps this Context for as long as the bind hangs, so an
        // Activity here would outlive its screen.
        val appContext = context.applicationContext
        if (!isSupported(appContext)) {
            main.post { onResult(AppUpdate.UNAVAILABLE) }
            return
        }
        val answered = AtomicBoolean(false)
        var watchdog: Runnable? = null
        fun answer(value: AppUpdate) {
            if (!answered.compareAndSet(false, true)) return
            watchdog?.let { main.removeCallbacks(it) }
            main.post { onResult(value) }
        }
        // The watchdog asks through the same `answer`, so the guard stays the only decider.
        val pending = Runnable { answer(AppUpdate.UNAVAILABLE) }
        watchdog = pending
        // Posted before the handoff, so an SDK that answers synchronously still cancels it.
        main.postDelayed(pending, ANSWER_TIMEOUT_MS)
        val handedOff = runCatching {
            BazaarUpdater.getNewVersionState(
                appContext,
                object : OnNewVersionStateResult {
                    override fun onResult(result: NewVersionStateResult) {
                        // The jar declares these as functions, not Kotlin properties: `getState()`
                        // and `isSuccess()`. An error result already reports UNKNOWN.
                        answer(
                            when (result.getState()) {
                                NewVersionState.NEW_VERSION_AVAILABLE -> AppUpdate.AVAILABLE
                                NewVersionState.NEW_VERSION_DOWNLOADED -> AppUpdate.DOWNLOADED
                                NewVersionState.NO_NEW_VERSION -> AppUpdate.NONE
                                else -> AppUpdate.UNAVAILABLE
                            }
                        )
                    }
                }
            )
        }.isSuccess
        if (!handedOff) answer(AppUpdate.UNAVAILABLE)
    }

    /**
     * Hands the whole download-and-install flow to Bazaar's own screen.
     *
     * False means the intent never left the app (no Bazaar, store build too old), so the caller
     * reports a failure instead of leaving a dead tap.
     */
    fun startUpdate(context: Context): Boolean = runCatching {
        // The store-installed branch launches Bazaar's own Activity, which tolerates an application
        // Context. Its bazaar-missing branch would throw without a NEW_TASK flag on an app Context,
        // which runCatching turns into `false` - the same answer the caller already handles.
        BazaarUpdater.updateApplication(context.applicationContext)
    }.isSuccess

    /**
     * Finishes an update Bazaar already downloaded, without downloading it again.
     *
     * The SDK's install connection reports only from the service callbacks, so a Bazaar that binds
     * and then stays silent would leave the user with a closed dialog and no word back. The same
     * watchdog `check()` uses answers `false` for that case.
     */
    fun installDownloaded(context: Context, onResult: (Boolean) -> Unit) {
        val answered = AtomicBoolean(false)
        var watchdog: Runnable? = null
        fun answer(value: Boolean) {
            if (!answered.compareAndSet(false, true)) return
            watchdog?.let { main.removeCallbacks(it) }
            main.post { onResult(value) }
        }
        val pending = Runnable { answer(false) }
        watchdog = pending
        main.postDelayed(pending, ANSWER_TIMEOUT_MS)
        val handedOff = runCatching {
            BazaarUpdater.installDownloadedUpdate(
                context.applicationContext,
                object : OnInstallDownloadedUpdateResult {
                    override fun onResult(result: InstallDownloadedUpdateResult) {
                        answer(result.isSuccess())
                    }
                }
            )
        }.isSuccess
        if (!handedOff) answer(false)
    }
}
