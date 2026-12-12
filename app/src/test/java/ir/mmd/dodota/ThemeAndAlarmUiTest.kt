package ir.mmd.dodota

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.data.model.AppDesignMode
import ir.mmd.dodota.data.model.AppThemeMode
import ir.mmd.dodota.data.model.GlassAppearanceMode
import ir.mmd.dodota.data.model.GlassPrefs
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.GlassSegmented
import ir.mmd.dodota.ui.glass.GlassSwitch
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.DodotaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeAndAlarmUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun alarmDialog_displaysBothStopAndSnoozeButtons_inGlassAndClassic() {
        val configs = listOf(
            UserPreferences(
                designMode = AppDesignMode.LIQUID_GLASS,
                glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark)
            ),
            UserPreferences(
                designMode = AppDesignMode.LIQUID_GLASS,
                glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Light)
            ),
            UserPreferences(
                designMode = AppDesignMode.CLASSIC,
                themeMode = AppThemeMode.VIP_RED
            )
        )

        var activePrefs by mutableStateOf(configs.first())
        var stopClicks by mutableIntStateOf(0)
        var snoozeClicks by mutableIntStateOf(0)

        composeRule.setContent {
            DodotaTheme(userPreferences = activePrefs) {
                DodotaAlertDialog(
                    onDismissRequest = {},
                    title = { Text("زنگ یادآور دودوتا") },
                    text = { Text("پرداخت قسط") },
                    confirmButton = {
                        Button(
                            onClick = { stopClicks++ },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("stop_alarm_button")
                        ) {
                            Text("ساکتش کن")
                        }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = { snoozeClicks++ },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (Glass.active) Glass.colors.label else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("snooze_alarm_button")
                        ) {
                            Text("تعویق ۱۰ دقیقه")
                        }
                    }
                )
            }
        }

        configs.forEachIndexed { idx, prefs ->
            activePrefs = prefs
            composeRule.waitForIdle()

            val stopNode = composeRule.onNodeWithTag("stop_alarm_button")
            val snoozeNode = composeRule.onNodeWithTag("snooze_alarm_button")

            stopNode.assertIsDisplayed()
            snoozeNode.assertIsDisplayed()

            val stopBounds = stopNode.getBoundsInRoot()
            val snoozeBounds = snoozeNode.getBoundsInRoot()

            assertTrue("Stop button width should be > 0 for config $idx", stopBounds.right > stopBounds.left)
            assertTrue("Stop button height should be >= 48dp for config $idx", stopBounds.bottom - stopBounds.top >= 47.dp)
            assertTrue("Snooze button width should be > 0 for config $idx", snoozeBounds.right > snoozeBounds.left)
            assertTrue("Snooze button height should be >= 48dp for config $idx", snoozeBounds.bottom - snoozeBounds.top >= 47.dp)

            stopNode.performClick()
            snoozeNode.performClick()
            composeRule.waitForIdle()

            assertEquals(idx + 1, stopClicks)
            assertEquals(idx + 1, snoozeClicks)
        }
    }

    @Test
    fun themeContentColor_neverBlackOnDarkThemesAndCards() {
        val darkCases = listOf(
            UserPreferences(
                designMode = AppDesignMode.LIQUID_GLASS,
                glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark)
            ) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.VIP_RED) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.DARK) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.BLUBANK) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.EMERALD) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.SUNSET) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.GOLD) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.PURPLE) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.BLACK) to true,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.SYSTEM) to true
        )

        var currentCase by mutableStateOf(darkCases.first())
        var scaffoldContentColor = Color.Black
        var cardContentColor = Color.Black

        composeRule.setContent {
            val (prefs, sysDark) = currentCase
            DodotaTheme(userPreferences = prefs, darkTheme = sysDark) {
                Scaffold(
                    containerColor = glassPageContainerColor(),
                    contentColor = glassPageContentColor()
                ) { _ ->
                    scaffoldContentColor = LocalContentColor.current
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        cardContentColor = LocalContentColor.current
                        Text("متن نمونه داخل کارت")
                    }
                }
            }
        }

        darkCases.forEach { entry ->
            currentCase = entry
            composeRule.waitForIdle()
            val label = "${entry.first.designMode}/${entry.first.themeMode}"
            assertTrue(
                "Scaffold contentColor ($scaffoldContentColor) must be light on dark theme $label",
                scaffoldContentColor.luminance() > 0.5f
            )
            assertTrue(
                "GlassCard contentColor ($cardContentColor) must be light on dark theme $label",
                cardContentColor.luminance() > 0.5f
            )
        }
    }

    @Test
    fun themeContentColor_highContrastOnLightThemesAndCards() {
        val lightCases = listOf(
            UserPreferences(
                designMode = AppDesignMode.LIQUID_GLASS,
                glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Light)
            ) to false,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.LIGHT) to false,
            UserPreferences(designMode = AppDesignMode.CLASSIC, themeMode = AppThemeMode.SYSTEM) to false
        )

        var currentCase by mutableStateOf(lightCases.first())
        var scaffoldContentColor = Color.White
        var cardContentColor = Color.White

        composeRule.setContent {
            val (prefs, sysDark) = currentCase
            DodotaTheme(userPreferences = prefs, darkTheme = sysDark) {
                Scaffold(
                    containerColor = glassPageContainerColor(),
                    contentColor = glassPageContentColor()
                ) { _ ->
                    scaffoldContentColor = LocalContentColor.current
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        cardContentColor = LocalContentColor.current
                        Text("متن نمونه روشن")
                    }
                }
            }
        }

        lightCases.forEach { entry ->
            currentCase = entry
            composeRule.waitForIdle()
            val label = "${entry.first.designMode}/${entry.first.themeMode}"
            assertTrue(
                "Scaffold contentColor ($scaffoldContentColor) must be dark on light theme $label",
                scaffoldContentColor.luminance() < 0.35f
            )
            assertTrue(
                "GlassCard contentColor ($cardContentColor) must be dark on light theme $label",
                cardContentColor.luminance() < 0.35f
            )
        }
    }

    @Test
    fun glassControls_composeWithoutCrash_inDarkAndLightGlassModes() {
        var appearance by mutableStateOf(GlassAppearanceMode.Dark)
        var switchChecked by mutableStateOf(true)
        var selectedTab by mutableIntStateOf(0)

        composeRule.setContent {
            DodotaTheme(
                userPreferences = UserPreferences(
                    designMode = AppDesignMode.LIQUID_GLASS,
                    glassPrefs = GlassPrefs(appearance = appearance)
                )
            ) {
                Column {
                    GlassSwitch(
                        checked = switchChecked,
                        onCheckedChange = { switchChecked = it }
                    )
                    GlassSegmented(
                        options = listOf("همه", "هزینه", "درآمد"),
                        selected = selectedTab,
                        onSelect = { selectedTab = it }
                    )
                    GlassChip(
                        label = "تراکنش",
                        selected = true,
                        onClick = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        appearance = GlassAppearanceMode.Light
        switchChecked = false
        selectedTab = 1
        composeRule.waitForIdle()
    }
}
