package com.offlineai.assistant

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * The home screen widget: a bar that opens a new chat, and buttons to ask by voice or record a
 * voice note. Each opens the app the same way as the matching shortcut on the app icon.
 */
class AskWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val views = views(context)
    for (id in ids) manager.updateAppWidget(id, views)
  }

  companion object {
    /** The widget's buttons with what each one opens. */
    val BUTTONS =
      listOf(
        R.id.widget_ask to OfflineAiApp.SHORTCUT_NEW_CHAT,
        R.id.widget_voice to OfflineAiApp.SHORTCUT_VOICE,
        R.id.widget_record to OfflineAiApp.SHORTCUT_RECORD,
      )

    /** Opens the app on [action], one of the shortcut actions. */
    fun intentFor(context: Context, action: String): Intent =
      Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun views(context: Context): RemoteViews =
      RemoteViews(context.packageName, R.layout.widget_ask).apply {
        BUTTONS.forEachIndexed { i, (id, action) ->
          setOnClickPendingIntent(
            id,
            PendingIntent.getActivity(
              context,
              100 + i,
              intentFor(context, action),
              PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
          )
        }
      }
  }
}
