package ir.mmd.dodota.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.Log
import ir.mmd.dodota.MainActivity
import ir.mmd.dodota.data.model.ChecklistEntity
import ir.mmd.dodota.data.model.ChecklistItemEntity
import ir.mmd.dodota.ui.navigation.Screen

object WidgetNavigation {
    const val EXTRA_WIDGET_ROUTE = "widget_route"

    val ROUTE_INCOME: String = Screen.AddTransaction.createRoute("INCOME")
    val ROUTE_EXPENSE: String = Screen.AddTransaction.createRoute("EXPENSE")
    val ROUTE_CHECKLISTS: String = Screen.Checklists.route
    val ROUTE_REMINDERS: String = Screen.Reminders.route
    val ROUTE_HOME: String = Screen.Home.route

    private val ALLOWED_ROUTES: Set<String> = setOf(
        ROUTE_INCOME,
        ROUTE_EXPENSE,
        ROUTE_CHECKLISTS,
        ROUTE_REMINDERS,
        ROUTE_HOME
    )

    fun resolveValidRoute(rawRoute: String?): String {
        val candidate = rawRoute?.trim().orEmpty()
        return if (candidate in ALLOWED_ROUTES) candidate else ROUTE_HOME
    }

    fun buildLaunchPendingIntent(
        context: Context,
        route: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_WIDGET_ROUTE, resolveValidRoute(route))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object ChecklistWidgetPrefs {
    private const val PREFS_NAME = "dodota_checklist_widget_prefs"
    private const val KEY_PREFIX = "checklist_id_"

    fun getSelectedChecklistId(context: Context, appWidgetId: Int): Long {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return -1L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("$KEY_PREFIX$appWidgetId", -1L)
    }

    fun setSelectedChecklistId(context: Context, appWidgetId: Int, checklistId: Long) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("$KEY_PREFIX$appWidgetId", checklistId)
            .apply()
    }

    fun removeAppWidget(context: Context, appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_PREFIX$appWidgetId")
            .apply()
    }
}

object WidgetChecklistHelper {
    fun resolveTargetChecklist(
        activeChecklists: List<ChecklistEntity>,
        savedChecklistId: Long
    ): ChecklistEntity? {
        if (activeChecklists.isEmpty()) return null
        if (savedChecklistId > 0L) {
            activeChecklists.firstOrNull { it.id == savedChecklistId }?.let { return it }
        }
        return activeChecklists.firstOrNull { it.isPinned }
    }

    fun sortChecklistItems(items: List<ChecklistItemEntity>): List<ChecklistItemEntity> {
        return items.sortedWith(
            compareBy<ChecklistItemEntity> { it.isChecked }
                .thenBy { it.id }
        )
    }

    fun parseColorSafe(colorHex: String?, fallbackColor: Int): Int {
        val raw = colorHex?.trim().orEmpty()
        if (raw.isEmpty()) return fallbackColor
        return try {
            Color.parseColor(raw)
        } catch (_: IllegalArgumentException) {
            fallbackColor
        }
    }
}

object WidgetUpdater {
    private const val TAG = "WidgetUpdater"

    fun refreshChecklistWidgets(context: Context) {
        val appContext = context.applicationContext ?: context
        try {
            val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
            val ids = appWidgetManager.getAppWidgetIds(
                ComponentName(appContext, ChecklistWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            ChecklistWidgetProvider.refreshWidgetsAsync(appContext, appWidgetManager, ids)
        } catch (t: Throwable) {
            Log.w(TAG, "Skipped checklist widget refresh", t)
        }
    }

    fun refreshQuickAccessWidgets(context: Context) {
        val appContext = context.applicationContext ?: context
        try {
            val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return
            val ids = appWidgetManager.getAppWidgetIds(
                ComponentName(appContext, QuickAccessWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            ids.forEach { id ->
                QuickAccessWidgetProvider.updateAppWidget(appContext, appWidgetManager, id)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Skipped quick access widget refresh", t)
        }
    }

    fun refreshAllWidgets(context: Context) {
        refreshQuickAccessWidgets(context)
        refreshChecklistWidgets(context)
    }
}
