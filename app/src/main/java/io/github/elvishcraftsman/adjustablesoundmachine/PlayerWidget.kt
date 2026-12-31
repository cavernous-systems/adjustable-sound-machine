package io.github.elvishcraftsman.adjustablesoundmachine

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews

/** Home screen widget: the current sound, play or pause, and next. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
    }

    companion object {
        fun component(context: Context) = ComponentName(context, PlayerWidget::class.java)

        fun refresh(context: Context) {
            // Missing on the few devices without home screen widgets.
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.updateAppWidget(component(context), views(context))
        }

        private fun views(context: Context): RemoteViews {
            val state = context.store.state.value
            val status = when {
                !state.playing -> R.string.status_paused
                state.cycling -> R.string.status_cycling
                else -> R.string.status_playing
            }
            return RemoteViews(context.packageName, R.layout.player_widget).apply {
                setTextViewText(R.id.widget_title, state.current.name)
                setTextViewText(R.id.widget_status, context.getString(status))
                setImageViewResource(
                    R.id.widget_play, if (state.playing) R.drawable.ic_pause else R.drawable.ic_play
                )
                setContentDescription(
                    R.id.widget_play, context.getString(if (state.playing) R.string.pause else R.string.play)
                )
                setOnClickPendingIntent(
                    R.id.widget_play, PlaybackService.pending(context, PlaybackService.ACTION_TOGGLE)
                )
                setOnClickPendingIntent(
                    R.id.widget_next, PlaybackService.pending(context, PlaybackService.ACTION_NEXT)
                )
                setOnClickPendingIntent(R.id.widget_root, PlaybackService.openApp(context))
            }
        }
    }
}
