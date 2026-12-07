package app.pillion.ride.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Every size, gap and corner comes from here. Never a raw dp in a screen.
object Dimens {
    val None = 0.dp
    val Hairline = 1.dp
    val ScreenPadding = 16.dp
    val HeadingInset = 8.dp          // headings start at 24 dp from the edge
    val BlockGap = 12.dp
    val RowGap = 2.dp
    val SectionTop = 20.dp
    val SectionBottom = 10.dp
    val InlineGap = 8.dp
    val SmallGap = 4.dp
    val TopGap = 24.dp               // space above a page head
    val BottomGap = 16.dp

    val TopBar = 64.dp
    val IconButton = 48.dp
    val Tile = 44.dp
    val TileIcon = 22.dp
    val SmallIcon = 20.dp
    val ChipIcon = 18.dp
    val SearchIcon = 24.dp
    val HeroTile = 88.dp
    val SheetTile = 56.dp
    val HeroIcon = 36.dp
    val SheetTileIcon = 26.dp
    val Logo = 64.dp
    val LogoMark = 64.dp          // the mark fills ~half its 512 viewport, like the SVG
    val TileLogo = 36.dp
    val BubbleLogo = 46.dp
    val Dot = 8.dp
    val RadioRing = 20.dp
    val RadioStroke = 2.dp
    val BikeTile = 56.dp
    val BikeTileIcon = 28.dp
    val DotRing = 1.5.dp

    val RowOneLine = 64.dp
    val RowTwoLine = 72.dp
    val RowPadding = 16.dp
    val RowContentGap = 16.dp

    val Button = 56.dp
    val ButtonSheet = 48.dp
    val ButtonMid = 44.dp
    val ButtonSmall = 36.dp
    val ButtonPadding = 24.dp
    val ButtonSmallPadding = 16.dp
    val Chip = 40.dp
    val ChipPadding = 14.dp
    val ChipLead = 10.dp
    val Search = 64.dp
    val SearchTag = 44.dp
    val SwitchW = 52.dp
    val SwitchH = 32.dp
    val SwitchThumbOn = 24.dp
    val SwitchThumbOff = 16.dp
    val SwitchInset = 4.dp

    val CardPadding = 20.dp
    val SheetSide = 20.dp
    val SheetBottom = 28.dp
    val SheetHandleW = 36.dp
    val SheetHandleH = 4.dp
    val SheetHandleTop = 12.dp
    const val SheetMaxFraction = 0.9f // sheets stop at 90% of the screen height

    val Bubble = 60.dp
    val BubbleDot = 12.dp
    val BubbleEdge = 8.dp
    val BubbleShadow = 8.dp
    val Toast = 48.dp
    val ToastBottom = 100.dp     // above Google Maps' ETA bar

    val Radar = listOf(370.dp, 300.dp, 230.dp, 160.dp)
    val RadarBox = 380.dp
    /** Where found bikes sit on the radar (04), as offsets from its centre: strongest first. */
    val RadarSpots = listOf(97.dp to (-129).dp, (-101).dp to 140.dp, 100.dp to 112.dp, (-104).dp to (-118).dp)
    val GhostLineLong = 120.dp
    val GhostLineShort = 170.dp
    val GhostLineH = 10.dp
    val StepBarH = 3.dp           // console test progress (07/08)
    val StepBarGap = 6.dp
    val ConsoleMirror = 168.dp    // ConsoleMirror card (01, 10, 16, 07/08/43)
    val MirrorArrow = 44.dp
    val MirrorMark = 32.dp
    val StepNumber = 28.dp        // numbered circle in the Maps hand-off card (20)
    val RoadArt = 100.dp          // first-run road illustration (11)
    val RoadArtTop = 72.dp
    val ContentMax = 600.dp
}

object Shapes {
    val Card = RoundedCornerShape(28.dp)
    val Surface = RoundedCornerShape(24.dp)
    val Sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val GroupOuter = 24.dp
    val GroupInner = 8.dp
    val Pill = RoundedCornerShape(percent = 50)
    val Circle = CircleShape
    val LogoTile = RoundedCornerShape(percent = 22) // 112/512, same as the icon
    val Field = RoundedCornerShape(28.dp)

    /** Grouped rows: 24 outside, 8 inside (docs/DESIGN.md). */
    fun groupItem(index: Int, count: Int): RoundedCornerShape {
        val top = if (index == 0) GroupOuter else GroupInner
        val bottom = if (index == count - 1) GroupOuter else GroupInner
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }
}

/** Fractions and alphas (radar rings, ghost rows, disabled). */
object Alphas {
    val Radar = listOf(0.04f, 0.07f, 0.11f, 0.18f)
    const val Ghost = 0.5f
    const val Disabled = 0.38f
    const val Faded = 0.6f
    const val ChipFade = 0.82f   // Home place pills fade out from here to the right edge
}
