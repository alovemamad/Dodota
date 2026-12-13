package ir.mmd.dodota.ui.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.os.Binder
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.ContextCompat
import ir.mmd.dodota.R
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.data.model.ChecklistItemEntity
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class ChecklistRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ChecklistRemoteViewsFactory(applicationContext, intent)
    }
}

class ChecklistRemoteViewsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {

    private val appWidgetId: Int = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID
    )

    private var items: List<ChecklistItemEntity> = emptyList()
    private var currency: AppCurrency = AppCurrency.TOMAN

    override fun onCreate() {
        // Data is loaded in onDataSetChanged()
    }

    override fun onDataSetChanged() {
        val identityToken = Binder.clearCallingIdentity()
        try {
            runBlocking(Dispatchers.IO) {
                val prefs = UserPreferencesRepository(context).userPreferencesFlow.first()
                currency = prefs.currency
                if (prefs.isPinEnabled) {
                    items = emptyList()
                    return@runBlocking
                }

                val dao = DodotaDatabase.getDatabase(context).checklistDao()
                val activeChecklists = dao.getAllActiveChecklistsSync()
                val savedId = ChecklistWidgetPrefs.getSelectedChecklistId(context, appWidgetId)
                val targetChecklist = WidgetChecklistHelper.resolveTargetChecklist(activeChecklists, savedId)

                items = if (targetChecklist != null) {
                    WidgetChecklistHelper.sortChecklistItems(
                        dao.getItemsForChecklistSync(targetChecklist.id)
                    )
                } else {
                    emptyList()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Error loading checklist widget items", t)
            items = emptyList()
        } finally {
            Binder.restoreCallingIdentity(identityToken)
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        if (position < 0 || position >= items.size) return null
        val item = items[position]
        val row = RemoteViews(context.packageName, R.layout.widget_checklist_item)

        row.setImageViewResource(
            R.id.widget_item_check_icon,
            if (item.isChecked) R.drawable.widget_check_checked else R.drawable.widget_check_unchecked
        )

        row.setTextViewText(R.id.widget_item_text, item.text)
        row.setTextColor(
            R.id.widget_item_text,
            ContextCompat.getColor(
                context,
                if (item.isChecked) R.color.widget_text_checked else R.color.widget_text_primary
            )
        )
        row.setInt(
            R.id.widget_item_text,
            "setPaintFlags",
            if (item.isChecked) {
                Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG
            } else {
                Paint.ANTI_ALIAS_FLAG
            }
        )

        if (item.estimatedAmount > 0L) {
            row.setViewVisibility(R.id.widget_item_amount, View.VISIBLE)
            row.setTextViewText(
                R.id.widget_item_amount,
                PersianNumberFormatter.formatCurrency(item.estimatedAmount, currency)
            )
            row.setTextColor(
                R.id.widget_item_amount,
                ContextCompat.getColor(
                    context,
                    if (item.isChecked) R.color.widget_text_checked else R.color.widget_text_secondary
                )
            )
        } else {
            row.setViewVisibility(R.id.widget_item_amount, View.GONE)
        }

        val fillInIntent = Intent().apply {
            putExtra(ChecklistWidgetProvider.EXTRA_ITEM_ID, item.id)
        }
        row.setOnClickFillInIntent(R.id.widget_item_check_target, fillInIntent)

        return row
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long {
        return items.getOrNull(position)?.id ?: position.toLong()
    }

    override fun hasStableIds(): Boolean = true

    companion object {
        private const val TAG = "ChecklistRemoteViews"
    }
}
