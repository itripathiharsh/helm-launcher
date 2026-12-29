package com.helm.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * An empty screen that opens another app and is gone at once. Android lets an app come back to the front by itself only
 * within ten seconds of opening a screen of its own; this is that screen, so Dashscape can return once the song is on.
 */
class Handover : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        next?.let { runCatching { startActivity(it) } }
        next = null
        finish()
    }

    companion object {
        private var next: Intent? = null

        fun to(context: Context, app: Intent): Boolean {
            if (context.packageManager.resolveActivity(app, 0) == null) return false
            next = app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            return runCatching { context.startActivity(Intent(context, Handover::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }.isSuccess
        }
    }
}
