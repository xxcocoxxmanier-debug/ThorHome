package com.thor.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** Héberge les widgets Android des autres applications sur l'accueil. */
object Widgets {
    private var host: AppWidgetHost? = null
    private var listeners = 0

    fun host(context: Context): AppWidgetHost =
        host ?: AppWidgetHost(context.applicationContext, 1024).also { host = it }

    fun manager(context: Context): AppWidgetManager = AppWidgetManager.getInstance(context)

    fun start(context: Context) {
        if (listeners++ == 0) runCatching { host(context).startListening() }
    }

    fun stop(context: Context) {
        if (listeners > 0 && --listeners == 0) runCatching { host(context).stopListening() }
    }

    /** Demande à Android l'autorisation d'afficher un widget (à lancer si la liaison directe échoue). */
    fun bindIntent(id: Int, context: Context, provider: android.content.ComponentName): Intent? {
        if (manager(context).bindAppWidgetIdIfAllowed(id, provider)) return null
        return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
    }

    /** Pose le widget autorisé sur l'accueil et ouvre ses réglages s'il en a. */
    fun place(activity: Activity, id: Int, page: Int, x: Int, y: Int) {
        HomeLayout.add("widget:android:$id", page, x, y)
        if (manager(activity).getAppWidgetInfo(id)?.configure != null) {
            runCatching {
                host(activity).startAppWidgetConfigureActivityForResult(activity, id, 0, 4001, Bundle())
            }
        }
    }

    fun delete(context: Context, slotId: String) {
        slotId.removePrefix("widget:android:").toIntOrNull()?.let {
            runCatching { host(context).deleteAppWidgetId(it) }
        }
    }
}
