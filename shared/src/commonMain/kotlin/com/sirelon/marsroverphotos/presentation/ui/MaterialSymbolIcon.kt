package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.shared.resources.material_symbols_outlined
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.Font as ResourceFont

/**
 * Material Symbols icon names used in the app.
 * These names correspond to ligatures in the Material Symbols font.
 *
 * @see <a href="https://fonts.google.com/icons">Material Symbols</a>
 */
enum class MaterialSymbol(val iconName: String) {
    Favorite("favorite"),
    Save("save"),
    Share("share"),
    Wallpaper("wallpaper"),
    Visibility("visibility"),
    ZoomIn("zoom_in"),
    Autorenew("autorenew"),
    Info("info"),
    LocalFireDepartment("local_fire_department"),
    ViewCarousel("view_carousel"),
    ViewList("view_list"),
    GridView("grid_view"),
    ArrowBack("arrow_back"),
    Rocket("rocket_launch"),
    FlightLand("flight_land"),
    Flight("flight"),
    Star("star"),
    Flag("flag"),
    CameraAlt("photo_camera"),
    Error("error"),
    CheckCircle("check_circle"),
    Close("close"),
    ExpandMore("expand_more"),
    Tune("tune"),
    PrivacyTip("privacy_tip"),
    Delete("delete"),
    Public("public"),
    ChevronRight("chevron_right"),
    Reviews("reviews"),
    Collections("collections"),
    Schedule("schedule"),
    CalendarMonth("calendar_month"),
    Event("event"),
    Search("search"),
    BugReport("bug_report"),
    ManageSearch("manage_search"),
    Devices("devices"),
    CloudOff("cloud_off"),
    Explore("explore"),
    Palette("palette"),
    Widgets("widgets"),
    Notifications("notifications"),
    NewReleases("new_releases"),
    Leaderboard("leaderboard"),
    SwipeDown("swipe_down"),
    // Dig
    Style("style"),
    Swipe("swipe"),
    Undo("undo"),
    // Support the developer
    VolunteerActivism("volunteer_activism"),
    Coffee("coffee"),
    LunchDining("lunch_dining"),
    DinnerDining("dinner_dining"),
    Celebration("celebration"),
    Restore("restore"),
    SystemUpdate("system_update"),
    Campaign("campaign"),
    AccessibilityNew("accessibility_new"),
}

/**
 * Resolves a Material Symbols ligature name (`"rocket_launch"`) to a known [MaterialSymbol].
 *
 * Returns [default] when the name is null, blank, or not one this build knows about. Content that
 * names its own icon — release notes, fetched from Firestore — can reference any symbol on
 * fonts.google.com/icons, including ones absent from [MaterialSymbol]. Passing such a name straight
 * to the font is not an option: an unknown ligature renders as its *literal text*, and glyph
 * availability cannot be queried, so this whitelist is what keeps `"rocket_lanuch"` from shipping as
 * visible garbage. Adding a symbol to [MaterialSymbol] is a one-line change in the next build.
 */
fun materialSymbolOrDefault(
    iconName: String?,
    default: MaterialSymbol = MaterialSymbol.Star,
): MaterialSymbol = MaterialSymbol.entries
    .firstOrNull { it.iconName.equals(iconName, ignoreCase = true) }
    ?: default

/**
 * Displays a Material Symbol icon using the Material Symbols font.
 *
 * The icon is rendered using font ligatures - the [symbol] name is converted
 * to the corresponding icon glyph by the font.
 *
 * @param symbol The icon to display from [MaterialSymbol] enum
 * @param contentDescription What a screen reader says for the icon. Null for an icon that sits
 *   beside its own text label or is decoration: it then stays silent. The name of the glyph is
 *   never read out.
 * @param modifier Modifier to be applied to the icon
 * @param tint Color to tint the icon
 * @param size Size of the icon (default 24.dp)
 * @param filled Whether to show the filled variant (true) or outlined (false).
 *               On platforms without font-variation support, this falls back to a heavier weight.
 * @param weight Font weight from 100 to 700 (default 400)
 */
@Composable
fun MaterialSymbolIcon(
    symbol: MaterialSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = AppSize.iconDefault,
    filled: Boolean = false,
    weight: Int = 400
) {
    val fontFamily = materialSymbolsFontFamily(filled = filled, weight = weight)

    val fontSize = size.value.sp

    Box(
        // The glyph is a ligature: the Text below holds the name of the icon ("arrow_back"), which
        // a screen reader must not read out. The icon speaks only through its description.
        modifier = modifier.size(size).clearAndSetSemantics {
            if (contentDescription != null) {
                this.contentDescription = contentDescription
                role = Role.Image
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol.iconName,
            modifier = Modifier.wrapContentSize(unbounded = true),
            color = tint,
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = fontSize,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = LocalTextStyle.current.copy(
                platformStyle = null
            ),
        )
    }
}

/**
 * Resolve the Material Symbols font family from Compose resources.
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
private fun materialSymbolsFontFamily(
    filled: Boolean,
    weight: Int
): FontFamily {
    val fontWeight = FontWeight(weight.coerceIn(100, 700))
    return FontFamily(
        ResourceFont(
            Res.font.material_symbols_outlined,
            weight = fontWeight,
            variationSettings = FontVariation.Settings(
                FontVariation.Setting("FILL", if (filled) 1f else 0f),
                FontVariation.Setting("wght", weight.toFloat()),
                FontVariation.Setting("opsz", 24f),
            ),
        )
    )
}
