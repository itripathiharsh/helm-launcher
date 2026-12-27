package com.helm.launcher.system

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class Call(val key: String, val pkg: String, val name: String, val detail: String, val since: Long, val answer: PendingIntent?, val end: PendingIntent?, val open: PendingIntent?) {
    /** A call that can still be answered is ringing. */
    val ringing: Boolean get() = answer != null
}

@Immutable
data class Message(val key: String, val pkg: String, val app: String, val from: String, val text: String, val at: Long, val reply: Notification.Action?, val open: PendingIntent?)

/**
 * Calls and messages, read from the notifications apps already post: the same way a smartwatch does it.
 * Works with any dialler or messenger, needs no contacts, call or SMS permission, and keeps nothing on disk.
 */
class Comms(private val context: Context) {
    private val _call = MutableStateFlow<Call?>(null)
    val call: StateFlow<Call?> = _call.asStateFlow()
    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    fun posted(sbn: StatusBarNotification) {
        val call = readCall(sbn)
        if (call != null) { _call.value = call; return }
        val m = readMessage(sbn) ?: return
        _messages.value = (listOf(m) + _messages.value.filter { it.key != m.key }).take(20)
    }

    fun removed(sbn: StatusBarNotification) { if (_call.value?.key == sbn.key) _call.value = null }

    fun clear() { _call.value = null }
    fun forget(key: String) { _messages.value = _messages.value.filter { it.key != key } }

    fun answer() = _call.value?.let { send(it.answer ?: it.open) } ?: false
    fun hangUp() = _call.value?.let { send(it.end ?: it.open) } ?: false
    fun send(p: PendingIntent?): Boolean = p != null && runCatching { p.send() }.isSuccess

    fun reply(m: Message, text: String): Boolean {
        val a = m.reply ?: return false
        val inputs = a.remoteInputs ?: return false
        val fill = Intent()
        RemoteInput.addResultsToIntent(inputs, fill, Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } })
        return runCatching { a.actionIntent.send(context, 0, fill) }.isSuccess
    }

    private fun label(pkg: String) = runCatching { context.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("")

    fun readCall(sbn: StatusBarNotification): Call? {
        val n = sbn.notification ?: return null
        if (n.category != Notification.CATEGORY_CALL || !sbn.isOngoing) return null
        val e = n.extras
        val name = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty().ifEmpty { com.helm.launcher.data.Words.tr("Unknown caller") }
        val actions = n.actions.orEmpty()
        fun named(words: Regex) = actions.firstOrNull { words.containsMatchIn(it.title?.toString()?.lowercase().orEmpty()) }?.actionIntent
        var answer = named(Regex("answer|accept|pick up|उत्तर|जवाब"))
        var end = named(Regex("decline|reject|hang|end|dismiss|अस्वीकार|काटें"))
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION") fun p(k: String) = e.getParcelable<PendingIntent>(k)
            answer = p(Notification.EXTRA_ANSWER_INTENT) ?: answer
            end = p(Notification.EXTRA_DECLINE_INTENT) ?: p(Notification.EXTRA_HANG_UP_INTENT) ?: end
        }
        val before = _call.value?.takeIf { it.key == sbn.key && it.ringing == (answer != null) }
        return Call(sbn.key, sbn.packageName, name, e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty().ifEmpty { label(sbn.packageName) }, before?.since ?: System.currentTimeMillis(), answer, end, n.contentIntent)
    }

    fun readMessage(sbn: StatusBarNotification): Message? {
        val n = sbn.notification ?: return null
        if (sbn.packageName == context.packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val e = n.extras
        val chat = e.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle
        if (chat == null && n.category != Notification.CATEGORY_MESSAGE) return null
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (chat?.getCharSequence("text") ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() || text.isEmpty()) return null
        val app = if (n.category == MISSED) com.helm.launcher.data.Words.tr("Missed call") else label(sbn.packageName)
        val reply = n.actions.orEmpty().firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        return Message(sbn.key, sbn.packageName, app, title, text, sbn.postTime, reply, n.contentIntent)
    }

    companion object {
        /** Notification.CATEGORY_MISSED_CALL, which older Android versions don't name. */
        private const val MISSED = "missed_call"

        /** Opens whichever phone app the unit uses with the number filled in; the driver presses call. */
        fun dial(apps: AppsRepo, number: String): Boolean = apps.start(dialler(number))

        fun dialler(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))

        /** Rings at once. Only for a driver who asked for that and allowed it; emergency numbers never come this way. */
        fun ring(apps: AppsRepo, number: String): Boolean = number !in EMERGENCY && apps.start(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)))

        val EMERGENCY = setOf("112", "100", "101", "102", "108", "911", "999")
    }
}
