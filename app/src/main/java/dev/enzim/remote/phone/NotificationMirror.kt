package dev.enzim.remote.phone

import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import dev.enzim.remote.connection.ConnectionManager
import dev.enzim.remote.settings.Preferences
import dev.enzim.remote.signaling.SignalingClient
import dev.enzim.remote.signaling.NotificationActionInfo
import dev.enzim.remote.signaling.PhoneNotificationMessage
import dev.enzim.remote.signaling.PhoneNotificationRemovedMessage
import dev.enzim.remote.signaling.encodeClientMessage
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Mirrors this phone's notifications to connected computers (KDE Connect
 * style) and runs the actions chosen there: reply, buttons, dismiss.
 *
 * While Android keeps this listener bound the app process stays alive, so the
 * computer links stay up in the background too (notifications, find my phone).
 */
class NotificationMirror : NotificationListenerService() {
    private val preferences by lazy { Preferences(this) }
    private val connections get() = ConnectionManager.get(this)
    private val iconCache = HashMap<String, String?>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val deliveries = mutableMapOf<String, Delivery>()

    private class Item(val message: PhoneNotificationMessage?, val signature: Int, val attempt: Int = 1)

    /** One outstanding request per computer. A newer update replaces an unsent one. */
    private inner class Delivery(val host: String) {
        val history = getSharedPreferences("mirrored-$host", Context.MODE_PRIVATE)
        val queue = linkedMapOf<String, Item>()
        private val exhausted = mutableMapOf<String, Int?>()
        var worker: Job? = null

        fun enqueue(key: String, item: Item) {
            val signature = item.message?.let { item.signature }
            if (exhausted.containsKey(key) && exhausted[key] == signature) return
            exhausted.remove(key)
            val queued = queue[key]
            if (queued != null && (queued.message == null) == (item.message == null) && queued.signature == item.signature) return
            queue[key] = item
            if (worker?.isActive == true) return
            worker = scope.launch {
                while (queue.isNotEmpty()) {
                    val client = connections.connection(host)?.client ?: break
                    if (client.state.value != SignalingClient.State.CONNECTED) break
                    val (key, next) = queue.entries.first()
                    val receipt = if (client.serverCapabilities.notificationReceipts) ++nextReceipt else null
                    val result = CompletableDeferred<Boolean>()
                    if (receipt != null) waiting[host to receipt] = result
                    val json = next.message?.let { encodeClientMessage(it.copy(receipt = receipt)) }
                        ?: encodeClientMessage(PhoneNotificationRemovedMessage(key = key.take(500), receipt = receipt))
                    val accepted = try {
                        when {
                            !client.sendRaw(json) -> null
                            receipt == null -> true
                            else -> withTimeoutOrNull(2500) { result.await() }
                        }
                    } finally {
                        if (receipt != null) waiting.remove(host to receipt)
                    }
                    if (accepted == true) {
                        val edit = history.edit()
                        if (next.message == null) edit.remove(key) else edit.putInt(key, next.signature)
                        edit.apply()
                        queue.remove(key, next)
                    } else if (queue.remove(key, next) && accepted == null) {
                        if (next.attempt < 3) {
                            queue[key] = Item(next.message, next.signature, next.attempt + 1)
                        } else {
                            exhausted[key] = next.message?.let { next.signature }
                        }
                    }
                    delay(if (accepted == null) 1000 else 100)
                }
            }
        }

        fun reset() {
            worker?.cancel()
            queue.clear()
            exhausted.clear()
        }

        fun withdraw(key: String) = enqueue(key, Item(null, 0))
    }

    private var linked = false

    override fun onListenerConnected() {
        instance = this
        updateLink()
        connections.hosts.value.forEach { connections.connection(it.hostId)?.client?.let { client -> replay(it.hostId, client) } }
    }

    override fun onListenerDisconnected() {
        withdraw()
        if (instance === this) instance = null
        if (linked) connections.stopBackgroundLink()
        linked = false
    }

    /** Keep links up in the background only while mirroring is on. */
    fun updateLink() {
        val wanted = preferences.mirrorNotifications
        if (wanted && !linked) connections.startBackgroundLink()
        if (!wanted) {
            withdraw()
            if (linked) connections.stopBackgroundLink()
        }
        linked = wanted
    }

    private fun withdraw() {
        deliveries.values.forEach { delivery ->
            (delivery.history.all.keys + delivery.queue.keys).forEach(delivery::withdraw)
        }
    }

    fun replay(host: String, client: SignalingClient) {
        if (!preferences.mirrorNotifications || !client.serverCapabilities.notificationReplay) return
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val delivery = deliveries.getOrPut(host) { Delivery(host) }
        delivery.reset()
        val previous = delivery.history.all
        val updates = active.sortedByDescending { it.postTime }.mapNotNull { item(it) }
        val keys = updates.mapTo(mutableSetOf()) { it.message!!.key }
        (previous.keys - keys).forEach(delivery::withdraw)
        val unseen = updates.filter { previous[it.message!!.key] != it.signature }.map { it.message!!.key }
        val fresh = unseen.toSet()
        for (update in updates) {
            val message = update.message!!
            val quiet = message.key !in fresh
            val silent = !quiet && unseen.size > 3 && message.key != unseen.first() && client.serverCapabilities.notificationReceipts
            delivery.enqueue(message.key, Item(message.copy(quiet = quiet, silent = silent), update.signature))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!preferences.mirrorNotifications) return
        val update = item(sbn) ?: return
        val key = update.message!!.key
        connections.hosts.value.filter { it.status == ConnectionManager.Status.ONLINE }.forEach {
            val delivery = deliveries.getOrPut(it.hostId) { Delivery(it.hostId) }
            val queued = delivery.queue[key]
            val previous = if (queued == null) delivery.history.all[key] else queued.message?.let { queued.signature }
            if (previous != update.signature) delivery.enqueue(key, update)
        }
    }

    private fun item(sbn: StatusBarNotification): Item? {
        if (!mirrorable(sbn)) return null
        val n = sbn.notification
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        val actions = n.actions.orEmpty().take(MAX_ACTIONS).mapIndexed { index, action ->
            NotificationActionInfo(
                id = index.toString(),
                title = action.title?.toString()?.take(120).orEmpty().ifBlank { "Action" },
                reply = action.remoteInputs?.any { it.allowFreeFormInput } == true,
            )
        }
        val signature = listOf(title, text, actions).hashCode()
        val message = PhoneNotificationMessage(
            key = sbn.key.take(500),
            app = sbn.packageName,
            appName = appName(sbn.packageName),
            title = title.take(1000),
            text = text.take(8000),
            icon = icon(sbn.packageName),
            actions = actions,
        )
        return Item(message, signature)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key.take(500)
        deliveries.values.forEach {
            if (key in it.queue || it.history.contains(key)) it.withdraw(key)
        }
    }

    private fun known(key: String) = deliveries.values.any { it.history.contains(key) }

    /** Run an action chosen on a computer; reply text goes into its RemoteInput. */
    fun invoke(key: String, actionId: String, text: String?) {
        if (!preferences.mirrorNotifications || !known(key)) return
        val sbn = runCatching { getActiveNotifications(arrayOf(key)) }.getOrNull()?.firstOrNull() ?: return
        val action = sbn.notification.actions?.getOrNull(actionId.toIntOrNull() ?: -1) ?: return
        try {
            val inputs = action.remoteInputs
            if (text != null && inputs != null && inputs.isNotEmpty()) {
                val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
                val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                RemoteInput.addResultsToIntent(inputs, intent, results)
                action.actionIntent.send(this, 0, intent)
            } else {
                action.actionIntent.send()
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not run notification action: ${error.message}")
        }
    }

    fun dismiss(key: String) {
        if (!preferences.mirrorNotifications || !known(key)) return
        runCatching { cancelNotification(key) }
    }

    private fun mirrorable(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == packageName || sbn.isOngoing) return false
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (n.category in SKIPPED_CATEGORIES) return false
        // Silent / minimized notifications stay on the phone.
        val ranking = Ranking()
        if (currentRanking?.getRanking(sbn.key, ranking) == true && ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return false
        return true
    }

    private fun appName(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun icon(pkg: String): String? = iconCache.getOrPut(pkg) {
        runCatching {
            val bitmap = packageManager.getApplicationIcon(pkg).toBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()?.takeIf { it.length < 30_000 }
    }

    companion object {
        // Withdrawals can finish after Android unbinds the listener.
        private var nextReceipt = 0L
        private val waiting = mutableMapOf<Pair<String, Long>, CompletableDeferred<Boolean>>()

        fun confirm(host: String, receipt: Long, accepted: Boolean) {
            waiting[host to receipt]?.complete(accepted)
        }

        private const val TAG = "NotificationMirror"
        private const val ICON_SIZE = 64
        private const val MAX_ACTIONS = 6
        private val SKIPPED_CATEGORIES = setOf(
            Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE, Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_SYSTEM, Notification.CATEGORY_NAVIGATION,
        )

        @Volatile var instance: NotificationMirror? = null
            private set

        fun hasAccess(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val me = ComponentName(context, NotificationMirror::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        fun accessSettings(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
}
