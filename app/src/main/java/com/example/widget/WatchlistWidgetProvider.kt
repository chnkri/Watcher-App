package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.R
import com.example.alerts.NetflixAlertNotifier
import com.example.data.model.WatchlistItem
import com.example.data.repository.LocalWatchlistRepository
import com.example.data.repository.WatchlistRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val WIDGET_TAG = "WatchlistWidgetProvider"

class WatchlistWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id ->
            WatchlistWidgetStore.deleteConfig(context, id)
        }
    }

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )

        when (intent.action) {
            ACTION_FLIP_NEXT -> {
                if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val manager = AppWidgetManager.getInstance(context)
                val views = RemoteViews(context.packageName, R.layout.widget_watchlist_stack)
                views.showNext(R.id.widget_collection_view)
                manager.partiallyUpdateAppWidget(appWidgetId, views)
            }

            ACTION_FLIP_PREV -> {
                if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val manager = AppWidgetManager.getInstance(context)
                val views = RemoteViews(context.packageName, R.layout.widget_watchlist_stack)
                views.showPrevious(R.id.widget_collection_view)
                manager.partiallyUpdateAppWidget(appWidgetId, views)
            }

            ACTION_WIDGET_ITEM_CLICK -> {
                val itemAction = intent.getStringExtra(EXTRA_ITEM_ACTION) ?: ITEM_ACTION_OPEN
                if (itemAction == ITEM_ACTION_TOGGLE_WATCHED) {
                    val itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
                    val titleId = intent.getStringExtra(EXTRA_ITEM_TITLE_ID).orEmpty()
                    val targetWatched = intent.getBooleanExtra(EXTRA_TARGET_WATCHED, true)
                    val effectiveId = itemId.ifBlank { titleId }
                    if (effectiveId.isBlank()) return

                    val appContext = context.applicationContext
                    // 1. Update widget snapshot synchronously so every home screen widget updates immediately.
                    WatchlistWidgetStore.updateItemWatched(
                        context = appContext,
                        itemId = itemId,
                        titleId = titleId,
                        watched = targetWatched
                    )
                    notifyAllWidgets(appContext)

                    // 2. Persist immediately to Room + Firestore (if signed in) so the app syncs live.
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            val sanitizedId = WatchlistItem.sanitizeDocId(effectiveId)
                            runCatching {
                                LocalWatchlistRepository(appContext).setWatched(sanitizedId, targetWatched)
                            }.onFailure { err ->
                                Log.w(WIDGET_TAG, "Widget local watched sync failed for $sanitizedId", err)
                            }

                            val signedInUid = runCatching {
                                if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                                    Firebase.auth.currentUser?.uid
                                } else {
                                    null
                                }
                            }.getOrNull()
                            if (!signedInUid.isNullOrBlank()) {
                                runCatching {
                                    WatchlistRepository(appContext)
                                        .setWatched(signedInUid, sanitizedId, targetWatched)
                                }.onFailure { err ->
                                    Log.w(WIDGET_TAG, "Widget cloud watched sync failed for $sanitizedId", err)
                                }
                            }
                        } finally {
                            pendingResult?.finish()
                        }
                    }
                } else {
                    val sourceKey = intent.getStringExtra(EXTRA_WIDGET_SOURCE_KEY)
                        ?: WatchlistWidgetStore.SOURCE_ALL
                    val launchIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(NetflixAlertNotifier.EXTRA_OPEN_WATCHLIST, true)
                        putExtra(EXTRA_WIDGET_SOURCE_KEY, sourceKey)
                    }
                    context.startActivity(launchIntent)
                }
            }
        }
    }

    companion object {
        const val ACTION_FLIP_NEXT = "com.example.widget.ACTION_FLIP_NEXT"
        const val ACTION_FLIP_PREV = "com.example.widget.ACTION_FLIP_PREV"
        const val ACTION_WIDGET_ITEM_CLICK = "com.example.widget.ACTION_WIDGET_ITEM_CLICK"

        const val EXTRA_WIDGET_SOURCE_KEY = "extra_widget_source_key"
        const val EXTRA_ITEM_ACTION = "extra_item_action"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_ITEM_TITLE_ID = "extra_item_title_id"
        const val EXTRA_TARGET_WATCHED = "extra_target_watched"

        const val ITEM_ACTION_OPEN = "open"
        const val ITEM_ACTION_TOGGLE_WATCHED = "toggle_watched"

        @Suppress("DEPRECATION")
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            optionsOverride: Bundle? = null
        ) {
            val config = WatchlistWidgetStore.getConfig(context, appWidgetId)
            val allItems = WatchlistWidgetStore.readWatchlistItems(context)
            val customLists = WatchlistWidgetStore.readCustomWatchlists(context)
            val filteredCount = WatchlistWidgetStore.filterItemsForSource(
                items = allItems,
                customLists = customLists,
                sourceKey = config.sourceKey
            ).size
            val resolvedLabel = WatchlistWidgetStore.resolveSourceLabel(config, customLists)

            val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val isCompactHeader = (minWidthDp in 1..184) || (minHeightDp in 1..119)
            val isUltraNarrow = minWidthDp in 1..144

            val layoutRes = when (config.viewMode) {
                WidgetViewMode.LIST -> R.layout.widget_watchlist_list
                WidgetViewMode.CARD_SCROLL -> R.layout.widget_watchlist_stack
                WidgetViewMode.GRID -> R.layout.widget_watchlist_grid
            }

            val activeTheme = WatchlistWidgetStore.readColorTheme(context)
            val accentColorInt = activeTheme.widgetAccentHex.toColorInt()

            val views = RemoteViews(context.packageName, layoutRes)
            views.setTextViewText(R.id.widget_eyebrow, "WATCHER • ${config.viewMode.label.uppercase()}")
            views.setTextColor(R.id.widget_eyebrow, accentColorInt)
            views.setViewVisibility(R.id.widget_eyebrow, if (isCompactHeader) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_title, resolvedLabel)
            views.setTextViewText(R.id.widget_count_badge, filteredCount.toString())
            views.setTextColor(R.id.widget_count_badge, accentColorInt)
            views.setTextColor(R.id.widget_btn_configure, accentColorInt)
            views.setViewVisibility(R.id.widget_count_badge, if (isUltraNarrow) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.widget_empty_view,
                context.getString(
                    if (config.sourceKey == WatchlistWidgetStore.SOURCE_WATCHED) {
                        R.string.widget_empty_watched_message
                    } else {
                        R.string.widget_empty_message
                    }
                )
            )

            // Bind remote adapter with unique data URI per widgetId + viewMode + sourceKey
            val serviceIntent = Intent(context, WatchlistWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = "watcherwidget://widget/$appWidgetId/${config.viewMode.name}/${Uri.encode(config.sourceKey)}".toUri()
            }
            views.setRemoteAdapter(R.id.widget_collection_view, serviceIntent)
            views.setEmptyView(R.id.widget_collection_view, R.id.widget_empty_view)

            // Tap header or empty state -> Open Watcher directly to this Watchlist
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(NetflixAlertNotifier.EXTRA_OPEN_WATCHLIST, true)
                putExtra(EXTRA_WIDGET_SOURCE_KEY, config.sourceKey)
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title_container, openAppPendingIntent)
            views.setOnClickPendingIntent(R.id.widget_empty_view, openAppPendingIntent)

            // Tap item row or check button -> Route through broadcast template so check-off updates instantaneously
            val itemClickBroadcast = Intent(context, WatchlistWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_ITEM_CLICK
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val itemTemplatePendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 2,
                itemClickBroadcast,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_collection_view, itemTemplatePendingIntent)

            // Tap gear icon -> Reconfigure watchlist source or view layout
            val configureIntent = Intent(context, WatchlistWidgetConfigureActivity::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val configurePendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 3,
                configureIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_configure, configurePendingIntent)

            // Prev / Next card scroll buttons when in CARD_SCROLL mode
            if (config.viewMode == WidgetViewMode.CARD_SCROLL) {
                val prevIntent = Intent(context, WatchlistWidgetProvider::class.java).apply {
                    action = ACTION_FLIP_PREV
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                val prevPending = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 4,
                    prevIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_btn_prev, prevPending)

                val nextIntent = Intent(context, WatchlistWidgetProvider::class.java).apply {
                    action = ACTION_FLIP_NEXT
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                val nextPending = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 5,
                    nextIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_btn_next, nextPending)
            }

            runCatching {
                appWidgetManager.updateAppWidget(appWidgetId, views)
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_collection_view)
            }.onFailure { err ->
                Log.w(WIDGET_TAG, "Skipped updating stale or unregistered widget $appWidgetId", err)
            }
        }

        fun notifyAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, WatchlistWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            ids.forEach { id ->
                updateAppWidget(appContext, manager, id)
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, WatchlistWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }
    }
}
