package ir.mmd.dodota.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import ir.mmd.dodota.R
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.model.ChecklistEntity
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ChecklistWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE_ITEM) {
            val itemId = intent.getLongExtra(EXTRA_ITEM_ID, -1L)
            if (itemId <= 0L) return
            val appContext = context.applicationContext ?: context
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = UserPreferencesRepository(appContext).userPreferencesFlow.first()
                    if (!prefs.isPinEnabled) {
                        val dao = DodotaDatabase.getDatabase(appContext).checklistDao()
                        val item = dao.getChecklistItemById(itemId)
                        if (item != null) {
                            dao.toggleItemChecked(itemId, !item.isChecked)
                            val manager = AppWidgetManager.getInstance(appContext) ?: return@launch
                            val ids = manager.getAppWidgetIds(
                                ComponentName(appContext, ChecklistWidgetProvider::class.java)
                            )
                            if (ids.isNotEmpty()) {
                                manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_checklist_list)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed toggling checklist item $itemId from widget", t)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateAllWidgetsSuspend(appContext, appWidgetManager, appWidgetIds)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed updating checklist widgets", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            ChecklistWidgetPrefs.removeAppWidget(context, appWidgetId)
        }
    }

    companion object {
        private const val TAG = "ChecklistWidgetProvider"
        const val ACTION_TOGGLE_ITEM = "ir.mmd.dodota.widget.ACTION_CHECKLIST_TOGGLE_ITEM"
        const val EXTRA_ITEM_ID = "itemId"

        private const val REQUEST_OPEN_CHECKLISTS_TITLE = 2001
        private const val REQUEST_OPEN_CHECKLISTS_ADD = 2002
        private const val REQUEST_OPEN_CHECKLISTS_EMPTY = 2003
        private const val REQUEST_OPEN_CHECKLISTS_LOCKED = 2004
        private const val REQUEST_TOGGLE_TEMPLATE = 2005

        fun refreshWidgetsAsync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val appContext = context.applicationContext ?: context
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    updateAllWidgetsSuspend(appContext, appWidgetManager, appWidgetIds)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed async refresh of checklist widgets", t)
                }
            }
        }

        suspend fun updateSingleWidgetSuspend(context: Context, appWidgetId: Int) {
            val appContext = context.applicationContext ?: context
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            updateAllWidgetsSuspend(appContext, manager, intArrayOf(appWidgetId))
        }

        suspend fun updateAllWidgetsSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            if (appWidgetIds.isEmpty()) return
            val prefs = UserPreferencesRepository(context).userPreferencesFlow.first()
            val activeChecklists = if (prefs.isPinEnabled) {
                emptyList()
            } else {
                DodotaDatabase.getDatabase(context).checklistDao().getAllActiveChecklistsSync()
            }

            for (appWidgetId in appWidgetIds) {
                val views = buildRemoteViews(
                    context = context,
                    appWidgetId = appWidgetId,
                    isPinLocked = prefs.isPinEnabled,
                    activeChecklists = activeChecklists
                )
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_checklist_list)
        }

        internal fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            isPinLocked: Boolean,
            activeChecklists: List<ChecklistEntity>
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_checklist)
            val defaultTitleColor = ContextCompat.getColor(context, R.color.widget_text_primary)
            val defaultTitle = context.getString(R.string.widget_checklist_default_title)

            views.setOnClickPendingIntent(
                R.id.widget_checklist_title,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_CHECKLISTS,
                    requestCode = REQUEST_OPEN_CHECKLISTS_TITLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_checklist_add_btn,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_CHECKLISTS,
                    requestCode = REQUEST_OPEN_CHECKLISTS_ADD
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_checklist_empty,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_CHECKLISTS,
                    requestCode = REQUEST_OPEN_CHECKLISTS_EMPTY
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_checklist_locked,
                WidgetNavigation.buildLaunchPendingIntent(
                    context = context,
                    route = WidgetNavigation.ROUTE_CHECKLISTS,
                    requestCode = REQUEST_OPEN_CHECKLISTS_LOCKED
                )
            )

            if (isPinLocked) {
                views.setTextViewText(R.id.widget_checklist_title, defaultTitle)
                views.setTextColor(R.id.widget_checklist_title, defaultTitleColor)
                views.setViewVisibility(R.id.widget_checklist_content_container, View.GONE)
                views.setViewVisibility(R.id.widget_checklist_locked, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_checklist_locked,
                    context.getString(R.string.widget_pin_locked_message)
                )
                return views
            }

            views.setViewVisibility(R.id.widget_checklist_locked, View.GONE)
            views.setViewVisibility(R.id.widget_checklist_content_container, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_checklist_empty,
                context.getString(R.string.widget_checklist_empty)
            )

            val savedChecklistId = ChecklistWidgetPrefs.getSelectedChecklistId(context, appWidgetId)
            val targetChecklist = WidgetChecklistHelper.resolveTargetChecklist(activeChecklists, savedChecklistId)

            if (targetChecklist != null) {
                views.setTextViewText(R.id.widget_checklist_title, targetChecklist.title)
                views.setTextColor(
                    R.id.widget_checklist_title,
                    WidgetChecklistHelper.parseColorSafe(targetChecklist.colorHex, defaultTitleColor)
                )
            } else {
                views.setTextViewText(R.id.widget_checklist_title, defaultTitle)
                views.setTextColor(R.id.widget_checklist_title, defaultTitleColor)
            }

            val serviceIntent = Intent(context, ChecklistRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_checklist_list, serviceIntent)
            views.setEmptyView(R.id.widget_checklist_list, R.id.widget_checklist_empty)

            val toggleIntent = Intent(context, ChecklistWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_ITEM
            }
            val templateFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val toggleTemplatePendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_TOGGLE_TEMPLATE,
                toggleIntent,
                templateFlags
            )
            views.setPendingIntentTemplate(R.id.widget_checklist_list, toggleTemplatePendingIntent)

            return views
        }
    }
}
