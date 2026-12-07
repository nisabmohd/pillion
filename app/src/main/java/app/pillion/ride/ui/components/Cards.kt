package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import app.pillion.ride.ui.theme.Tints
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import app.pillion.ride.R
import app.pillion.ride.ui.theme.Alphas
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.Motion
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.withUnits
import app.pillion.ride.ui.theme.Shapes

/**
 * Home's bike card (10–16): 56 tile (white when connected), bike name, status line
 * ("● Connected · Console ready", "● Live → Right in 350 m"), chevron, optional action pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BikeCard(
    name: String,
    status: String,
    live: Boolean,
    line: String,
    onClick: (() -> Unit)?,
    @DrawableRes lineIcon: Int? = null,
    mirrorLineIcon: Boolean = false,
    action: String? = null,
    @DrawableRes actionIcon: Int? = null,
    onAction: () -> Unit = {},
    tone: Tone = if (live) Tone.Ok else Tone.None,
) {
    Column(
        Modifier.fillMaxWidth().clip(Shapes.Card).background(PillionColors.Surface1)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(Dimens.RowPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.ScreenPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap)) {
            Tile(TileContent.Icon(R.drawable.ic_bluetooth), inverted = live, size = Dimens.BikeTile, iconSize = Dimens.BikeTileIcon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.SmallGap)) {
                Text(name, style = PillionType.title, color = PillionColors.OnSurface)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(Dimens.Dot).clip(Shapes.Circle).then(
                            if (tone != Tone.None) Modifier.background(tone.color) else Modifier.border(Dimens.DotRing, PillionColors.Muted, Shapes.Circle),
                        ),
                    )
                    Text(status, style = PillionType.status, color = if (tone != Tone.None) tone.color else PillionColors.Muted)
                    if (lineIcon != null) PIcon(lineIcon, Dimens.ChipIcon, PillionColors.Muted, mirror = mirrorLineIcon)
                    else Text(SEPARATOR, style = PillionType.bodySmall, color = PillionColors.Muted)
                    Text(withUnits(line, PillionType.bodySmall), style = PillionType.bodySmall, color = PillionColors.Muted)
                }
            }
            if (onClick != null) PIcon(R.drawable.ic_chevron_right, Dimens.SmallIcon, PillionColors.Muted)
        }
        if (action != null) PillionButton(action, onAction, size = ButtonSize.Mid, icon = actionIcon)
    }
}

private const val SEPARATOR = "·"

/** 64 pill: magnifer, "Where to?", and a "Google Maps" tag on the right. */
@Composable
fun SearchPill(onClick: () -> Unit, needs: String? = null) {
    if (needs != null) {
        // Disabled (docs/STATES.md): grey bar, outline, the text says what's needed. Not tappable.
        Row(
            Modifier.fillMaxWidth().heightIn(min = Dimens.Search).clip(Shapes.Pill).background(PillionColors.Surface1)
                .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Pill)
                .semantics { disabled() }
                .padding(horizontal = Dimens.CardPadding, vertical = Dimens.InlineGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
        ) {
            PIcon(R.drawable.ic_search, Dimens.SearchIcon, PillionColors.Muted)
            Text(needs, style = PillionType.body, color = PillionColors.Muted, modifier = Modifier.weight(1f))
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.Search).clip(Shapes.Pill).background(PillionColors.Surface1)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = Dimens.CardPadding, end = Dimens.InlineGap, top = Dimens.InlineGap, bottom = Dimens.InlineGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        PIcon(R.drawable.ic_search, Dimens.SearchIcon, PillionColors.Muted)
        Text(stringResource(R.string.where_to), style = PillionType.search, color = PillionColors.Muted, modifier = Modifier.weight(1f))
        Row(
            Modifier.heightIn(min = Dimens.SearchTag).clip(Shapes.Pill).background(PillionColors.Surface2).padding(horizontal = Dimens.BlockGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
        ) {
            PIcon(R.drawable.ic_map, Dimens.ChipIcon)
            Text(stringResource(R.string.google_maps), style = PillionType.buttonSmall, color = PillionColors.OnSurface)
        }
    }
}

/** A problem on Home: outlined card, inverted tile, title + line, small white action. */
@Composable
fun Banner(@DrawableRes icon: Int, title: String, line: String, action: String, tone: Tone = Tone.Warn, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Shapes.Card).background(PillionColors.Surface1)
            .border(Dimens.Hairline, if (tone != Tone.None) tone.color.copy(alpha = Tints.Outline) else PillionColors.Surface3, Shapes.Card)
            .clickable(role = Role.Button, onClick = onAction)
            .padding(Dimens.RowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap),
    ) {
        Tile(TileContent.Icon(icon), inverted = tone == Tone.None, tone = tone)
        Column(Modifier.weight(1f)) {
            Text(title, style = PillionType.titleSmall, color = PillionColors.OnSurface)
            Text(line, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
        PillionButton(action, onAction, size = ButtonSize.Small)
    }
}

/** Two faded placeholder rows + title + one line. */
@Composable
fun EmptyState(title: String, line: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.RowGap)) {
        Faded { GhostRow(Dimens.GhostLineLong, Dimens.GhostLineShort, Shapes.groupItem(0, 2)) }
        Faded { GhostRow(Dimens.GhostLineLong * 3 / 4, Dimens.GhostLineShort * 5 / 6, Shapes.groupItem(1, 2)) }
        Spacer(Modifier.height(Dimens.TopGap))
        HeroText(title, line, center = true)
    }
}

@Composable
private fun GhostRow(titleWidth: androidx.compose.ui.unit.Dp, lineWidth: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.RowTwoLine).clip(shape).background(PillionColors.Surface1).padding(horizontal = Dimens.RowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap),
    ) {
        Box(Modifier.size(Dimens.Tile).clip(Shapes.Circle).background(PillionColors.Surface2))
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
            Box(Modifier.width(titleWidth).height(Dimens.GhostLineH).clip(Shapes.Pill).background(PillionColors.Surface2))
            Box(Modifier.width(lineWidth).height(Dimens.GhostLineH).clip(Shapes.Pill).background(PillionColors.Surface2))
        }
    }
}

/** Outlined card: small icon inline with the title, a paragraph below. */
@Composable
fun WarningCard(title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().clip(Shapes.Card).background(PillionColors.Surface1)
            .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Card).padding(Dimens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
            PIcon(R.drawable.ic_danger, Dimens.SmallIcon, PillionColors.Muted)
            Text(title, style = PillionType.titleSmall, color = PillionColors.OnSurface)
        }
        Text(text, style = PillionType.bodySmall, color = PillionColors.Muted)
    }
}

/** A bike found on the radar (04). */
data class RadarItem(val key: String, val name: String, val onClick: () -> Unit)

/** Pairing radar: 4 rings pulsing outward around an 88 inverted tile; found bikes as pills on it. */
@Composable
fun Radar(@DrawableRes icon: Int, bikes: List<RadarItem> = emptyList()) {
    val pulse = rememberInfiniteTransition(label = "radar")
    val t by pulse.animateFloat(0f, 1f, Motion.radar, label = "t")
    // Scale the whole radar to the screen: rings stay circles and the bikes stay on their rings
    // on narrow phones (fixed 370 dp rings were squeezed into ovals, 2026-12-02).
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().height(Dimens.RadarBox), contentAlignment = Alignment.Center,
    ) {
        val scale = (minOf(maxWidth, maxHeight) / Dimens.RadarBox).coerceAtMost(1f)
        Dimens.Radar.forEachIndexed { i, size ->
            val alpha = Alphas.Radar[i]
            Box(
                Modifier.requiredSize(size * scale).graphicsLayer {
                    val s = 1f + t * 0.06f
                    scaleX = s; scaleY = s
                    this.alpha = 1f - t * 0.5f
                }.border(Dimens.Hairline, PillionColors.OnSurface.copy(alpha = alpha * 2), Shapes.Circle)
                    .background(PillionColors.OnSurface.copy(alpha = alpha / 4), Shapes.Circle),
            )
        }
        Tile(TileContent.Icon(icon), inverted = true, size = Dimens.HeroTile, iconSize = Dimens.HeroIcon)
        bikes.take(Dimens.RadarSpots.size).forEachIndexed { i, bike ->
            val (x, y) = Dimens.RadarSpots[i]
            Box(Modifier.offset(x * scale, y * scale)) { RadarBike(bike.name, strongest = i == 0, onClick = bike.onClick) }
        }
    }
}

/** RadarBike: 44 pill, bluetooth icon + name; strongest = white, others outlined. */
@Composable
fun RadarBike(name: String, strongest: Boolean, onClick: () -> Unit) {
    val fg = if (strongest) PillionColors.OnPrimary else PillionColors.OnSurface
    Row(
        Modifier.heightIn(min = Dimens.ButtonMid).clip(Shapes.Pill)
            .background(if (strongest) PillionColors.OnSurface else PillionColors.Surface1)
            .border(Dimens.Hairline, if (strongest) PillionColors.OnSurface else PillionColors.Surface3, Shapes.Pill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Dimens.ChipPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) {
        PIcon(R.drawable.ic_bluetooth, Dimens.ChipIcon, fg)
        Text(name, style = PillionType.buttonSmall, color = fg)
    }
}

/** A pill text field with a lead icon (Save a place). */
@Composable
fun FieldPill(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    @DrawableRes icon: Int,
    clearDescription: String? = null,
    onDone: () -> Unit = {},
    /** Small tonal pill at the end while the field is empty (Paste). */
    action: Pair<String, () -> Unit>? = null,
    text: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.Search - Dimens.InlineGap).clip(Shapes.Field)
            .background(if (LocalInSheet.current) PillionColors.Surface2 else PillionColors.Surface1)
            .padding(start = Dimens.CardPadding, end = Dimens.InlineGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        PIcon(icon, Dimens.SmallIcon, PillionColors.Muted)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, style = PillionType.body, color = PillionColors.Muted)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = PillionType.body.copy(color = PillionColors.OnSurface),
                cursorBrush = SolidColor(PillionColors.OnSurface),
                keyboardOptions = KeyboardOptions(keyboardType = if (text) KeyboardType.Text else KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isEmpty() && action != null) {
            PillionButton(action.first, action.second, style = ButtonStyle.Tonal, size = ButtonSize.Small)
        }
        if (value.isNotEmpty() && clearDescription != null) {
            Box(
                Modifier.size(Dimens.IconButton).clip(Shapes.Circle)
                    .clickable(role = Role.Button, onClickLabel = clearDescription) { onChange("") },
                contentAlignment = Alignment.Center,
            ) { PIcon(R.drawable.ic_close, Dimens.SmallIcon, PillionColors.Muted, clearDescription) }
        }
    }
}

/** A sheet's round icon on top (Maps missing, Support): 56 inverted circle. */
@Composable
fun SheetIcon(@DrawableRes icon: Int) {
    Box(Modifier.padding(bottom = Dimens.BlockGap)) {
        Tile(TileContent.Icon(icon), inverted = true, size = Dimens.SheetTile, iconSize = Dimens.SheetTileIcon)
    }
}

/** Centred muted text over the whole width (dashboard footers). */
@Composable
fun CenterNote(text: String) = Text(
    text, style = PillionType.bodySmall, color = PillionColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
)

/** Console test (07/08): "TEST 1 OF 3 · FULL" label over [count] bars, filled up to [current]. */
@Composable
fun StepBar(label: String, count: Int, current: Int) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.HeadingInset),
        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        Text(label, style = PillionType.label, color = PillionColors.Muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.StepBarGap)) {
            repeat(count) { i ->
                Box(
                    Modifier.weight(1f).height(Dimens.StepBarH).clip(Shapes.Pill)
                        .background(if (i <= current) PillionColors.OnSurface else PillionColors.Surface3),
                )
            }
        }
    }
}

/** What [ConsoleMirror] shows: the same state the BLE sender uses, so it always matches the bike. */
sealed interface MirrorContent {
    /** Connected, no route: logo mark + "READY" + one line. */
    data class Ready(val word: String, val line: String) : MirrorContent

    /** A turn: arrow, "350" + "m", road in caps, ETA top-right. Also the test turn ("PILLION TEST"). */
    data class Turn(
        @DrawableRes val icon: Int,
        val mirrorIcon: Boolean,
        val number: String,
        val unit: String?,
        val road: String?,
        val eta: String?,
    ) : MirrorContent
}

/**
 * ConsoleMirror (01, 10, 16, 07/08/43): a black card shaped like the console screen. Caption above
 * ("On your console", "On your console now", "What you should see") is a [SectionHeader] the screen adds.
 */
@Composable
fun ConsoleMirror(content: MirrorContent, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().heightIn(min = Dimens.ConsoleMirror).clip(Shapes.Surface)
            .background(Brush.radialGradient(listOf(PillionColors.Surface2, PillionColors.Bg)))
            .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Surface)
            .padding(Dimens.CardPadding)
            .semantics(mergeDescendants = true) {},
    ) {
        when (content) {
            is MirrorContent.Ready -> Column(
                Modifier.align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap)) {
                    PIcon(R.drawable.ic_logo_mark, Dimens.MirrorMark)
                    Text(content.word, style = PillionType.numberMedium, color = PillionColors.OnSurface)
                }
                Text(content.line, style = PillionType.bodySmall, color = PillionColors.Muted, textAlign = TextAlign.Center)
            }
            is MirrorContent.Turn -> {
                if (content.eta != null) {
                    Text(content.eta, style = PillionType.numberSmall, color = PillionColors.Muted, modifier = Modifier.align(Alignment.TopEnd))
                }
                Column(
                    Modifier.align(Alignment.Center),
                    verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.ScreenPadding)) {
                        PIcon(content.icon, Dimens.MirrorArrow, mirror = content.mirrorIcon)
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Dimens.SmallGap)) {
                            if (content.number.isNotEmpty()) Text(content.number, style = PillionType.numberLarge, color = PillionColors.OnSurface)
                            if (content.unit != null) {
                                Text(content.unit, style = PillionType.number, color = PillionColors.Muted, modifier = Modifier.padding(bottom = Dimens.SmallGap))
                            }
                        }
                    }
                    if (!content.road.isNullOrBlank()) {
                        Text(content.road.uppercase(), style = PillionType.bodySmall, color = PillionColors.OnSurface, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * RoadEmpty (11): the logo's two road lines turning right, a dashed centre line and a white dot
 * (you), then a title, a line and one primary pill. Geometry is in a 200-unit box, scaled to [Dimens.RoadArt].
 */
@Composable
fun RoadEmpty(title: String, line: String, action: String, @DrawableRes icon: Int, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = Dimens.RoadArtTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(Dimens.RoadArt)) {
            val u = size.width / ROAD_BOX
            // Concentric like the logo: each line's corner radius shrinks by its inset.
            fun road(x: Float, top: Float) = androidx.compose.ui.graphics.Path().apply {
                val r = ROAD_RADIUS - (x - ROAD_LEFT)
                moveTo(x * u, ROAD_END_Y * u)
                lineTo(x * u, (top + r) * u)
                arcTo(androidx.compose.ui.geometry.Rect(x * u, top * u, (x + 2 * r) * u, (top + 2 * r) * u), 180f, 90f, false)
                lineTo(ROAD_RIGHT * u, top * u)
            }
            val solid = androidx.compose.ui.graphics.drawscope.Stroke(ROAD_WIDTH * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawPath(road(ROAD_LEFT, ROAD_OUTER_TOP), PillionColors.Surface3, style = solid)
            drawPath(road(ROAD_LEFT + ROAD_GAP, ROAD_OUTER_TOP + ROAD_GAP), PillionColors.Surface3, style = solid)
            val dash = androidx.compose.ui.graphics.drawscope.Stroke(
                DASH_WIDTH * u, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(DASH * u, DASH * u)),
            )
            val mid = ROAD_GAP / 2
            drawPath(road(ROAD_LEFT + mid, ROAD_OUTER_TOP + mid), PillionColors.Muted, style = dash)
            drawCircle(PillionColors.OnSurface, DOT * u, androidx.compose.ui.geometry.Offset((ROAD_LEFT + mid) * u, DOT_Y * u))
        }
        Text(title, style = PillionType.titleSmall, color = PillionColors.OnSurface, textAlign = TextAlign.Center)
        Text(line, style = PillionType.bodySmall, color = PillionColors.Muted, textAlign = TextAlign.Center)
        PillionButton(action, onAction, style = ButtonStyle.Tonal, size = ButtonSize.Small, icon = icon)
    }
}

// Road geometry in a 200-unit box (from 11-home-first-run.png).
private const val ROAD_BOX = 200f
private const val ROAD_LEFT = 10f
private const val ROAD_RIGHT = 195f
private const val ROAD_OUTER_TOP = 8f
private const val ROAD_GAP = 70f
private const val ROAD_END_Y = 182f
private const val ROAD_RADIUS = 114f
private const val ROAD_WIDTH = 10f
private const val DASH_WIDTH = 4f
private const val DASH = 10f
private const val DOT = 8f
private const val DOT_Y = 160f

/** DisabledArea: things that need the bike, at 32% and not tappable while it isn't usable (docs/STATES.md). */
@Composable
fun DisabledArea(disabled: Boolean, content: @Composable () -> Unit) {
    if (!disabled) return content()
    Box(
        Modifier.alpha(Tints.Disabled).semantics { disabled() }.pointerInput(Unit) {
            awaitPointerEventScope {
                // Eat only the finger-up, so taps never reach the controls but drags still scroll the page.
                while (true) {
                    awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes
                        .forEach { if (it.changedToUp()) it.consume() }
                }
            }
        },
    ) { content() }
}
