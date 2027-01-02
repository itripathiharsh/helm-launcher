package com.helm.launcher.system

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.helm.launcher.Curtain
import com.helm.launcher.Handover
import com.helm.launcher.MainActivity
import com.helm.launcher.data.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lets Google Maps, Waze or another app do the guiding while Dashscape stays on screen. The app is opened for a moment,
 * because none of them can be started any other way, and Dashscape comes back as soon as its first turn arrives.
 */
class OutsideNav(private val context: Context, private val scope: CoroutineScope, private val apps: AppsRepo, private val turn: StateFlow<NextTurn?>) {
    private val _coming = MutableStateFlow<Place?>(null)
    /** Where the driver asked to go, until the other app has taken over. */
    val coming: StateFlow<Place?> = _coming.asStateFlow()

    /** The place the other app was last sent to, for messages such as "I'll reach home at 10:54". */
    var dest: Place? = null
        private set
    private var job: Job? = null

    init { scope.launch { turn.collect { if (it == null && _coming.value == null) dest = null } } }

    /** Opens the app and leaves it in front. */
    fun open(place: Place, navApp: String?) { dest = place; Navigate.to(apps, place, navApp) }

    fun start(place: Place, navApp: String, curtain: Curtain?) {
        val before = job
        job = scope.launch {
            before?.cancelAndJoin()
            _coming.value = place
            dest = place
            try { lead(place, navApp, curtain) }
            finally { withContext(NonCancellable) { curtain?.open() }; _coming.value = null }
        }
    }

    private suspend fun lead(place: Place, navApp: String, curtain: Curtain?) {
        val old = turn.value
        val covered = curtain?.close() == true
        if (Navigate.asks(place, navApp).none { Handover.to(context, it) }) { Navigate.to(apps, place, navApp); return }
        // Uncovered, Dashscape may only return by itself within ten seconds of the driver's tap.
        val here = arrives(navApp, old, if (covered) 9_000 else 7_500)
        runCatching {
            context.startActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.RETURN).addFlags(
                // The last one keeps the other app from shrinking into a floating window over Dashscape.
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION,
            ))
        }
        if (here) return
        // The note that the route is starting stays up until it has, or until the other app is opened.
        curtain?.open()
        // Some apps only announce their turns once they are in the background. If still nothing comes, they are asking the driver something.
        if (arrives(navApp, old, 7_000)) return
        apps.toast("${apps.apps.value.firstOrNull { it.pkg == navApp }?.label ?: "The navigation app"} needs a look before it can start")
        // Asked again, not just opened: that would land on its start page with the trip forgotten.
        Navigate.to(apps, place, navApp)
    }

    private suspend fun arrives(pkg: String, old: NextTurn?, limit: Long): Boolean {
        val from = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - from < limit) {
            delay(150)
            val n = turn.value ?: continue
            // While a trip is already running, its turns keep coming until the new one is worked out.
            if (n.pkg == pkg && n !== old && SystemClock.elapsedRealtime() - from > if (old == null) 1_200 else 4_500) return true
        }
        return false
    }
}
