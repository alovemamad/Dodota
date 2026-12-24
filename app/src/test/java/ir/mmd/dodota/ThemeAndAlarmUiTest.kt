package ir.mmd.dodota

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.data.model.GlassAppearanceMode
import ir.mmd.dodota.data.model.GlassMaterial
import ir.mmd.dodota.data.model.GlassPrefs
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.GlassPageBar
import ir.mmd.dodota.ui.glass.GlassRow
import ir.mmd.dodota.ui.glass.GlassSearchState
import ir.mmd.dodota.ui.glass.GlassSegmented
import ir.mmd.dodota.ui.glass.GlassSwitch
import ir.mmd.dodota.ui.glass.GlassTabBar
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.navigation.BottomNavItem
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
    fun alarmDialog_displaysBothStopAndSnoozeButtons_inAllGlassModes() {
        val configs = listOf(
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark)),
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Light)),
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark, material = GlassMaterial.Tinted))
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
                                contentColor = Glass.colors.label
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
    fun themeContentColor_neverBlackOnDarkGlassModes() {
        val darkCases = listOf(
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark)) to true,
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark, material = GlassMaterial.Tinted)) to true,
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Automatic)) to true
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
            val label = "${entry.first.glassPrefs.appearance}/${entry.first.glassPrefs.material}"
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
    fun themeContentColor_highContrastOnLightGlassModes() {
        val lightCases = listOf(
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Light)) to false,
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Light, material = GlassMaterial.Tinted)) to false,
            UserPreferences(glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Automatic)) to false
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
            val label = "${entry.first.glassPrefs.appearance}/${entry.first.glassPrefs.material}"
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

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xhdpi")
    fun largeFontScale_clampsCombinedScaleAndRendersGlassChromeCleanly() {
        var observedDensityFontScale = 0f
        val appScale = 1.35f
        val systemScale = 1.30f

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = base.density, fontScale = systemScale)) {
                DodotaTheme(
                    userPreferences = UserPreferences(
                        fontScale = appScale,
                        glassPrefs = GlassPrefs(appearance = GlassAppearanceMode.Dark)
                    )
                ) {
                    observedDensityFontScale = LocalDensity.current.fontScale
                    Column(Modifier.fillMaxWidth()) {
                        GlassPageBar(title = "تنظیمات برنامه", onBack = {})
                        GlassSegmented(
                            options = listOf("خودکار", "روشن", "تاریک"),
                            selected = 2,
                            onSelect = {}
                        )
                        GlassRow(
                            title = "فونت و اندازه نوشته",
                            subtitle = "اندازه بزرگ برای خوانایی بهتر",
                            value = "وزیرمتن ۱۳۵٪",
                            chevron = true,
                            onClick = {}
                        )
                        GlassTabBar(
                            tabs = BottomNavItem.entries,
                            current = BottomNavItem.HOME,
                            onSelect = {},
                            backdrop = null,
                            minimized = false,
                            onExpand = {},
                            search = GlassSearchState(),
                            onOpenSearch = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        assertTrue(
            "Combined effective font scale must be capped <= 1.43f, was ${observedDensityFontScale * appScale}",
            observedDensityFontScale * appScale <= 1.43f
        )
        composeRule.onNodeWithText("تنظیمات برنامه").assertIsDisplayed()
        composeRule.onNodeWithText("تاریک").assertIsDisplayed()
        composeRule.onNodeWithText("فونت و اندازه نوشته").assertIsDisplayed()
        composeRule.onNodeWithText("وزیرمتن ۱۳۵٪").assertIsDisplayed()
    }
}
