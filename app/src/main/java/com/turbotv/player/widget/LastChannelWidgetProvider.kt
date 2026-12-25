package com.turbotv.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.turbotv.player.MainActivity
import com.turbotv.player.R
import com.turbotv.player.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LastChannelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LastChannelWidgetProvider::class.java))
            updateAll(context, mgr, ids)
        }
    }

    private fun updateAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = SettingsStore(context).getCurrent().lastChannel
                for (widgetId in ids) {
                    val views = RemoteViews(context.packageName, R.layout.widget_last_channel)
                    if (snapshot != null) {
                        views.setTextViewText(R.id.widget_title, snapshot.name)
                        views.setTextViewText(
                            R.id.widget_subtitle,
                            snapshot.categoryName.ifBlank { "TurboTV • آخر قناة" }
                        )
                    } else {
                        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_no_channel))
                        views.setTextViewText(R.id.widget_subtitle, "TurboTV • اضغط للفتح")
                    }

                    val launchIntent = Intent(context, MainActivity::class.java).apply {
                        action = ACTION_PLAY_LAST
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pi = PendingIntent.getActivity(
                        context,
                        0,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, pi)
                    views.setOnClickPendingIntent(R.id.widget_play_btn, pi)
                    manager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.turbotv.player.ACTION_WIDGET_REFRESH"
        const val ACTION_PLAY_LAST = "com.turbotv.player.ACTION_PLAY_LAST"

        fun requestRefresh(context: Context) {
            val intent = Intent(context, LastChannelWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            context.sendBroadcast(intent)
        }
    }
}
