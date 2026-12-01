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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.pillion.ride.ui.theme.Shapes

/** Home's bike card: status pill, bike name, one line, chevron, optional action pill. */
@Composable
fun BikeCard(
    status: String,
    live: Boolean,
    name: String,
    line: String,
    onClick: () -> Unit,
    action: String? = null,
    @DrawableRes actionIcon: Int? = null,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().clip(Shapes.Card).background(PillionColors.Surface1)
            .clickable(role = Role.Button, onClick = onClick).padding(Dimens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { StatusPill(status, live) }
            PIcon(R.drawable.ic_chevron_right, Dimens.SmallIcon, PillionColors.Muted)
        }
        Column {
            Text(name, style = PillionType.headline, color = PillionColors.OnSurface)
            Text(line, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
        if (action != null) {
            Spacer(Modifier.height(Dimens.SmallGap))
            PillionButton(action, onAction, size = ButtonSize.Mid, icon = actionIcon)
        }
    }
}

/** 64 pill: magnifer, "Where to?", and a "Google Maps" tag on the right. */
@Composable
fun SearchPill(onClick: () -> Unit) {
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
fun Banner(@DrawableRes icon: Int, title: String, line: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Shapes.Card).background(PillionColors.Surface1)
            .border(Dimens.Hairline, PillionColors.Surface3, Shapes.Card)
            .clickable(role = Role.Button, onClick = onAction)
            .padding(Dimens.RowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap),
    ) {
        Tile(TileContent.Icon(icon), inverted = true)
        Column(Modifier.weight(1f)) {
            Text(title, style = PillionType.titleSmallStrong, color = PillionColors.OnSurface)
            Text(line, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
        PillionButton(action, onAction, size = ButtonSize.Mid)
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
            Text(title, style = PillionType.titleSmallStrong, color = PillionColors.OnSurface)
        }
        Text(text, style = PillionType.bodySmall, color = PillionColors.Muted)
    }
}

/** Pairing radar: 4 rings pulsing outward around an 88 inverted tile. */
@Composable
fun Radar(@DrawableRes icon: Int) {
    val pulse = rememberInfiniteTransition(label = "radar")
    val t by pulse.animateFloat(0f, 1f, Motion.radar, label = "t")
    Box(Modifier.fillMaxWidth().height(Dimens.RadarBox), contentAlignment = Alignment.Center) {
        Dimens.Radar.forEachIndexed { i, size ->
            val alpha = Alphas.Radar[i]
            Box(
                Modifier.size(size).graphicsLayer {
                    val s = 1f + t * 0.06f
                    scaleX = s; scaleY = s
                    this.alpha = 1f - t * 0.5f
                }.border(Dimens.Hairline, PillionColors.OnSurface.copy(alpha = alpha * 2), Shapes.Circle)
                    .background(PillionColors.OnSurface.copy(alpha = alpha / 4), Shapes.Circle),
            )
        }
        Tile(TileContent.Icon(icon), inverted = true, size = Dimens.HeroTile, iconSize = Dimens.HeroIcon)
    }
}

/** A pill text field with a lead icon (Save a place). */
@Composable
fun FieldPill(value: String, onChange: (String) -> Unit, hint: String, @DrawableRes icon: Int, onDone: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.Search - Dimens.InlineGap).clip(Shapes.Field)
            .background(if (LocalInSheet.current) PillionColors.Surface2 else PillionColors.Surface1)
            .padding(horizontal = Dimens.CardPadding),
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
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth(),
            )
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
