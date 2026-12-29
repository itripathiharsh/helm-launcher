package com.helm.launcher

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.data.Words
import com.helm.launcher.map.Navigator
import com.helm.launcher.map.OfflineMap
import com.helm.launcher.map.OnlineTiles
import com.helm.launcher.map.TileStore
import com.helm.launcher.map.Trek
import com.helm.launcher.map.Voice
import com.helm.launcher.system.AppsRepo
import com.helm.launcher.system.CarLink
import com.helm.launcher.system.Health
import com.helm.launcher.system.Readout
import com.helm.launcher.system.ReadoutLink
import com.helm.launcher.system.Sister
import com.helm.launcher.system.CoPilot
import com.helm.launcher.system.Comms
import com.helm.launcher.system.Controls
import com.helm.launcher.system.DriveRepo
import com.helm.launcher.system.MediaRepo
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.OutsideNav
import com.helm.launcher.system.Plays
import com.helm.launcher.system.Roads
import com.helm.launcher.system.TripLog
import com.helm.launcher.system.Updates
import com.helm.launcher.system.WeatherRepo
import com.helm.launcher.talk.Mic
import com.helm.launcher.talk.WakePack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Everything long-lived, built once. Small enough that a dependency-injection library would only slow the start. */
class AppGraph(val app: Context) {
    private val context get() = app
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = ConfigStore(context, scope)
    val drive = DriveRepo(context, scope)
    val plays = Plays(context, scope, store.config.value.driver)
    val media = MediaRepo(context, scope, plays) { store.config.value.musicApp }
    val apps = AppsRepo(context, scope)
    val weather = WeatherRepo(context)
    val controls = Controls(context)
    val nextTurn = MutableStateFlow<NextTurn?>(null)
    val comms = Comms(context)
    val voice = Voice(context)
    private val online = OnlineTiles(context) { store.config.value.mapOnline }
    val tiles = TileStore(context, scope, online)
    val offline = OfflineMap(scope, online)
    val updates = Updates(context, scope) { store.config.value.updateNews }
    val nav = Navigator(scope, drive.state, store.config, voice)
    val outside = OutsideNav(context, scope, apps, nextTurn)
    val trips = TripLog(context, scope, drive, store)
    val mic = Mic()
    val wakePack = WakePack(context, scope)
    val roads = Roads(context, scope, store.config)
    val sister = ReadoutLink(context, scope, apps.apps, drive.awake)
    val car = CarLink(context, scope, store.config, drive.awake, sister.sister).also { c -> apps.opening = { if (it == Readout.PKG) c.lent.value = true } }
    val readout = Readout(context, scope, apps)
    /** The car's values, from CarReadout when it has them and from Dashscape's own adapter otherwise. */
    val health = combine(sister.sister, sister.health, car.health) { s, theirs, own -> if (s == Sister.Ready) theirs else own }.stateIn(scope, SharingStarted.Eagerly, Health())
    val pilot = CoPilot(context, scope, drive, store, voice, controls, comms, roads, health)
    val bubble = Bubble(context, scope, { store.config.value.backButton }) { media.coming.value != null || outside.coming.value != null }
    val widgetManager: AppWidgetManager? = runCatching { AppWidgetManager.getInstance(context) }.getOrNull()
    val widgetHost = AppWidgetHost(context, 1)
    /** Set once per process so "start with the car" apps open once per boot, not on every Home press. */
    var autoStarted = false

    init {
        // Before the first screen is drawn, so it never flashes up in the other language.
        Words.use(store.config.value.language)
        scope.launch { store.config.map { it.language }.distinctUntilChanged().collect(Words::use) }
        scope.launch { store.config.map { it.driver }.distinctUntilChanged().collect { plays.use(it); media.refresh() } }
    }
}

class HelmApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.apps.start()
        graph.controls.start()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) { graph.apps.trim(); graph.tiles.trim() }
    }
}

val Context.graph: AppGraph get() = (applicationContext as HelmApp).graph

/** Keeps the trip counting while another app is in front. Off unless the user turns it on. */
class TripService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, Words.tr("Trip recording"), NotificationManager.IMPORTANCE_LOW))
        }
        val note: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_helm).setContentTitle(if (graph.nav.trek.value is Trek.Going) Words.tr("Guiding you") else Words.tr("Recording your trip")).setContentIntent(MainActivity.opener(this)).setOngoing(true).setSilent(true).build()
        val started = runCatching {
            ServiceCompat.startForeground(this, 1, note, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }.isSuccess
        if (started) graph.drive.acquire(HOLDER) else stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        graph.drive.release(HOLDER)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "trip"
        private const val HOLDER = "trip"
        fun sync(context: Context, wanted: Boolean) {
            val i = Intent(context, TripService::class.java)
            if (wanted && context.graph.drive.hasPermission()) runCatching { ContextCompat.startForegroundService(context, i) }
            else context.stopService(i)
        }
    }
}
