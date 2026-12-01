package app.pillion.ride.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.Shapes

/**
 * Every prompt, confirm and picker (never a dialog). Surface1, 32 top corners, 36×4 handle,
 * 62% scrim, opens fully (ported from Burrow's BurrowSheet). Content scrolls when long.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PillionSheet(
    onDismiss: () -> Unit,
    header: @Composable ColumnScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PillionColors.Surface1,
        scrimColor = PillionColors.Scrim,
        shape = Shapes.Sheet,
        dragHandle = {
            Box(
                Modifier.padding(top = Dimens.SheetHandleTop).size(Dimens.SheetHandleW, Dimens.SheetHandleH)
                    .clip(Shapes.Pill).background(PillionColors.Surface3),
            )
        },
    ) {
        InSheet {
            // docs/STATES.md: at most 90% of the screen; header and buttons pinned, the middle scrolls.
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * Dimens.SheetMaxFraction)
                    .navigationBarsPadding()
                    .padding(start = Dimens.SheetSide, end = Dimens.SheetSide, top = Dimens.CardPadding, bottom = Dimens.SheetBottom),
                verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
            ) {
                header()
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
                    content = content,
                )
                if (footer != null) footer()
            }
        }
    }
}

/** Sheet title 24/30 + muted line, with an optional round icon above (34, 35). */
@Composable
fun SheetHeader(title: String, line: String? = null, @DrawableRes icon: Int? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = Dimens.BlockGap), verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap)) {
        if (icon != null) SheetIcon(icon)
        Text(title, style = PillionType.sheetTitle, color = PillionColors.OnSurface, modifier = Modifier.semantics { heading() })
        if (line != null) Text(line, style = PillionType.bodySmall, color = PillionColors.Muted)
    }
}
