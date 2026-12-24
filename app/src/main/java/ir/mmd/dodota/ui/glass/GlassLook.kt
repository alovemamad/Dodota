package ir.mmd.dodota.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.GlassAppearanceMode
import ir.mmd.dodota.data.model.GlassMaterial
import ir.mmd.dodota.data.model.GlassPrefs
import ir.mmd.dodota.data.model.GlassTint
import ir.mmd.dodota.data.model.GlassWallpaper

@Composable
fun glassWallpaperName(kind: GlassWallpaper): String = stringResource(kind.titleRes)

@Composable
private fun tintName(tint: GlassTint): String = stringResource(tint.titleRes)

@Composable
fun GlassDesignPreview() {
    val dark = Glass.colors.dark
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawGlassWallpaper(GlassWallpaper.Lagoon, dark) },
    ) {
        val ink = if (dark) Color.White.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.78f)
        val glassBit = if (dark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.68f)
        val chromeBit = if (dark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.85f)
        Bit(0.10f, 0.10f, 0.42f, 0.06f, ink, 3.dp)
        Bit(0.08f, 0.22f, 0.84f, 0.26f, glassBit, 12.dp)
        Bit(0.08f, 0.53f, 0.40f, 0.18f, glassBit, 10.dp)
        Bit(0.52f, 0.53f, 0.40f, 0.18f, glassBit, 10.dp)
        Bit(0.08f, 0.82f, 0.62f, 0.11f, chromeBit, 12.dp)
        Bit(0.74f, 0.82f, 0.18f, 0.11f, chromeBit, 12.dp)
    }
}

@Composable
fun GlassAppearanceSection(
    prefs: GlassPrefs,
    onUpdatePrefs: ((GlassPrefs) -> GlassPrefs) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (prefs.appearance) {
        GlassAppearanceMode.Automatic -> systemDark
        GlassAppearanceMode.Light -> false
        GlassAppearanceMode.Dark -> true
    }
    GlassSectionHeader(stringResource(R.string.glass_appearance_header))
    GlassGroup {
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(42.dp, Alignment.CenterHorizontally),
        ) {
            LookChoice(stringResource(R.string.glass_appearance_light), selected = !dark, darkPreview = false) {
                onUpdatePrefs { it.copy(appearance = GlassAppearanceMode.Light) }
            }
            LookChoice(stringResource(R.string.glass_appearance_dark), selected = dark, darkPreview = true) {
                onUpdatePrefs { it.copy(appearance = GlassAppearanceMode.Dark) }
            }
        }
        GlassSwitchRow(
            title = stringResource(R.string.glass_appearance_auto),
            checked = prefs.appearance == GlassAppearanceMode.Automatic,
            onCheckedChange = { on ->
                onUpdatePrefs {
                    it.copy(
                        appearance = if (on) GlassAppearanceMode.Automatic
                        else if (dark) GlassAppearanceMode.Dark else GlassAppearanceMode.Light,
                    )
                }
            },
            modifier = Modifier.testTag("glass_auto_appearance_switch"),
        )
    }
}

@Composable
private fun PreviewChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val c = Glass.colors
    Column(
        modifier.selectable(selected, remember { MutableInteractionSource() }, null, true, Role.RadioButton, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        preview()
        Text(label, style = GlassType.footnote().copy(fontWeight = FontWeight.Medium), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        GlassRadio(selected)
    }
}

private fun Modifier.choiceRing(selected: Boolean, c: GlassColors, shape: Shape): Modifier =
    border(if (selected) 2.dp else 0.5.dp, if (selected) c.tint else c.separator, shape)

@Composable
private fun LookChoice(label: String, selected: Boolean, darkPreview: Boolean, onClick: () -> Unit) {
    val c = Glass.colors
    val shape = RoundedCornerShape(14.dp)
    PreviewChoice(label, selected, onClick) {
        Box(
            Modifier
                .size(width = 68.dp, height = 122.dp)
                .choiceRing(selected, c, shape)
                .padding(if (selected) 2.dp else 0.5.dp)
                .clip(shape)
                .background(if (darkPreview) Color.Black else Color(0xFFF2F2F7)),
        ) {
            val bar = if (darkPreview) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.75f)
            val card = if (darkPreview) Color(0xFF1C1C1E) else Color.White
            val glass = if (darkPreview) Color(0xCC505054) else Color(0xE6FFFFFF)
            Bit(0.12f, 0.12f, 0.46f, 0.05f, bar, 3.dp)
            Bit(0.09f, 0.26f, 0.82f, 0.24f, card, 8.dp)
            Bit(0.09f, 0.55f, 0.82f, 0.16f, card, 8.dp)
            Bit(0.09f, 0.85f, 0.64f, 0.09f, glass, 10.dp)
            Bit(0.75f, 0.85f, 0.16f, 0.09f, glass, 10.dp)
        }
    }
}

@Composable
private fun BoxScope.Bit(x: Float, y: Float, w: Float, h: Float, color: Color, radius: Dp) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRoundRect(
                    color,
                    topLeft = Offset(size.width * x, size.height * y),
                    size = Size(size.width * w, size.height * h),
                    cornerRadius = CornerRadius(radius.toPx()),
                )
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlassLookSection(
    prefs: GlassPrefs,
    onUpdatePrefs: ((GlassPrefs) -> GlassPrefs) -> Unit,
) {
    val c = Glass.colors

    GlassSectionHeader(stringResource(R.string.glass_material_header))
    GlassGroup {
        Row(
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        ) {
            MaterialChoice(GlassMaterial.Clear, stringResource(R.string.glass_material_clear), prefs.material == GlassMaterial.Clear) {
                onUpdatePrefs { it.copy(material = GlassMaterial.Clear) }
            }
            MaterialChoice(GlassMaterial.Tinted, stringResource(R.string.glass_material_tinted), prefs.material == GlassMaterial.Tinted) {
                onUpdatePrefs { it.copy(material = GlassMaterial.Tinted) }
            }
        }
    }
    GlassFooter(stringResource(R.string.glass_material_footer))

    Spacer(Modifier.height(16.dp))
    GlassGroup {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
            Text(stringResource(R.string.glass_accent_label), style = GlassType.body(), color = c.label)
            Spacer(Modifier.height(12.dp))
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassTint.entries.forEach { tint ->
                    val color = IosColors.tint(tint, c.dark)
                    val on = prefs.tint == tint
                    val name = tintName(tint)
                    Box(
                        Modifier
                            .size(36.dp)
                            .then(if (on) Modifier.border(2.5.dp, color, CircleShape) else Modifier)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(color)
                            .testTag("glass_tint_${tint.name.lowercase()}")
                            .semantics { contentDescription = name }
                            .selectable(on, remember { MutableInteractionSource() }, null, true, Role.RadioButton) {
                                onUpdatePrefs { it.copy(tint = tint) }
                            },
                    )
                }
            }
        }
        GlassListRow(
            title = stringResource(R.string.glass_wallpaper_label),
            options = GlassWallpaper.entries.map { it to glassWallpaperName(it) },
            selected = prefs.wallpaper,
            enabled = true,
            modifier = Modifier.testTag("glass_wallpaper_picker"),
            onSelected = { v -> onUpdatePrefs { it.copy(wallpaper = v) } },
        )
    }

    Spacer(Modifier.height(16.dp))
    GlassGroup {
        GlassSwitchRow(
            title = stringResource(R.string.glass_switch_lists),
            checked = prefs.glassLists,
            enabled = !prefs.reduceTransparency,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(glassLists = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_switch_shrink_bar),
            checked = prefs.shrinkTabBar,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(shrinkTabBar = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_switch_motion),
            subtitle = stringResource(R.string.glass_switch_motion_sub),
            checked = prefs.motionHighlights,
            enabled = !prefs.reduceTransparency,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(motionHighlights = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_switch_reduce_transparency),
            checked = prefs.reduceTransparency,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(reduceTransparency = v) } },
        )
    }
    GlassFooter(stringResource(R.string.glass_transparency_footer))

    GlassSectionHeader(stringResource(R.string.glass_home_components_header))
    GlassGroup {
        GlassSwitchRow(
            title = stringResource(R.string.glass_home_gauges),
            checked = prefs.homeGauges,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(homeGauges = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_home_sparklines),
            checked = prefs.homeSparklines,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(homeSparklines = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_home_accounts_strip),
            checked = prefs.homeAccountsStrip,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(homeAccountsStrip = v) } },
        )
        GlassSwitchRow(
            title = stringResource(R.string.glass_home_tools_grid),
            checked = prefs.homeToolsGrid,
            onCheckedChange = { v -> onUpdatePrefs { it.copy(homeToolsGrid = v) } },
        )
    }
}

private val Photo = Brush.linearGradient(
    0f to Color(0xFFFF8D28),
    0.35f to Color(0xFFFF2D55),
    0.68f to Color(0xFF6155F5),
    1f to Color(0xFF00C3D0),
)

@Composable
private fun MaterialChoice(kind: GlassMaterial, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Glass.colors
    val shape = RoundedCornerShape(16.dp)
    val tinted = kind == GlassMaterial.Tinted
    PreviewChoice(label, selected, onClick) {
        Box(
            Modifier
                .size(width = 128.dp, height = 92.dp)
                .choiceRing(selected, c, shape)
                .padding(if (selected) 2.dp else 0.5.dp)
                .clip(shape)
                .background(Photo)
                .drawBehind {
                    val stripe = 5.dp.toPx()
                    val gap = 13.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawRect(Color.White.copy(alpha = 0.28f), topLeft = Offset(x, 0f), size = Size(stripe, size.height))
                        x += gap
                    }
                },
        ) {
            val capsule = GlassShapes.capsule
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .fillMaxWidth()
                    .height(30.dp)
                    .shadow(4.dp, capsule, clip = false)
                    .clip(capsule)
                    .background(if (tinted) Color(0xD1FFFFFF) else Color(0x24FFFFFF))
                    .glassHighlight(capsule, Color.White.copy(alpha = 0.95f))
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (tinted) Color.Black.copy(alpha = 0.72f) else Color.White
                Box(Modifier.size(11.dp).clip(RoundedCornerShape(4.dp)).background(ink))
                Box(Modifier.size(11.dp).clip(CircleShape).background(ink))
                Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(ink))
            }
        }
    }
}
