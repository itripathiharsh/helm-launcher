package com.helm.launcher

import com.helm.launcher.data.Words
import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.helm.launcher.data.ConfigStore
import com.helm.launcher.map.Trek
import com.helm.launcher.system.HelmListener
import com.helm.launcher.system.HomeRole
import com.helm.launcher.system.fitWithin
import com.helm.launcher.ui.Access
import com.helm.launcher.ui.HelmRoot
import com.helm.launcher.ui.Host
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity(), Host {
    private val homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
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
        setContent { HelmRoot(g, this, homePressed) }
        lifecycleScope.launch { g.store.config.map { it.hideSystemBars }.distinctUntilChanged().collect(::showBars) }
        lifecycleScope.launch { combine(g.store.config, g.nav.trek) { c, t -> c.backgroundTrip || t is Trek.Going }.distinctUntilChanged().collect { on -> if (on && (g.drive.state.value.speedMps ?: 0f) < 1f && g.nav.trek.value !is Trek.Going) askNotifications(); TripService.sync(this@MainActivity, on) } }
        startCarApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN) homePressed.tryEmit(Unit)
    }

    override fun onStart() {
        super.onStart()
        g.drive.acquire(UI)
        g.media.refresh()
        g.controls.refresh()
        g.updates.check()
        runCatching { g.widgetHost.startListening() }
    }

    override fun onStop() {
        g.store.flush()
        g.drive.release(UI)
        runCatching { g.widgetHost.stopListening() }
        super.onStop()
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

    /** Runs once per boot. Each app gets a moment to start before Helm comes back to the front. */
    private fun startCarApps() {
        if (g.autoStarted) return
        g.autoStarted = true
        val boot = runCatching { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
        val prefs = getSharedPreferences("boot", MODE_PRIVATE)
        if (boot != -1 && prefs.getInt("count", -2) == boot) return
        prefs.edit { putInt("count", boot) }
        val wanted = g.store.config.value.autoStart
        if (wanted.isEmpty()) return
        g.scope.launch {
            delay(2500)
            for (key in wanted) if (g.apps.launch(key)) delay(3000)
            startActivity(Intent(this@MainActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    // --- Host ---

    override fun access(): Access {
        val lowRam = (getSystemService(ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        return Access(
            home = HomeRole.isDefault(this), location = g.drive.hasPermission(), media = g.media.hasAccess(),
            brightness = g.controls.canSetSystemBrightness(), onTop = curtain.allowed(), mediaBlocked = lowRam && Build.VERSION.SDK_INT in 27..29,
        )
    }

    override val curtain by lazy { Curtain(this) }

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

    override fun listen(onText: (String) -> Unit) {
        heard = onText
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, Words.tr("Where to?"))
        @Suppress("DEPRECATION")
        launchOr({ startActivityForResult(ask, SPEECH) }) { g.apps.toast("This unit has no voice typing. The Google app adds it.") }
    }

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

    private val plainBackup get() = File(getExternalFilesDir(null) ?: filesDir, "helm-backup.json")

    override fun exportBackup() = launchOr({ saveFile.launch("helm-backup.json") }) {
        // Many head units have no file picker, so fall back to a plain file the user can copy.
        if (runCatching { plainBackup.writeText(g.store.export(g.plays.songs.value)) }.isSuccess) g.apps.toast("Saved to ${plainBackup.path}") else g.apps.toast("Couldn't save the backup")
    }

    override fun importBackup() = launchOr({ openFile.launch("*/*") }) {
        val text = runCatching { plainBackup.readText() }.getOrNull()
        if (text == null) g.apps.toast("Put helm-backup.json in ${plainBackup.parent}") else restore(text)
    }

    private fun writeBackup(uri: Uri) {
        val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(g.store.export(g.plays.songs.value).toByteArray()) } }.isSuccess
        g.apps.toast(if (ok) "Backup saved" else "Couldn't save the backup")
    }

    private fun readBackup(uri: Uri) {
        val text = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().take(2_000_000).toByteArray().decodeToString() } }.getOrNull()
        restore(text.orEmpty())
    }

    private fun restore(text: String) {
        val ok = g.store.import(text)
        if (ok) ConfigStore.songsIn(text)?.let(g.plays::replace)
        g.apps.toast(if (ok) "Your setup is back" else "That file isn't a Helm backup")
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

    private companion object {
        const val UI = "ui"
        const val BIND = 11
        const val CONFIGURE = 12
        const val SPEECH = 13
    }
}
