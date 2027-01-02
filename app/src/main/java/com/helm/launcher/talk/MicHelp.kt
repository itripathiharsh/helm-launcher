package com.helm.launcher.talk

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.helm.launcher.system.AppsRepo

/** Why the microphone button can't do its work, each with a way out. */
enum class MicTrouble {
    /** Nothing on this unit turns speech into text. */
    Missing,
    /** The Google app is here, but switched off. */
    SwitchedOff,
    /** The Google app is here and may not use the microphone, or isn't set up yet. */
    GoogleBlocked,
    /** Dashscape itself may not use the microphone. */
    Blocked,
}

object MicHelp {
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    const val PAGE = "https://play.google.com/store/apps/details?id=$GOOGLE"

    /** [enabled] is null when the Google app isn't installed. Called when no app offered to listen. */
    fun why(enabled: Boolean?): MicTrouble = when (enabled) { null -> MicTrouble.Missing; false -> MicTrouble.SwitchedOff; true -> MicTrouble.GoogleBlocked }
    fun why(context: Context): MicTrouble = why(runCatching { context.packageManager.getApplicationInfo(GOOGLE, 0).enabled }.getOrNull())

    /** The Play Store itself, or its page in a browser on a unit without it. */
    fun get(apps: AppsRepo) {
        if (!apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$GOOGLE"))) && !apps.start(Intent(Intent.ACTION_VIEW, Uri.parse(PAGE))))
            apps.toast("This unit has no Play Store and no browser")
    }
}
