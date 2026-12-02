package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.pillion.ride.ui.theme.Alphas
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.Motion
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.Shapes
import app.pillion.ride.ui.theme.Tints

/** Danger = filled red (Forget); DangerTonal = red text on a 16% red tint (Remove, Clear). */
enum class ButtonStyle { Primary, Tonal, Off, Danger, DangerTonal }
enum class ButtonSize(val height: Dp, val padding: Dp) {
    Large(Dimens.Button, Dimens.ButtonPadding),
    Sheet(Dimens.ButtonSheet, Dimens.ButtonPadding),
    Mid(Dimens.ButtonMid, Dimens.ButtonPadding),
    Small(Dimens.ButtonSmall, Dimens.ButtonSmallPadding),
}

/** Full pill. Primary = white/black, Tonal = surface2/white, Off = surface2/muted (not ready yet). */
@Composable
fun PillionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    size: ButtonSize = ButtonSize.Large,
    @DrawableRes icon: Int? = null,
) {
    val bg = when (style) {
        ButtonStyle.Primary -> PillionColors.OnSurface
        ButtonStyle.Tonal, ButtonStyle.Off -> if (LocalInSheet.current) PillionColors.Surface3 else PillionColors.Surface2
        ButtonStyle.Danger -> PillionColors.Error
        ButtonStyle.DangerTonal -> PillionColors.Error.copy(alpha = Tints.Fill)
    }
    val fg = when (style) {
        ButtonStyle.Primary -> PillionColors.OnPrimary
        ButtonStyle.Tonal -> PillionColors.OnSurface
        ButtonStyle.Off -> PillionColors.Muted
        ButtonStyle.Danger -> PillionColors.OnSurface
        ButtonStyle.DangerTonal -> PillionColors.Error
    }
    val text = if (size == ButtonSize.Small) PillionType.buttonSmall else PillionType.button
    Row(
        modifier.heightIn(min = size.height).clip(Shapes.Pill).background(bg)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = size.padding, vertical = Dimens.SmallGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap, Alignment.CenterHorizontally),
    ) {
        if (icon != null) PIcon(icon, Dimens.SmallIcon, fg)
        Text(label, style = text, color = fg, textAlign = TextAlign.Center)
    }
}

/** Two equal buttons 8 apart: tonal left (cancel), primary right. */
@Composable
fun ButtonPair(
    left: String,
    onLeft: () -> Unit,
    right: String,
    onRight: () -> Unit,
    size: ButtonSize = ButtonSize.Large,
    @DrawableRes leftIcon: Int? = null,
    @DrawableRes rightIcon: Int? = null,
    rightStyle: ButtonStyle = ButtonStyle.Primary,
    leftStyle: ButtonStyle = ButtonStyle.Tonal,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
        PillionButton(left, onLeft, Modifier.weight(1f), leftStyle, size, leftIcon)
        PillionButton(right, onRight, Modifier.weight(1f), rightStyle, size, rightIcon)
    }
}

/** 40 pill chip with an 18 icon. Selected = white. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Chip(label: String, @DrawableRes icon: Int, selected: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val bg = if (selected) PillionColors.OnSurface else if (LocalInSheet.current) PillionColors.Surface3 else PillionColors.Surface2
    val fg = if (selected) PillionColors.OnPrimary else PillionColors.OnSurface
    Row(
        Modifier.heightIn(min = Dimens.Chip).clip(Shapes.Pill).background(bg)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .padding(start = Dimens.ChipLead, end = Dimens.ChipPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) {
        PIcon(icon, Dimens.ChipIcon, fg)
        Text(label, style = PillionType.buttonSmall, color = fg)
    }
}

/** A row of chips that wraps. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChipRow(content: @Composable RowScope.() -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) { content() }
}

/** 52×32. On = white track + black 24 thumb; off = surface3 track + muted 16 thumb. */
@Composable
fun PillionSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val track by animateColorAsState(if (checked) PillionColors.OnSurface else PillionColors.Surface3, Motion.quick(), label = "track")
    val thumb by animateColorAsState(if (checked) PillionColors.OnPrimary else PillionColors.Muted, Motion.quick(), label = "thumb")
    val thumbSize by animateDpAsState(if (checked) Dimens.SwitchThumbOn else Dimens.SwitchThumbOff, Motion.quick(), label = "size")
    val travel = Dimens.SwitchW - Dimens.SwitchInset * 2 - Dimens.SwitchThumbOn
    val offset by animateDpAsState(if (checked) travel else Dimens.None, Motion.quick(), label = "offset")
    Box(
        Modifier.size(Dimens.SwitchW, Dimens.SwitchH).clip(Shapes.Pill).background(track)
            .then(if (onChange != null) Modifier.toggleable(checked, enabled, Role.Switch, onChange) else Modifier)
            .padding(Dimens.SwitchInset)
            .then(if (enabled) Modifier else Modifier.background(PillionColors.Bg.copy(alpha = Alphas.Disabled))),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(Dimens.SwitchThumbOn).offset(x = offset), contentAlignment = Alignment.Center) {
            Box(Modifier.size(thumbSize).clip(Shapes.Circle).background(thumb))
        }
    }
}

/** Centred muted text action with a small icon ("Send it again"). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextLink(label: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Row(
            Modifier.heightIn(min = Dimens.IconButton).clip(Shapes.Pill)
                .combinedClickable(role = Role.Button, onClick = onClick).padding(horizontal = Dimens.BlockGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
        ) {
            PIcon(icon, Dimens.ChipIcon, PillionColors.Muted)
            Text(label, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
    }
}

/** SkipPill: 40 tonal pill on the right of the top bar ("Skip for now", 04–06). */
@Composable
fun SkipPill(label: String, onClick: () -> Unit) =
    PillionButton(label, onClick, style = ButtonStyle.Tonal, size = ButtonSize.Small)

/**
 * Home's saved places (docs/PLACES.md): one scrolling line of pills that runs to the screen edges,
 * fading out on the right so it reads as scrollable.
 */
@Composable
fun ChipScroller(content: @Composable RowScope.() -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .layout { measurable, c ->
                // Bleed past the screen padding on both sides.
                val extra = Dimens.ScreenPadding.roundToPx() * 2
                val p = measurable.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
                layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
            }
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        Alphas.ChipFade to androidx.compose.ui.graphics.Color.Black,
                        1f to androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            }
            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = Dimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) { content() }
}
