package ir.mmd.dodota

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.test.core.app.ApplicationProvider
import ir.mmd.dodota.data.model.ChecklistEntity
import ir.mmd.dodota.data.model.ChecklistItemEntity
import ir.mmd.dodota.ui.navigation.Screen
import ir.mmd.dodota.ui.widget.ChecklistWidgetPrefs
import ir.mmd.dodota.ui.widget.ChecklistWidgetProvider
import ir.mmd.dodota.ui.widget.QuickAccessWidgetProvider
import ir.mmd.dodota.ui.widget.WidgetChecklistHelper
import ir.mmd.dodota.ui.widget.WidgetNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetUnitTest {

    @Test
    fun resolveValidRoute_mapsAllowedRoutesAndFallsBackToHome() {
        assertEquals("add_transaction?type=INCOME", WidgetNavigation.resolveValidRoute(WidgetNavigation.ROUTE_INCOME))
        assertEquals("add_transaction?type=EXPENSE", WidgetNavigation.resolveValidRoute(WidgetNavigation.ROUTE_EXPENSE))
        assertEquals(Screen.Checklists.route, WidgetNavigation.resolveValidRoute(WidgetNavigation.ROUTE_CHECKLISTS))
        assertEquals(Screen.Reminders.route, WidgetNavigation.resolveValidRoute(WidgetNavigation.ROUTE_REMINDERS))
        assertEquals(Screen.Home.route, WidgetNavigation.resolveValidRoute("unknown_route"))
        assertEquals(Screen.Home.route, WidgetNavigation.resolveValidRoute(null))
        assertEquals(Screen.Home.route, WidgetNavigation.resolveValidRoute(""))
    }

    @Test
    fun resolveTargetChecklist_respectsSelectionAndPinnedFallback() {
        val unpinned = ChecklistEntity(id = 1L, title = "سفر", isPinned = false)
        val pinned = ChecklistEntity(id = 2L, title = "خرید", isPinned = true)
        val lists = listOf(pinned, unpinned)

        // Selected exists
        assertEquals(unpinned, WidgetChecklistHelper.resolveTargetChecklist(lists, savedChecklistId = 1L))
        // Selected was deleted -> fallback to first pinned
        assertEquals(pinned, WidgetChecklistHelper.resolveTargetChecklist(lists, savedChecklistId = 99L))
        // Unconfigured -> fallback to first pinned
        assertEquals(pinned, WidgetChecklistHelper.resolveTargetChecklist(lists, savedChecklistId = -1L))
        // Only unpinned & unconfigured -> null (empty state)
        assertNull(WidgetChecklistHelper.resolveTargetChecklist(listOf(unpinned), savedChecklistId = -1L))
    }

    @Test
    fun sortChecklistItems_placesUncheckedFirstAndCheckedLast() {
        val items = listOf(
            ChecklistItemEntity(id = 1L, checklistId = 10L, text = "نان", isChecked = true),
            ChecklistItemEntity(id = 2L, checklistId = 10L, text = "شیر", isChecked = false),
            ChecklistItemEntity(id = 3L, checklistId = 10L, text = "تخم‌مرغ", isChecked = false),
            ChecklistItemEntity(id = 4L, checklistId = 10L, text = "پنیر", isChecked = true)
        )
        val sorted = WidgetChecklistHelper.sortChecklistItems(items)
        assertEquals(listOf(2L, 3L, 1L, 4L), sorted.map { it.id })
    }

    @Test
    fun checklistWidget_hidesContentAndTitleWhenPinEnabled() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val checklist = ChecklistEntity(id = 7L, title = "بودجه محرمانه", colorHex = "#10B981", isPinned = true)

        val lockedViews = ChecklistWidgetProvider.buildRemoteViews(
            context = context,
            appWidgetId = 55,
            isPinLocked = true,
            activeChecklists = listOf(checklist)
        )
        val lockedApplied = lockedViews.apply(context, null)
        assertEquals(View.GONE, lockedApplied.findViewById<View>(R.id.widget_checklist_content_container).visibility)
        assertEquals(View.VISIBLE, lockedApplied.findViewById<View>(R.id.widget_checklist_locked).visibility)

        val unlockedViews = ChecklistWidgetProvider.buildRemoteViews(
            context = context,
            appWidgetId = 55,
            isPinLocked = false,
            activeChecklists = listOf(checklist)
        )
        val unlockedApplied = unlockedViews.apply(context, null)
        assertEquals(View.VISIBLE, unlockedApplied.findViewById<View>(R.id.widget_checklist_content_container).visibility)
        assertEquals(View.GONE, unlockedApplied.findViewById<View>(R.id.widget_checklist_locked).visibility)
    }

    @Test
    fun quickAccessWidget_togglesReminderButtonByWidth() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val compactOptions = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 130)
        }
        val compactApplied = QuickAccessWidgetProvider.buildRemoteViews(context, compactOptions).apply(context, null)
        assertEquals(View.GONE, compactApplied.findViewById<View>(R.id.widget_btn_reminder).visibility)
        assertEquals(View.VISIBLE, compactApplied.findViewById<View>(R.id.widget_btn_income).visibility)
        assertEquals(View.VISIBLE, compactApplied.findViewById<View>(R.id.widget_btn_expense).visibility)
        assertEquals(View.VISIBLE, compactApplied.findViewById<View>(R.id.widget_btn_checklist).visibility)

        val wideOptions = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
        }
        val wideApplied = QuickAccessWidgetProvider.buildRemoteViews(context, wideOptions).apply(context, null)
        assertEquals(View.VISIBLE, wideApplied.findViewById<View>(R.id.widget_btn_reminder).visibility)

        ChecklistWidgetPrefs.setSelectedChecklistId(context, 404, 12L)
        assertEquals(12L, ChecklistWidgetPrefs.getSelectedChecklistId(context, 404))
        ChecklistWidgetPrefs.removeAppWidget(context, 404)
        assertEquals(-1L, ChecklistWidgetPrefs.getSelectedChecklistId(context, 404))
    }
}
