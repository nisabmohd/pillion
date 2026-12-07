package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.pillion.ride.R
import app.pillion.ride.ui.theme.Alphas
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.Shapes
import app.pillion.ride.ui.theme.Tints

/** True inside a sheet: rows use surface2 and tiles surface3 (docs/DESIGN.md › Sheets). */
val LocalInSheet = compositionLocalOf { false }

/** A Solar icon, tinted. Decorative unless [description] is set. */
@Composable
fun PIcon(@DrawableRes icon: Int, size: Dp, tint: Color = PillionColors.OnSurface, description: String? = null, mirror: Boolean = false) {
    Icon(
        painterResource(icon), description, tint = tint,
        modifier = Modifier.size(size).then(if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
    )
}

/** Status colour: only for state (docs/DESIGN.md). None = white/grey. */
enum class Tone {
    None, Ok, Warn, Error;

    val color: Color
        get() = when (this) {
            None -> PillionColors.OnSurface
            Ok -> PillionColors.Ok
            Warn -> PillionColors.Warn
            Error -> PillionColors.Error
        }
}

/** What a [Tile] shows. */
sealed interface TileContent {
    data class Icon(@DrawableRes val res: Int, val mirror: Boolean = false) : TileContent
    data class Number(val value: Int) : TileContent
    /** Short text, e.g. "Aa" for fonts. */
    data class Text(val value: String) : TileContent
}

/** 44 circle on surface2 (surface3 in sheets) with a 22 icon. [inverted] = white with black icon. */
@Composable
fun Tile(content: TileContent, inverted: Boolean = false, size: Dp = Dimens.Tile, iconSize: Dp = Dimens.TileIcon, tone: Tone = Tone.None) {
    val bg = when {
        tone != Tone.None -> tone.color.copy(alpha = Tints.Fill)
        inverted -> PillionColors.OnSurface
        LocalInSheet.current -> PillionColors.Surface3
        else -> PillionColors.Surface2
    }
    val fg = when {
        tone != Tone.None -> tone.color
        inverted -> PillionColors.OnPrimary
        else -> PillionColors.OnSurface
    }
    Box(Modifier.size(size).clip(Shapes.Circle).background(bg), contentAlignment = Alignment.Center) {
        when (content) {
            is TileContent.Icon -> PIcon(content.res, iconSize, fg, mirror = content.mirror)
            is TileContent.Number -> Text(content.value.toString(), style = PillionType.number, color = fg)
            is TileContent.Text -> Text(content.value, style = PillionType.titleSmall, color = fg)
        }
    }
}

/** The Pillion logo tile (design/logo/pillion-icon.svg): black rounded square, thin outline, white mark. */
@Composable
fun Logo(size: Dp = Dimens.Logo, markSize: Dp = Dimens.LogoMark) {
    Box(
        Modifier.size(size).clip(Shapes.LogoTile).background(PillionColors.Bg)
            .border(Dimens.Hairline, PillionColors.Surface3, Shapes.LogoTile),
        contentAlignment = Alignment.Center,
    ) { PIcon(R.drawable.ic_logo_mark, markSize) }
}

/** 48 circle on surface2 with a 22 icon. */
@Composable
fun PillionIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(Dimens.IconButton).clip(Shapes.Circle).background(PillionColors.Surface2)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { PIcon(icon, Dimens.TileIcon, description = description) }
}

/**
 * 64 dp top bar. Tab style: `headline` title + right action. Pushed style ([onBack] set): back
 * button + `title`.
 */
@Composable
fun PillionTopBar(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    @DrawableRes actionIcon: Int? = null,
    actionDescription: String = "",
    onAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.TopBar).padding(horizontal = Dimens.ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        if (onBack != null) {
            PillionIconButton(R.drawable.ic_chevron_left, stringResource(R.string.back), onBack)
            if (title != null) {
                Text(title, style = PillionType.title, color = PillionColors.OnSurface, modifier = Modifier.weight(1f).semantics { heading() })
            } else {
                Spacer(Modifier.weight(1f))
            }
        } else {
            Text(
                title.orEmpty(), style = PillionType.headline, color = PillionColors.OnSurface,
                modifier = Modifier.weight(1f).padding(start = Dimens.HeadingInset).semantics { heading() },
            )
        }
        if (actionIcon != null) PillionIconButton(actionIcon, actionDescription, onAction)
        trailing?.invoke()
    }
}

/** Onboarding head: `display` title + muted `body` line, 8 dp inset. */
@Composable
fun PageHead(title: String, line: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.HeadingInset).padding(top = Dimens.TopGap, bottom = Dimens.TopGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
    ) {
        Text(title, style = PillionType.display, color = PillionColors.OnSurface, modifier = Modifier.semantics { heading() })
        if (line != null) Text(line, style = PillionType.body, color = PillionColors.Muted)
    }
}

/** Muted uppercase label, 20 above / 10 below. */
@Composable
fun SectionHeader(text: String) {
    Text(
        text, style = PillionType.label, color = PillionColors.Muted,
        modifier = Modifier.fillMaxWidth().padding(start = Dimens.HeadingInset, top = Dimens.SectionTop, bottom = Dimens.SectionBottom)
            .semantics { heading() },
    )
}

/** A muted supporting line under a block or at the foot of a screen. */
@Composable
fun FootNote(text: String, center: Boolean = false, onClick: (() -> Unit)? = null) {
    Text(
        text, style = PillionType.bodySmall, color = PillionColors.Muted,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(Shapes.Pill).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = Dimens.HeadingInset, vertical = Dimens.InlineGap),
    )
}

/** A big centred title + line (welcome hero, empty state). */
@Composable
fun HeroText(title: String, line: String, center: Boolean = false) {
    val align = if (center) TextAlign.Center else TextAlign.Start
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.HeadingInset), verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap)) {
        Text(title, style = if (center) PillionType.titleSmall else PillionType.display, color = PillionColors.OnSurface, textAlign = align, modifier = Modifier.fillMaxWidth())
        Text(line, style = if (center) PillionType.bodySmall else PillionType.body, color = PillionColors.Muted, textAlign = align, modifier = Modifier.fillMaxWidth())
    }
}

/** App name next to the logo (Welcome, About). */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun LogoTitle(title: String, line: String? = null, onLongClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onLongClick != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = {}) else Modifier)
            .padding(horizontal = Dimens.HeadingInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.ScreenPadding),
    ) {
        Logo()
        Column {
            Text(title, style = PillionType.sheetTitle, color = PillionColors.OnSurface)
            if (line != null) Text(line, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
    }
}

/** Uppercase label + 8 dp dot: filled = live, ring = not. */
@Composable
fun StatusPill(label: String, live: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
        Box(
            Modifier.size(Dimens.Dot).clip(Shapes.Circle).then(
                if (live) Modifier.background(PillionColors.OnSurface) else Modifier.border(Dimens.DotRing, PillionColors.Muted, Shapes.Circle),
            ),
        )
        Text(label, style = PillionType.label, color = if (live) PillionColors.OnSurface else PillionColors.Muted)
    }
}

/**
 * Every screen: black page, safe-area padding, top bar, scrolling body (16 dp sides), and an
 * optional pinned bottom (buttons, foot note).
 */
@Composable
fun PillionScreen(
    topBar: @Composable () -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(PillionColors.Bg).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = Dimens.ContentMax)) {
            topBar()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Dimens.ScreenPadding),
                content = content,
            )
            if (bottom != null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.ScreenPadding).padding(top = Dimens.BlockGap, bottom = Dimens.BottomGap),
                    verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
                    content = bottom,
                )
            }
        }
    }
}

/** Vertical space between blocks. */
@Composable
fun BlockGap(size: Dp = Dimens.BlockGap) = Spacer(Modifier.size(size))

/** Content that is drawn faded and can't be read by talkback (ghost rows). */
@Composable
fun Faded(content: @Composable () -> Unit) {
    Box(Modifier.graphicsLayer { alpha = Alphas.Ghost }) { content() }
}

/** Provides sheet colours to everything inside. */
@Composable
fun InSheet(content: @Composable () -> Unit) = CompositionLocalProvider(LocalInSheet provides true, content = content)

/** "Google Maps › Pillion › Your console": muted parts with small chevrons, centred, wraps on big fonts. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FlowLine(parts: List<String>) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(vertical = Dimens.InlineGap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        parts.forEachIndexed { i, part ->
            if (i > 0) PIcon(R.drawable.ic_chevron_right, Dimens.ChipIcon, PillionColors.Muted)
            Text(part, style = PillionType.bodySmall, color = PillionColors.Muted)
        }
    }
}

/** Small grey tag in a top bar ("DEBUG" on 44): muted label on a Surface2 pill. */
@Composable
fun Tag(label: String) {
    Text(
        label, style = PillionType.label, color = PillionColors.Muted,
        modifier = Modifier.clip(Shapes.Pill).background(PillionColors.Surface2)
            .padding(horizontal = Dimens.ChipLead, vertical = Dimens.SmallGap),
    )
}

