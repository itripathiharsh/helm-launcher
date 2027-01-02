package com.helm.launcher

import com.helm.launcher.data.Words
import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.map.Trek
import com.helm.launcher.system.HelmListener
import com.helm.launcher.system.HomeRole
import com.helm.launcher.system.Links
import com.helm.launcher.system.Song
import com.helm.launcher.system.fitWithin
import com.helm.launcher.talk.WakeService
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.HelmRoot
import com.helm.launcher.ui.Host
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity(), Host {
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Remembered, because a voice button may be what starts Dashscape. */
    private val talkPressed = MutableSharedFlow<Unit>(replay = 1)
    private val g get() = graph

    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Asked here, while setting up, so the question never covers the map as a drive starts.
        if (result.values.any { it }) { askNotifications(); g.drive.acquire(UI); TripService.sync(this, g.store.config.value.backgroundTrip || g.nav.trek.value is Trek.Going) }
        else if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) g.apps.details(packageName)
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(::saveWallpaper) }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(::writeBackup) }
    private val openFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(::readBackup) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { com.helm.launcher.ui.WithWelcome(g) { HelmRoot(g, this, homePressed, talkPressed) } }
        // A call and a drive come before any opening.
        lifecycleScope.launch { combine(g.comms.call, g.drive.state) { c, d -> c != null || (d.speedMps ?: 0f) > 2f }.distinctUntilChanged().collect { if (it) g.welcome.over() } }
        lifecycleScope.launch { talkPressed.collect { g.welcome.over() } }
        if (savedInstanceState == null) asked(intent)
        lifecycleScope.launch { g.store.config.map { it.hideSystemBars }.distinctUntilChanged().collect(::showBars) }
        // A drive that has begun is counted to its end, or the parking spot would be wrong whenever another app is in front.
        lifecycleScope.launch { combine(g.store.config, g.nav.trek, g.trips.driving) { c, t, d -> c.backgroundTrip || t is Trek.Going || !BuildConfig.PLAY && d != null && (c.autoPark || c.keepTrips) }.distinctUntilChanged().collect { on -> if (on && (g.drive.state.value.speedMps ?: 0f) < 1f && g.nav.trek.value !is Trek.Going) askNotifications(); TripService.sync(this@MainActivity, on) } }
        // Android only lets the microphone be switched on while Dashscape is on the screen. After that it may stay on.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { combine(g.store.config, g.wakePack.state) { c, x -> c.wake && x.ready }.distinctUntilChanged().collect { WakeService.sync(this@MainActivity) } } }
        startCarApps()
    }

    override fun onUserInteraction() { com.helm.launcher.ui.LastTouch.at = android.os.SystemClock.uptimeMillis() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!asked(intent) && isHome(intent)) homePressed.tryEmit(Unit)
    }

    /** Started for a job of its own, so nothing should stand in its way. */
    private fun wanted(i: Intent?) = i?.action in setOf(Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST, Intent.ACTION_SEND, "android.speech.action.VOICE_SEARCH_HANDS_FREE")

    /** A voice button, or something shared with Dashscape. */
    private fun asked(i: Intent?): Boolean {
        when (i?.action) {
            Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST, "android.speech.action.VOICE_SEARCH_HANDS_FREE" -> talkPressed.tryEmit(Unit)
            Intent.ACTION_SEND -> pin(i.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
            else -> return false
        }
        return true
    }

    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        if (code != KeyEvent.KEYCODE_VOICE_ASSIST && code != KeyEvent.KEYCODE_ASSIST) return super.onKeyDown(code, event)
        if (event.repeatCount == 0) talkPressed.tryEmit(Unit)
        return true
    }

    private fun pin(text: String) {
        val uri = Links.read(text) ?: return g.apps.toast("Dashscape can only pin songs, albums and playlists from Spotify")
        g.scope.launch {
            val kind = uri.split(':')[1].replaceFirstChar(Char::uppercase)
            val (name, art) = Links.look(uri) ?: return@launch g.apps.toast("Couldn't look that up. Check your internet connection.")
            g.plays.pin(Song("com.spotify.music", name, if (kind == "Track") "" else kind, uri), true, art)
            g.apps.toast("$name is pinned. You'll find it under Music.")
        }
    }

    override fun onStart() {
        g.away = false
        super.onStart()
        val c = g.store.config.value
        g.welcome.arrive(c.welcome && c.motion != com.helm.launcher.data.Motion.Off && !wanted(intent) && g.comms.call.value == null && (g.drive.state.value.speedMps ?: 0f) < 2f)
        g.bubble.hide()
        g.car.lent.value = false
        g.drive.acquire(UI)
        g.media.refresh()
        g.controls.refresh()
        g.sound.check()
        g.updates.tick()
        runCatching { g.widgetHost.startListening() }
    }

    override fun onStop() {
        g.away = true
        g.store.flush()
        g.welcome.leave()
        g.drive.release(UI)
        runCatching { g.widgetHost.stopListening() }
        if (!isFinishing) g.bubble.show()
        super.onStop()
        stayInFront()
    }

    private var stayed = 0

    /**
     * Turning the key on, many units open the radio or whatever was on last over their home screen. Nobody asked for that, so Dashscape comes
     * back, for the first seconds only and never once the driver has touched it or for a call.
     */
    private fun stayInFront() {
        val on = g.welcome.keyOn
        if (on < 0 || !HomeRole.isDefault(this) || isFinishing) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - on > KEY_ON) return
        if (now - on < 1_000) stayed = 0
        if (stayed >= 3 || com.helm.launcher.ui.LastTouch.at > 0 && android.os.SystemClock.uptimeMillis() - com.helm.launcher.ui.LastTouch.at < now - on) return
        if (g.openingApps || g.comms.call.value != null || !(getSystemService(POWER_SERVICE) as android.os.PowerManager).isInteractive) return
        stayed++
        g.scope.launch { delay(400); if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) front(this@MainActivity) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) showBars(g.store.config.value.hideSystemBars)
    }

    private fun showBars(hide: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }

    /** Runs once per boot. Each app gets a moment to start before Dashscape comes back to the front. */
    private fun startCarApps() {
        if (g.autoStarted) return
        g.autoStarted = true
        val boot = runCatching { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
        val prefs = getSharedPreferences("boot", MODE_PRIVATE)
        if (boot != -1 && prefs.getInt("count", -2) == boot) return
        prefs.edit { putInt("count", boot) }
        // Another Dashscape next to this one would only cover it.
        val wanted = g.store.config.value.autoStart.filterNot { it.substringBefore('/') in DASHSCAPES }
        if (wanted.isEmpty()) return
        g.scope.launch {
            delay(2500)
            // Whatever covered the opening for a moment, it is shown to its end first.
            do { g.welcome.on.first { !it }; delay(1500) } while (g.welcome.on.value)
            g.openingApps = true
            try { for (key in wanted) if (g.apps.launch(key)) delay(3000); front(this@MainActivity); delay(1000) } finally { g.openingApps = false }
        }
    }

    // --- Host ---

    override fun access(): Access {
        val lowRam = (getSystemService(ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        return Access(
            home = HomeRole.isDefault(this), location = g.drive.hasPermission(), media = g.media.hasAccess(),
            brightness = g.controls.canSetSystemBrightness(), onTop = curtain.allowed(), mic = granted(Manifest.permission.RECORD_AUDIO), mediaBlocked = BuildConfig.LIGHT || lowRam && Build.VERSION.SDK_INT in 27..29, feels = g.pilot.canFeel,
        )
    }

    override val curtain by lazy { Curtain(this) }
    override val frames by lazy { com.helm.launcher.system.Frames(window) }

    override fun requestOnTop() {
        if (!g.apps.start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))) g.apps.toast("This unit doesn't offer that setting")
    }

    override fun onDestroy() {
        curtain.remove()
        super.onDestroy()
    }

    override fun requestHome() = HomeRole.request(this)
    override fun requestLocation() = askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))

    override fun requestMedia() {
        val component = ComponentName(this, HelmListener::class.java)
        if (Build.VERSION.SDK_INT >= 30) {
            val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
            if (g.apps.start(direct)) return
        }
        if (!g.apps.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) g.apps.toast("This unit hides that screen. The install guide shows how to switch it on from a computer.")
    }

    override fun requestBrightness() {
        if (!g.apps.start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))) g.apps.toast("This unit doesn't offer that setting")
    }

    private var heard: ((String) -> Unit)? = null

    override fun listen(onNone: () -> Unit, onText: (String) -> Unit) {
        heard = onText
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, Words.tr("Where to?"))
        @Suppress("DEPRECATION")
        launchOr({ startActivityForResult(ask, SPEECH); g.mic.rest(15_000) }, onNone)
    }

    private fun granted(p: String) = checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    private var allowed: (() -> Unit)? = null
    private var refused: (() -> Unit)? = null
    private var wanted = ""
    private val askOne = registerForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        if (yes) allowed?.invoke() else if (refused != null) refused?.invoke() else if (!shouldShowRequestPermissionRationale(wanted)) g.apps.details(packageName)
        allowed = null; refused = null
    }

    private fun once(permission: String, then: () -> Unit, no: (() -> Unit)? = null) {
        if (granted(permission)) return then()
        allowed = then; refused = no; wanted = permission
        askOne.launch(permission)
    }

    override fun withMic(refused: (() -> Unit)?, then: () -> Unit) = once(Manifest.permission.RECORD_AUDIO, then, refused)
    override fun withBluetooth(then: () -> Unit) = if (Build.VERSION.SDK_INT < 31) then() else once(Manifest.permission.BLUETOOTH_CONNECT, then)
    override fun openBluetooth() { if (!g.apps.start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) openAndroidSettings() }
    override fun allowCalls(then: () -> Unit) = once(Manifest.permission.CALL_PHONE, then)

    override fun openAndroidSettings() { g.apps.start(Intent(Settings.ACTION_SETTINGS)) }

    override fun dimWindow(level: Float) { window.attributes = window.attributes.also { it.screenBrightness = level } }

    override fun barsOver(light: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
    }

    // --- Photo background ---

    override fun pickWallpaper() = launchOr({ pickImage.launch("image/*") }) { g.apps.toast("Install a gallery or file app to choose a photo") }

    private fun saveWallpaper(uri: Uri) {
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
                    val bitmap = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching null
                    val file = File(filesDir, "wall-${System.currentTimeMillis()}.jpg")
                    file.outputStream().use { bitmap.fitWithin(2048).compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    filesDir.listFiles { f -> f.name.startsWith("wall-") && f != file }?.forEach(File::delete)
                    file.name
                }.getOrNull()
            }
            if (name == null) g.apps.toast("That picture couldn't be opened") else g.store.update { it.copy(tweaks = it.tweaks.copy(wallpaper = name)) }
        }
    }

    // --- Backup ---

    private val plainBackup get() = File(getExternalFilesDir(null) ?: filesDir, "dashscape-backup.json")

    override fun exportBackup() = launchOr({ saveFile.launch("dashscape-backup.json") }) {
        // Many head units have no file picker, so fall back to a plain file the user can copy.
        if (runCatching { plainBackup.writeText(g.store.export(g.plays.everyone, g.trips.drives.value)) }.isSuccess) g.apps.toast("Saved to ${plainBackup.path}") else g.apps.toast("Couldn't save the backup")
    }

    override fun importBackup() = launchOr({ openFile.launch("*/*") }) {
        // helm-backup.json is what the app wrote before it was called Dashscape.
        val text = listOf(plainBackup, File(plainBackup.parentFile, "helm-backup.json")).firstNotNullOfOrNull { f -> runCatching { f.readText() }.getOrNull() }
        if (text == null) g.apps.toast("Put dashscape-backup.json in ${plainBackup.parent}") else restore(text)
    }

    private fun writeBackup(uri: Uri) {
        val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(g.store.export(g.plays.everyone, g.trips.drives.value).toByteArray()) } }.isSuccess
        g.apps.toast(if (ok) "Backup saved" else "Couldn't save the backup")
    }

    private fun readBackup(uri: Uri) {
        val text = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().take(6_000_000).toByteArray().decodeToString() } }.getOrNull()
        restore(text.orEmpty())
    }

    private fun restore(text: String) {
        val ok = g.store.import(text)
        if (ok) { ConfigStore.songsIn(text)?.let(g.plays::replace); ConfigStore.tripsIn(text)?.let(g.trips::replace) }
        g.apps.toast(if (ok) "Your setup is back" else "That file isn't a Dashscape backup")
    }

    private fun launchOr(first: () -> Unit, otherwise: () -> Unit) = try { first() } catch (e: ActivityNotFoundException) { otherwise() }

    // --- Android widgets ---

    private var pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingInfo: AppWidgetProviderInfo? = null
    private var pendingReady: ((Int) -> Unit)? = null

    override fun systemWidgets(): List<AppWidgetProviderInfo> =
        runCatching { g.widgetManager?.installedProviders.orEmpty().sortedBy { it.loadLabel(packageManager).lowercase() } }.getOrDefault(emptyList())

    override fun addSystemWidget(info: AppWidgetProviderInfo, onReady: (Int) -> Unit) {
        val manager = g.widgetManager ?: return
        val id = g.widgetHost.allocateAppWidgetId()
        pendingId = id; pendingInfo = info; pendingReady = onReady
        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) return configure()
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        @Suppress("DEPRECATION")
        launchOr({ startActivityForResult(ask, BIND) }) { finishWidget(false); g.apps.toast("This unit doesn't allow Android widgets") }
    }

    private fun configure() {
        if (pendingInfo?.configure == null) return finishWidget(true)
        val ok = runCatching { g.widgetHost.startAppWidgetConfigureActivityForResult(this, pendingId, 0, CONFIGURE, null) }.isSuccess
        if (!ok) finishWidget(true)
    }

    private fun finishWidget(ok: Boolean) {
        if (ok) pendingReady?.invoke(pendingId) else forgetWidget(pendingId)
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID; pendingInfo = null; pendingReady = null
    }

    @Deprecated("Widget setup has no result contract")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            SPEECH -> data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { resultCode == Activity.RESULT_OK }?.let { heard?.invoke(it) }
            BIND -> if (resultCode == Activity.RESULT_OK) configure() else finishWidget(false)
            CONFIGURE -> finishWidget(resultCode == Activity.RESULT_OK)
        }
    }

    override fun forgetWidget(id: Int) { runCatching { g.widgetHost.deleteAppWidgetId(id) } }

    override fun widgetView(id: Int): AppWidgetHostView? = runCatching {
        val info = g.widgetManager?.getAppWidgetInfo(id) ?: return null
        g.widgetHost.createView(applicationContext, id, info)
    }.getOrNull()

    companion object {
        private const val UI = "ui"
        private const val KEY_ON = 15_000L
        private val DASHSCAPES = setOf("com.helm.launcher", "com.helm.launcher.trial", "com.dashscape.launcher")
        private const val BIND = 11
        private const val CONFIGURE = 12
        private const val SPEECH = 13
        /** The Home key. Some head units name Dashscape and nothing else, without the action or the category Android promises. */
        fun isHome(i: Intent) = i.hasCategory(Intent.CATEGORY_HOME) || i.action == Intent.ACTION_MAIN || i.action == null

        /** Dashscape coming back to the front by itself. Not MAIN and never empty, so the driver stays on the page they were on. */
        const val RETURN = "com.helm.launcher.RETURN"

        private fun back(context: Context, talk: Boolean) = Intent(context, MainActivity::class.java).setAction(if (talk) Intent.ACTION_VOICE_COMMAND else RETURN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

        /** Brings Dashscape back from behind another app, just as it was left. */
        fun front(context: Context, talk: Boolean = false): Boolean = runCatching {
            val g = context.graph
            val over = talk && g.away && g.stage?.let { it.theme != null && it.assistant.available() } == true
            context.startActivity(if (over) Intent(context, TalkOver::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION) else back(context, talk))
        }.isSuccess
        fun opener(context: Context): PendingIntent = PendingIntent.getActivity(context, 1, back(context, false), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
