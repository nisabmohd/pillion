package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import app.pillion.ride.R
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.withUnits
import app.pillion.ride.ui.theme.Shapes

/**
 * The floating bubble over Google Maps: 60 circle, surface1 + outline, logo mark, green live dot.
 * Disconnected = red circle with a white Bluetooth icon.
 */
@Composable
fun Bubble(live: Boolean, disconnected: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(Dimens.Bubble + Dimens.BubbleEdge * 2).padding(Dimens.BubbleEdge)) {
        Box(
            Modifier.size(Dimens.Bubble).shadow(Dimens.BubbleShadow, Shapes.Circle).clip(Shapes.Circle)
                .background(if (disconnected) PillionColors.Error else PillionColors.Surface1)
                .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Circle),
            contentAlignment = Alignment.Center,
        ) {
            if (disconnected) {
                PIcon(R.drawable.ic_bluetooth, Dimens.TileIcon + Dimens.SmallGap, PillionColors.OnSurface)
            } else {
                PIcon(R.drawable.ic_logo_mark, Dimens.BubbleLogo)
            }
        }
        if (live && !disconnected) {
            Box(
                Modifier.align(Alignment.TopEnd).size(Dimens.BubbleDot).clip(Shapes.Circle)
                    .background(PillionColors.Ok).border(Dimens.DotRing, PillionColors.Bg, Shapes.Circle),
            )
        }
    }
}

/** The opened bubble: card with a tile, title / line and a button pair (22, 24). */
@Composable
fun BubbleCard(
    title: String,
    line: String,
    disconnected: Boolean,
    left: String,
    @DrawableRes leftIcon: Int?,
    onLeft: () -> Unit,
    right: String,
    @DrawableRes rightIcon: Int?,
    onRight: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().shadow(Dimens.BubbleShadow, Shapes.Card).clip(Shapes.Card).background(PillionColors.Surface1)
            .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Card).padding(Dimens.RowPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap)) {
            if (disconnected) Tile(TileContent.Icon(R.drawable.ic_bluetooth), tone = Tone.Error) else Tile(TileContent.Icon(R.drawable.ic_logo_mark), iconSize = Dimens.TileLogo)
            Column(Modifier.weight(1f)) {
                Text(title, style = PillionType.titleSmall, color = PillionColors.OnSurface)
                Text(withUnits(line, PillionType.bodySmall), style = PillionType.bodySmall, color = PillionColors.Muted)
            }
        }
        ButtonPair(left, onLeft, right, onRight, ButtonSize.Sheet, leftIcon, rightIcon)
    }
}

/** 48 pill over Google Maps: icon + one line, bottom centre. */
@Composable
fun MapToast(@DrawableRes icon: Int, text: String, live: Boolean = false, logo: Boolean = false, wide: Boolean = false) {
    Row(
        (if (wide) Modifier.fillMaxWidth() else Modifier).heightIn(min = Dimens.Toast).shadow(Dimens.BubbleShadow, Shapes.Pill).clip(Shapes.Pill)
            .background(PillionColors.Surface1).border(Dimens.Hairline, PillionColors.Surface3, Shapes.Pill)
            .padding(start = if (logo) Dimens.InlineGap else Dimens.CardPadding, end = Dimens.CardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        if (logo) Tile(TileContent.Icon(R.drawable.ic_logo_mark), iconSize = Dimens.TileLogo) else PIcon(icon, Dimens.SmallIcon)
        Text(
            withUnits(text, PillionType.titleSmall), style = PillionType.titleSmall, color = PillionColors.OnSurface,
            modifier = if (wide) Modifier.weight(1f) else Modifier,
        )
        if (live) Box(Modifier.size(Dimens.Dot).clip(Shapes.Circle).background(PillionColors.Ok))
    }
}

/** 20: "Now in Google Maps" card over Maps with three numbered steps. Shown with the waiting toast. */
@Composable
fun MapsHandoffCard(title: String, steps: List<String>) {
    Column(
        Modifier.fillMaxWidth().shadow(Dimens.BubbleShadow, Shapes.Surface).clip(Shapes.Surface)
            .background(PillionColors.Surface1).border(Dimens.Hairline, PillionColors.Surface3, Shapes.Surface)
            .padding(Dimens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        Text(title, style = PillionType.title, color = PillionColors.OnSurface)
        steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap)) {
                Box(Modifier.size(Dimens.StepNumber).clip(Shapes.Circle).background(PillionColors.Surface2), contentAlignment = Alignment.Center) {
                    Text((i + 1).toString(), style = PillionType.label, color = PillionColors.OnSurface)
                }
                Text(step, style = PillionType.body, color = PillionColors.OnSurface)
            }
        }
    }
}

