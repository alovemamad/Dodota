package ir.mmd.dodota.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import ir.mmd.dodota.R

class QuickAccessWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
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

    companion object {
        private const val REQUEST_INCOME = 1001
        private const val REQUEST_EXPENSE = 1002
        private const val REQUEST_CHECKLIST = 1003
        private const val REQUEST_REMINDER = 1004
        private const val MIN_WIDTH_FOR_FOURTH_BUTTON_DP = 210

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle = appWidgetManager.getAppWidgetOptions(appWidgetId) ?: Bundle()
        ) {
            val views = buildRemoteViews(context, options)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        internal fun buildRemoteViews(
            context: Context,
            options: Bundle = Bundle()
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_access)

            views.setOnClickPendingIntent(
                R.id.widget_btn_income,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_INCOME,
                    requestCode = REQUEST_INCOME
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_expense,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_EXPENSE,
                    requestCode = REQUEST_EXPENSE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_checklist,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_CHECKLISTS,
                    requestCode = REQUEST_CHECKLIST
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_reminder,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_REMINDERS,
                    requestCode = REQUEST_REMINDER
                )
            )

            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val showReminderButton = minWidthDp >= MIN_WIDTH_FOR_FOURTH_BUTTON_DP
            views.setViewVisibility(
                R.id.widget_btn_reminder,
                if (showReminderButton) View.VISIBLE else View.GONE
            )

            return views
        }
    }
}
