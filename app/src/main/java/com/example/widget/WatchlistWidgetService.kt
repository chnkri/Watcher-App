package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.graphics.toColorInt
import com.example.R

class WatchlistWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return WatchlistWidgetRemoteViewsFactory(applicationContext, appWidgetId)
    }
}

private class WatchlistWidgetRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var config: WatchlistWidgetConfig = WatchlistWidgetConfig(appWidgetId = appWidgetId)
    private var items: List<WidgetTitleSnapshot> = emptyList()

    override fun onCreate() {
        loadData()
    }

    override fun onDataSetChanged() {
        loadData()
    }

    private fun loadData() {
        config = WatchlistWidgetStore.getConfig(context, appWidgetId)
        val allItems = WatchlistWidgetStore.readWatchlistItems(context)
        val customLists = WatchlistWidgetStore.readCustomWatchlists(context)
        items = WatchlistWidgetStore.filterItemsForSource(
            items = allItems,
            customLists = customLists,
            sourceKey = config.sourceKey
        )
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        val item = items.getOrNull(position) ?: return null

        val openFillInIntent = Intent().apply {
            putExtra(WatchlistWidgetProvider.EXTRA_ITEM_ACTION, WatchlistWidgetProvider.ITEM_ACTION_OPEN)
            putExtra(WatchlistWidgetProvider.EXTRA_WIDGET_SOURCE_KEY, config.sourceKey)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }

        val toggleWatchedFillInIntent = Intent().apply {
            putExtra(WatchlistWidgetProvider.EXTRA_ITEM_ACTION, WatchlistWidgetProvider.ITEM_ACTION_TOGGLE_WATCHED)
            putExtra(WatchlistWidgetProvider.EXTRA_ITEM_ID, item.id)
            putExtra(WatchlistWidgetProvider.EXTRA_ITEM_TITLE_ID, item.titleId)
            putExtra(WatchlistWidgetProvider.EXTRA_TARGET_WATCHED, !item.watched)
            putExtra(WatchlistWidgetProvider.EXTRA_WIDGET_SOURCE_KEY, config.sourceKey)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }

        val checkDrawable = if (item.watched) {
            R.drawable.widget_check_checked
        } else {
            R.drawable.widget_check_unchecked
        }
        val themeAccentInt = WatchlistWidgetStore.readColorTheme(context).widgetAccentHex.toColorInt()
        val checkGlyph = if (item.watched) "✓" else "○"
        val checkTextColor = if (item.watched) "#4BD69C".toColorInt() else themeAccentInt

        return when (config.viewMode) {
            WidgetViewMode.LIST -> RemoteViews(context.packageName, R.layout.widget_item_list).apply {
                setTextViewText(R.id.widget_item_title, item.title)
                setTextViewText(R.id.widget_item_meta, item.metaLine())
                setTextViewText(R.id.widget_item_badge, item.statusBadge())
                setTextColor(R.id.widget_item_badge, themeAccentInt)
                setTextViewText(R.id.widget_item_toggle_watched, checkGlyph)
                setTextColor(R.id.widget_item_toggle_watched, checkTextColor)
                setInt(R.id.widget_item_toggle_watched, "setBackgroundResource", checkDrawable)
                setOnClickFillInIntent(R.id.widget_item_root, openFillInIntent)
                setOnClickFillInIntent(R.id.widget_item_toggle_watched, toggleWatchedFillInIntent)
            }

            WidgetViewMode.CARD_SCROLL -> RemoteViews(context.packageName, R.layout.widget_item_card).apply {
                setTextViewText(R.id.widget_item_badge, item.statusBadge())
                setTextColor(R.id.widget_item_badge, themeAccentInt)
                setTextViewText(R.id.widget_item_index, "${position + 1} / ${items.size}")
                setTextViewText(R.id.widget_item_title, item.title)
                setTextViewText(R.id.widget_item_meta, item.metaLine())
                setTextViewText(R.id.widget_item_status, item.statusDetailLine())
                setTextViewText(
                    R.id.widget_item_toggle_watched,
                    context.getString(
                        if (item.watched) R.string.widget_marked_watched_short else R.string.widget_mark_watched_short
                    )
                )
                setTextColor(R.id.widget_item_toggle_watched, checkTextColor)
                setOnClickFillInIntent(R.id.widget_item_root, openFillInIntent)
                setOnClickFillInIntent(R.id.widget_item_toggle_watched, toggleWatchedFillInIntent)
            }

            WidgetViewMode.GRID -> RemoteViews(context.packageName, R.layout.widget_item_grid).apply {
                setTextViewText(R.id.widget_item_badge, item.statusBadge())
                setTextColor(R.id.widget_item_badge, themeAccentInt)
                setTextViewText(R.id.widget_item_title, item.title)
                setTextViewText(
                    R.id.widget_item_meta,
                    item.ratingDisplay() ?: item.releaseYear?.toString() ?: if (item.isSeries()) "Series" else "Movie"
                )
                setTextViewText(R.id.widget_item_toggle_watched, checkGlyph)
                setTextColor(R.id.widget_item_toggle_watched, checkTextColor)
                setInt(R.id.widget_item_toggle_watched, "setBackgroundResource", checkDrawable)
                setOnClickFillInIntent(R.id.widget_item_root, openFillInIntent)
                setOnClickFillInIntent(R.id.widget_item_toggle_watched, toggleWatchedFillInIntent)
            }
        }
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 3

    override fun getItemId(position: Int): Long {
        val item = items.getOrNull(position) ?: return position.toLong()
        return item.id.ifBlank { item.titleId }.ifBlank { item.title }.hashCode().toLong()
    }

    override fun hasStableIds(): Boolean = true
}
