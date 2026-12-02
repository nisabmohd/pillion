package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import app.pillion.ride.ui.theme.Tints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import app.pillion.ride.R
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.withUnits
import app.pillion.ride.ui.theme.Shapes

/** What sits at the end of a [ListRow]. */
sealed interface Trailing {
    data object None : Trailing
    data object Chevron : Trailing
    /** Grey check: done / granted. */
    data object Check : Trailing
    data class Switch(val checked: Boolean, val enabled: Boolean = true) : Trailing
    /** One choice in a list: check circle when selected, muted ring when not. */
    data class Radio(val selected: Boolean) : Trailing
    /** Muted value + chevron (About › Licences). */
    data class Value(val text: String) : Trailing
    /** Small pill button; [primary] = white, else tonal. */
    data class Button(val label: String, val primary: Boolean = true) : Trailing
}

/** One row in a [RowGroup]. A Switch row toggles on tap; others call [onClick]. */
data class RowSpec(
    val title: String,
    val line: String? = null,
    val lead: TileContent? = null,
    val inverted: Boolean = false,
    val trailing: Trailing = Trailing.None,
    val key: Any = title,
    val onLongClick: (() -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
    /** Delete rows: red title and a red trash tile (docs/DESIGN.md). */
    val danger: Boolean = false,
    val enabled: Boolean = true,
)

/** Rows 2 dp apart, 24 outer / 8 inner corners, no dividers. */
@Composable
fun RowGroup(rows: List<RowSpec>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.RowGap)) {
        rows.forEachIndexed { i, row -> ListRow(row, Shapes.groupItem(i, rows.size)) }
    }
}

@Composable
fun RowGroup(vararg rows: RowSpec) = RowGroup(rows.toList())

/** Lead tile · title (+ line) · trailing. 64 dp one line, 72 two lines, grows with the font. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(row: RowSpec, shape: Shape = Shapes.Surface) {
    val bg = if (LocalInSheet.current) PillionColors.Surface2 else PillionColors.Surface1
    val trailing = row.trailing
    // A subline only when it adds something (docs/DESIGN.md › Copy): blank = one-line row.
    val line = row.line?.takeIf { it.isNotBlank() }
    val tap = when {
        trailing is Trailing.Radio && row.onClick != null ->
            Modifier.selectable(trailing.selected, role = Role.RadioButton) { row.onClick.invoke() }
        trailing is Trailing.Switch && row.onClick != null ->
            Modifier.toggleable(trailing.checked, trailing.enabled, Role.Switch) { row.onClick.invoke() }
        row.onClick != null || row.onLongClick != null ->
            Modifier.combinedClickable(role = Role.Button, onLongClick = row.onLongClick, onClick = { row.onClick?.invoke() })
        else -> Modifier
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (line == null) Dimens.RowOneLine else Dimens.RowTwoLine)
            .clip(shape).background(bg).then(if (row.enabled) tap else Modifier.alpha(Tints.Disabled))
            .padding(horizontal = Dimens.RowPadding, vertical = Dimens.BlockGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.RowContentGap),
    ) {
        if (row.lead != null) Tile(row.lead, row.inverted, tone = if (row.danger) Tone.Error else Tone.None)
        Column(Modifier.weight(1f)) {
            Text(withUnits(row.title, PillionType.titleSmall), style = PillionType.titleSmall, color = if (row.danger) PillionColors.Error else PillionColors.OnSurface)
            if (line != null) Text(withUnits(line, PillionType.bodySmall), style = PillionType.bodySmall, color = PillionColors.Muted)
        }
        when (trailing) {
            Trailing.None -> Unit
            Trailing.Chevron -> PIcon(R.drawable.ic_chevron_right, Dimens.SmallIcon, PillionColors.Muted)
            Trailing.Check -> PIcon(R.drawable.ic_check, Dimens.TileIcon, PillionColors.Ok)
            is Trailing.Switch -> PillionSwitch(trailing.checked, null, trailing.enabled)
            is Trailing.Radio -> if (trailing.selected) {
                PIcon(R.drawable.ic_check, Dimens.TileIcon)
            } else {
                Box(Modifier.size(Dimens.RadioRing).border(Dimens.RadioStroke, PillionColors.Muted, Shapes.Circle))
            }
            is Trailing.Value -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
                Text(trailing.text, style = PillionType.bodySmall, color = PillionColors.Muted)
                PIcon(R.drawable.ic_chevron_right, Dimens.SmallIcon, PillionColors.Muted)
            }
            is Trailing.Button -> PillionButton(
                trailing.label, { row.onClick?.invoke() },
                style = if (trailing.primary) ButtonStyle.Primary else ButtonStyle.Tonal, size = ButtonSize.Small,
            )
        }
    }
}
