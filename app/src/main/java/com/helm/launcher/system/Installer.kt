package com.helm.launcher.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import com.helm.launcher.BuildConfig
import com.helm.launcher.MainActivity
import com.helm.launcher.graph
import java.io.File

/** Hands a new Dashscape to Android, which checks that it is signed with the same key and puts it over this one. */
object Installer {
    /** The installation under way. Android also reports the end of earlier ones that were given up. */
    @Volatile var session = 0
        private set

    /** A whole app file, of Dashscape itself, and newer than the one that is running. */
    fun fits(context: Context, f: File): Boolean = runCatching {
        val new = context.packageManager.getPackageArchiveInfo(f.path, 0)!!
        val old = context.packageManager.getPackageInfo(context.packageName, 0)
        new.packageName == context.packageName && PackageInfoCompat.getLongVersionCode(new) > PackageInfoCompat.getLongVersionCode(old)
    }.getOrDefault(false)

    /** False until the driver has allowed Dashscape to install apps, which Android asks for the first time. */
    fun allowed(context: Context) = !BuildConfig.PLAY && (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls())

    /** Blocking; call it off the main thread. What came of it arrives at [InstallResult]. */
    fun start(context: Context, f: File) {
        if (BuildConfig.PLAY) return
        val installer = context.packageManager.packageInstaller
        session = 0
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(f.length())
            // The driver pressed Update a moment ago. From Android 12 on that can be enough, once Dashscape may install apps.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        session = id
        installer.openSession(id).use { s ->
            s.openWrite("helm", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out, 64 * 1024) }; s.fsync(out) }
            val answer = Intent(context, InstallResult::class.java)
            // Android fills in the result, so this one has to stay open to changes. It can only reach Dashscape itself.
            s.commit(PendingIntent.getBroadcast(context, 7, answer, PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0).intentSender)
        }
    }
}

/** What Android says about the installation: ask the driver, or why it didn't work. When it works, this Dashscape is already gone. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != Installer.session) return
        val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val ask = IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)
            val shown = ask != null && runCatching { context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            context.graph.updates.asking(shown)
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            Log.i("Dashscape", "Install ended: $status ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            context.graph.updates.refused(status, Installer.allowed(context))
        }
    }
}

/** The new Dashscape's first moment. It comes to the front again where Android allows that; as the Home app it does so anyway. */
class Replaced : BroadcastReceiver() {
    override fun onReceive(context: Context, i: Intent) {
        if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = context.getSharedPreferences(Updates.PREFS, Context.MODE_PRIVATE)
        val asked = prefs.getLong(Updates.INSTALLING, 0L)
        prefs.edit { remove(Updates.INSTALLING) }
        if (System.currentTimeMillis() - asked in 0..600_000) runCatching { context.startActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.RETURN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
