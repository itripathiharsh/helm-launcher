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
import com.helm.launcher.system.AppsRepo
import com.helm.launcher.system.Controls
import com.helm.launcher.system.DriveRepo
import com.helm.launcher.system.MediaRepo
import com.helm.launcher.system.NextTurn
import com.helm.launcher.system.WeatherRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Everything long-lived, built once. Small enough that a dependency-injection library would only slow the start. */
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = ConfigStore(context, scope)
    val drive = DriveRepo(context, scope)
    val media = MediaRepo(context, scope)
    val apps = AppsRepo(context, scope)
    val weather = WeatherRepo(context)
    val controls = Controls(context)
    val nextTurn = MutableStateFlow<NextTurn?>(null)
    val widgetManager: AppWidgetManager? = runCatching { AppWidgetManager.getInstance(context) }.getOrNull()
    val widgetHost = AppWidgetHost(context, 1)
    /** Set once per process so "start with the car" apps open once per boot, not on every Home press. */
    var autoStarted = false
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
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) graph.apps.trim()
    }
}

val Context.graph: AppGraph get() = (applicationContext as HelmApp).graph

/** Keeps the trip counting while another app is in front. Off unless the user turns it on. */
class TripService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Trip recording", NotificationManager.IMPORTANCE_LOW))
        }
        val note: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_helm).setContentTitle("Recording your trip").setOngoing(true).setSilent(true).build()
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
