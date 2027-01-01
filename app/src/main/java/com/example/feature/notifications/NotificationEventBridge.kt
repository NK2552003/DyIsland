package com.example.feature.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import com.example.core.memory.BitmapCacheManager
import com.example.domain.model.CallState
import com.example.domain.model.IslandEvent
import com.example.domain.model.IslandNotificationAction
import com.example.domain.model.IslandSignal
import com.example.feature.IslandFeatureModule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private data class CachedNotificationHandle(
    val contentIntent: PendingIntent?,
    val actions: Map<String, Notification.Action>,
    val inlineReplyAction: Notification.Action?,
    val remoteInput: RemoteInput?,
    val eventId: String
)

/**
 * Bridges NotificationListenerService into typed IslandSignals with deep messaging support:
 * - MessagingStyle parsing (WhatsApp, Telegram, Signal, Instagram, Discord, Google Messages)
 * - WearableExtender + standard RemoteInput direct reply discovery
 * - Contact avatar (largeIcon / Person icon) + real App Icon caching
 * - Turn-by-Turn Navigation, Download Progress, and Call notifications
 */
@Singleton
class NotificationEventBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bitmapCache: BitmapCacheManager
) : IslandFeatureModule {

    private val _signals = MutableSharedFlow<IslandSignal>(extraBufferCapacity = 64)
    override val signals: Flow<IslandSignal> = _signals.asSharedFlow()

    private val activeHandles = ConcurrentHashMap<String, CachedNotificationHandle>()
    @Volatile
    private var cancelCallback: ((String) -> Unit)? = null

    override fun start() = Unit

    override fun stop() {
        activeHandles.clear()
        cancelCallback = null
    }

    fun attachCancelHandler(handler: ((String) -> Unit)?) {
        cancelCallback = handler
        if (handler == null) {
            activeHandles.clear()
        }
    }

    fun onNotificationPosted(sbn: StatusBarNotification, autoExpandAlerts: Boolean): ParsedNotificationMeta? {
        val notif = sbn.notification ?: return null
        val extras = notif.extras ?: Bundle.EMPTY
        val pkg = sbn.packageName
        if (pkg == context.packageName) return null

        // Skip Android group summary wrappers when individual messages are posted (prevents duplicate WhatsApp/Telegram headers)
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0 &&
            notif.category != Notification.CATEGORY_CALL &&
            notif.category != Notification.CATEGORY_NAVIGATION
        ) {
            return null
        }

        val appName = resolveAppLabel(pkg)

        // Parse MessagingStyle first for accurate latest sender + message text on WhatsApp, Telegram, Messages, etc.
        val (resolvedTitle, resolvedBody, messagingPerson) = extractMessagingContent(extras, appName)
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        // Cache real app icon
        val iconKey = "app_icon_$pkg"
        if (bitmapCache.getBitmap(iconKey) == null) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(pkg)
                bitmapCache.putDrawable(iconKey, drawable, BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
            }
        }

        // Cache contact avatar (MessagingStyle Person icon or EXTRA_LARGE_ICON)
        val avatarKey = extractAndCacheAvatar(sbn.key, notif, extras, messagingPerson)

        val category = notif.category.orEmpty()
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

        // 1. Incoming / Ongoing Call notifications (including WhatsApp, Telegram, Phone dialer)
        if (category == Notification.CATEGORY_CALL) {
            val eventId = "call_notif_${sbn.key.hashCode()}"
            val allActions = collectAllActions(notif)
            val isRinging = allActions.any { act ->
                val lbl = act.title?.toString()?.lowercase().orEmpty()
                lbl.contains("answer") || lbl.contains("accept")
            }
            val event = IslandEvent.Call(
                id = eventId,
                callerName = resolvedTitle.ifBlank { appName },
                callerNumber = resolvedBody,
                state = if (isRinging) CallState.RINGING else CallState.ACTIVE,
                startedAtElapsedMs = sbn.postTime,
                canAnswer = isRinging,
                notificationKey = sbn.key,
                packageName = pkg
            )
            cacheHandle(sbn.key, notif, allActions, eventId)
            _signals.tryEmit(IslandSignal.Upsert(event, autoExpand = isRinging))
            return ParsedNotificationMeta(appName, resolvedTitle.ifBlank { appName }, resolvedBody, "call")
        }

        // 2. Turn-by-Turn Navigation (Google Maps, Waze, HERE, OsmAnd)
        if (category == Notification.CATEGORY_NAVIGATION || pkg in NAVIGATION_PACKAGES) {
            if (resolvedTitle.isBlank() && resolvedBody.isBlank()) return null
            val eventId = "nav_$pkg"
            val event = IslandEvent.Navigation(
                id = eventId,
                instruction = resolvedTitle.ifBlank { resolvedBody },
                distanceText = subText.ifBlank { resolvedBody.take(24) },
                etaText = if (subText.isNotBlank()) resolvedBody.take(28) else "",
                appName = appName,
                notificationKey = sbn.key,
                packageName = pkg
            )
            cacheHandle(sbn.key, notif, collectAllActions(notif), eventId)
            _signals.tryEmit(IslandSignal.Upsert(event, autoExpand = false))
            return ParsedNotificationMeta(appName, resolvedTitle.ifBlank { appName }, resolvedBody, "navigation")
        }

        // 3. Download Progress notifications
        if (progressMax > 0 || indeterminate || category == Notification.CATEGORY_PROGRESS) {
            val eventId = "download_${sbn.key.hashCode()}"
            val event = IslandEvent.Download(
                id = eventId,
                title = resolvedTitle.ifBlank { "Downloading…" },
                statusText = resolvedBody,
                progress = progress.coerceAtLeast(0),
                maxProgress = progressMax.coerceAtLeast(100),
                indeterminate = indeterminate && progressMax <= 0,
                notificationKey = sbn.key,
                packageName = pkg
            )
            cacheHandle(sbn.key, notif, collectAllActions(notif), eventId)
            _signals.tryEmit(IslandSignal.Upsert(event, autoExpand = false))
            return ParsedNotificationMeta(appName, resolvedTitle.ifBlank { "Download" }, resolvedBody, "download")
        }

        // Skip silent ongoing background service notifications
        if (sbn.isOngoing && category != Notification.CATEGORY_MESSAGE) return null
        if (resolvedTitle.isBlank() && resolvedBody.isBlank()) return null

        val eventId = "notif_${sbn.key.hashCode()}"
        val allActions = collectAllActions(notif)
        val mappedActions = mutableListOf<IslandNotificationAction>()
        var hasInlineReply = false
        allActions.forEachIndexed { idx, act ->
            val remoteInput = act.remoteInputs?.firstOrNull()
            if (remoteInput != null) hasInlineReply = true
            mappedActions.add(
                IslandNotificationAction(
                    id = "act_$idx",
                    title = act.title?.toString()?.trim()?.take(18).orEmpty().ifBlank { "Action" },
                    hasRemoteInput = remoteInput != null,
                    remoteInputKey = remoteInput?.resultKey
                )
            )
        }

        cacheHandle(sbn.key, notif, allActions, eventId)
        val accent = notif.color.takeIf { it != 0 } ?: 0xFF38BDF8.toInt()
        val event = IslandEvent.Notification(
            id = eventId,
            notificationKey = sbn.key,
            appName = appName,
            title = resolvedTitle.ifBlank { appName },
            body = resolvedBody,
            iconCacheKey = iconKey,
            avatarCacheKey = avatarKey,
            accentArgb = accent,
            actions = mappedActions.toImmutableList(),
            supportsInlineReply = hasInlineReply,
            packageName = pkg
        )
        _signals.tryEmit(IslandSignal.Upsert(event, autoExpand = autoExpandAlerts))
        return ParsedNotificationMeta(appName, event.title, event.body, category.ifBlank { "message" })
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val removed = activeHandles.remove(sbn.key)
        if (removed != null) {
            _signals.tryEmit(IslandSignal.Remove(removed.eventId))
        }
    }

    fun sendInlineReply(notificationKey: String, replyText: String): Boolean {
        val handle = activeHandles[notificationKey] ?: return false
        val replyAction = handle.inlineReplyAction ?: return false
        val remoteInput = handle.remoteInput ?: return false
        val pendingIntent = replyAction.actionIntent ?: return false

        return runCatching {
            val fillIn = Intent()
            val results = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillIn, results)
            pendingIntent.send(context, 0, fillIn)
            true
        }.onFailure {
            Timber.w(it, "Inline reply failed for key=%s", notificationKey)
        }.getOrDefault(false)
    }

    fun triggerAction(notificationKey: String, actionId: String): Boolean {
        val handle = activeHandles[notificationKey] ?: return false
        val action = handle.actions[actionId] ?: return false
        return runCatching {
            action.actionIntent?.send()
            true
        }.onFailure {
            Timber.w(it, "Notification action send failed")
        }.getOrDefault(false)
    }

    fun triggerCallNotificationAction(accept: Boolean): Boolean {
        val callHandle = activeHandles.values.firstOrNull { it.eventId.startsWith("call_notif_") }
            ?: return false
        val match = callHandle.actions.values.firstOrNull { act ->
            val lbl = act.title?.toString()?.lowercase().orEmpty()
            if (accept) {
                lbl.contains("answer") || lbl.contains("accept")
            } else {
                lbl.contains("decline") || lbl.contains("reject") || lbl.contains("hang") || lbl.contains("end")
            }
        } ?: return false

        return runCatching {
            match.actionIntent?.send()
            true
        }.getOrDefault(false)
    }

    fun openNotification(notificationKey: String, packageName: String?) {
        val handle = activeHandles[notificationKey]
        val opened = runCatching {
            handle?.contentIntent?.send()
            handle?.contentIntent != null
        }.getOrDefault(false)

        if (!opened && !packageName.isNullOrBlank()) {
            runCatching {
                context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(this)
                }
            }
        }
    }

    fun dismissNotification(notificationKey: String, eventId: String) {
        activeHandles.remove(notificationKey)
        cancelCallback?.invoke(notificationKey)
        _signals.tryEmit(IslandSignal.Remove(eventId))
    }

    /**
     * Extracts latest message sender and text from MessagingStyle notifications
     * (WhatsApp, Telegram, Signal, Instagram, Google Messages) with graceful fallback.
     */
    private fun extractMessagingContent(extras: Bundle, fallbackTitle: String): Triple<String, String, Person?> {
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        @Suppress("DEPRECATION")
        val messages: Array<Parcelable>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }

        val lastMsgBundle = messages?.lastOrNull() as? Bundle
        if (lastMsgBundle != null) {
            val msgText = lastMsgBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val person: Person? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lastMsgBundle.getParcelable("sender_person", Person::class.java)
            } else {
                @Suppress("DEPRECATION")
                lastMsgBundle.getParcelable("sender_person")
            }
            val senderName = person?.name?.toString()?.trim().orEmpty()
                .ifBlank { lastMsgBundle.getCharSequence("sender")?.toString()?.trim().orEmpty() }

            val title = when {
                conversationTitle.isNotBlank() && senderName.isNotBlank() && !conversationTitle.equals(senderName, ignoreCase = true) ->
                    "$senderName • $conversationTitle"
                senderName.isNotBlank() -> senderName
                conversationTitle.isNotBlank() -> conversationTitle
                rawTitle.isNotBlank() -> rawTitle
                else -> fallbackTitle
            }
            val body = msgText.ifBlank { rawText }
            return Triple(title, body, person)
        }

        val title = rawTitle.ifBlank { conversationTitle }.ifBlank { fallbackTitle }
        return Triple(title, rawText, null)
    }

    private fun extractAndCacheAvatar(
        sbnKey: String,
        notif: Notification,
        extras: Bundle,
        person: Person?
    ): String? {
        val avatarKey = "avatar_${sbnKey.hashCode()}"
        // 1. MessagingStyle sender Person icon
        val personIcon = person?.icon
        if (personIcon != null) {
            val loaded = runCatching { personIcon.loadDrawable(context) }.getOrNull()
            if (loaded != null) {
                bitmapCache.putDrawable(avatarKey, loaded, BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
                return avatarKey
            }
        }
        // 2. Notification large icon (Icon or Bitmap)
        val largeIconObj = notif.getLargeIcon()
        if (largeIconObj != null) {
            val loaded = runCatching { largeIconObj.loadDrawable(context) }.getOrNull()
            if (loaded != null) {
                bitmapCache.putDrawable(avatarKey, loaded, BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
                return avatarKey
            }
        }
        @Suppress("DEPRECATION")
        val legacyLargeBmp = extras.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
        if (legacyLargeBmp != null) {
            bitmapCache.putDownsampledBitmap(avatarKey, legacyLargeBmp, BitmapCacheManager.DEFAULT_ICON_SIZE_PX)
            return avatarKey
        }
        return null
    }

    /**
     * Collects standard actions PLUS WearableExtender actions (crucial for Telegram, WhatsApp,
     * Instagram, and other messaging apps that place direct-reply RemoteInput on wearable actions).
     */
    private fun collectAllActions(notif: Notification): List<Notification.Action> {
        val result = mutableListOf<Notification.Action>()
        notif.actions?.let { result.addAll(it) }
        val wearableActions = runCatching {
            Notification.WearableExtender(notif).actions
        }.getOrDefault(emptyList())
        for (wAct in wearableActions) {
            val duplicate = result.any { existing ->
                existing.title?.toString() == wAct.title?.toString() &&
                    (existing.remoteInputs?.isNotEmpty() == true) == (wAct.remoteInputs?.isNotEmpty() == true)
            }
            if (!duplicate) {
                result.add(wAct)
            }
        }
        return result
    }

    private fun cacheHandle(
        key: String,
        notif: Notification,
        allActions: List<Notification.Action>,
        eventId: String
    ) {
        if (activeHandles.size > MAX_CACHED_HANDLES) {
            val firstKey = activeHandles.keys.firstOrNull()
            if (firstKey != null) activeHandles.remove(firstKey)
        }
        val actionMap = mutableMapOf<String, Notification.Action>()
        var replyAction: Notification.Action? = null
        var replyInput: RemoteInput? = null
        allActions.forEachIndexed { idx, act ->
            actionMap["act_$idx"] = act
            val ri = act.remoteInputs?.firstOrNull()
            if (ri != null && replyAction == null) {
                replyAction = act
                replyInput = ri
            }
        }
        activeHandles[key] = CachedNotificationHandle(
            contentIntent = notif.contentIntent,
            actions = actionMap,
            inlineReplyAction = replyAction,
            remoteInput = replyInput,
            eventId = eventId
        )
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }

    data class ParsedNotificationMeta(
        val appName: String,
        val title: String,
        val body: String,
        val category: String
    )

    companion object {
        private const val MAX_CACHED_HANDLES = 48
        private val NAVIGATION_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.here.app.maps",
            "net.osmand",
            "net.osmand.plus"
        )
    }
}
