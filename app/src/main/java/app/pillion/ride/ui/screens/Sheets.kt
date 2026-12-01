package app.pillion.ride.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.pillion.console.protocol.Flavor
import app.pillion.ride.R
import app.pillion.ride.data.Place
import app.pillion.ride.data.PlaceKind
import app.pillion.ride.data.Units
import app.pillion.ride.system.Links
import app.pillion.ride.ui.components.ButtonPair
import app.pillion.ride.ui.components.ButtonSize
import app.pillion.ride.ui.components.Chip
import app.pillion.ride.ui.components.ChipRow
import app.pillion.ride.ui.components.FieldPill
import app.pillion.ride.ui.components.FootNote
import app.pillion.ride.ui.components.PillionSheet
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SheetHeader
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing

/** 30 Your bike. */
@Composable
fun BikeSheet(
    name: String,
    status: String,
    flavor: Flavor,
    onDismiss: () -> Unit,
    onTestTurn: () -> Unit,
    onReconnect: () -> Unit,
    onConsoleType: () -> Unit,
    onSwitch: () -> Unit,
    onForget: () -> Unit,
) {
    PillionSheet(onDismiss) {
        SheetHeader(name, status)
        RowGroup(
            RowSpec(stringResource(R.string.send_test_turn), lead = TileContent.Icon(R.drawable.ic_send), onClick = onTestTurn),
            RowSpec(stringResource(R.string.reconnect), lead = TileContent.Icon(R.drawable.ic_refresh), onClick = onReconnect),
            RowSpec(
                stringResource(R.string.console_type), stringResource(if (flavor.isRich) R.string.console_rich else R.string.console_simple),
                TileContent.Icon(R.drawable.ic_widget), trailing = Trailing.Chevron, onClick = onConsoleType,
            ),
            RowSpec(stringResource(R.string.switch_bike), lead = TileContent.Icon(R.drawable.ic_switch), onClick = onSwitch),
        )
        RowGroup(RowSpec(stringResource(R.string.forget_bike), lead = TileContent.Icon(R.drawable.ic_trash), onClick = onForget))
    }
}

/** Console type: simple (short frames) or rich (road name, call screen, music). */
@Composable
fun ConsoleTypeSheet(current: Flavor, onDismiss: () -> Unit, onPick: (Flavor) -> Unit) {
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.console_type), stringResource(R.string.console_type_line))
        RowGroup(
            RowSpec(
                stringResource(R.string.console_simple), stringResource(R.string.console_simple_line),
                trailing = if (!current.isRich) Trailing.Check else Trailing.None, onClick = { onPick(Flavor.NAVIGATION) },
            ),
            RowSpec(
                stringResource(R.string.console_rich), stringResource(R.string.console_rich_line),
                trailing = if (current.isRich) Trailing.Check else Trailing.None, onClick = { onPick(Flavor.MUSIC) },
            ),
        )
    }
}

/** 31 Forget bike. */
@Composable
fun ForgetSheet(name: String, onDismiss: () -> Unit, onForget: () -> Unit) {
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.forget_title, name), stringResource(R.string.forget_line))
        ButtonPair(stringResource(R.string.cancel), onDismiss, stringResource(R.string.forget), onForget, ButtonSize.Sheet)
    }
}

/** 32 Save a place. Saving an empty field removes the place being edited. */
@Composable
fun SavePlaceSheet(initial: Place?, kind: PlaceKind, onDismiss: () -> Unit, onSave: (Place) -> Unit) {
    var selected by remember { mutableStateOf(initial?.kind ?: kind) }
    var query by remember { mutableStateOf(initial?.query.orEmpty()) }
    val save = { onSave(Place(selected, query.trim())) }
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.save_place), stringResource(R.string.save_place_line))
        ChipRow {
            Chip(stringResource(R.string.home), R.drawable.ic_home, selected == PlaceKind.HOME) { selected = PlaceKind.HOME }
            Chip(stringResource(R.string.work), R.drawable.ic_work, selected == PlaceKind.WORK) { selected = PlaceKind.WORK }
            Chip(stringResource(R.string.other), R.drawable.ic_map_point, selected == PlaceKind.OTHER) { selected = PlaceKind.OTHER }
        }
        FieldPill(query, { query = it }, stringResource(R.string.place_hint), R.drawable.ic_map_point, onDone = save)
        ButtonPair(stringResource(R.string.cancel), onDismiss, stringResource(if (query.isBlank() && initial != null) R.string.remove else R.string.save), save, ButtonSize.Sheet)
    }
}

/** 33 How's it riding? Opens the mail app. */
@Composable
fun FeedbackSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.feedback_title), stringResource(R.string.feedback_line))
        RowGroup(
            RowSpec(
                stringResource(R.string.feedback_works), stringResource(R.string.feedback_works_line), TileContent.Icon(R.drawable.ic_like),
                trailing = Trailing.Chevron, onClick = { Links.mail(context, context.getString(R.string.mail_works)); onDismiss() },
            ),
            RowSpec(
                stringResource(R.string.feedback_bug), stringResource(R.string.feedback_bug_line), TileContent.Icon(R.drawable.ic_bug),
                trailing = Trailing.Chevron, onClick = { Links.mail(context, context.getString(R.string.mail_bug)); onDismiss() },
            ),
        )
        FootNote(stringResource(R.string.feedback_note, Links.EMAIL))
    }
}

/** 34 Google Maps not found. */
@Composable
fun MapsMissingSheet(onDismiss: () -> Unit, onGet: () -> Unit) {
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.maps_missing), stringResource(R.string.maps_missing_line), R.drawable.ic_map)
        ButtonPair(stringResource(R.string.later), onDismiss, stringResource(R.string.get_maps), onGet, ButtonSize.Sheet)
    }
}

/** 35 Enjoying Pillion? [weekly] = the automatic prompt (snooze rules apply). */
@Composable
fun SupportSheet(weekly: Boolean, onDismiss: () -> Unit, onNotNow: () -> Unit, onSupport: () -> Unit, onNever: () -> Unit) {
    val context = LocalContext.current
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.support_title), stringResource(R.string.support_line), R.drawable.ic_hand_heart)
        RowGroup(
            RowSpec(
                stringResource(R.string.coffee), stringResource(R.string.coffee_line), TileContent.Icon(R.drawable.ic_cup),
                trailing = Trailing.Chevron, onClick = { Links.open(context, Links.COFFEE) },
            ),
            RowSpec(
                stringResource(R.string.sponsors), stringResource(R.string.sponsors_line), TileContent.Icon(R.drawable.ic_heart),
                trailing = Trailing.Chevron, onClick = { Links.open(context, Links.SPONSORS) },
            ),
            RowSpec(
                stringResource(R.string.star), stringResource(R.string.star_line), TileContent.Icon(R.drawable.ic_star),
                trailing = Trailing.Chevron, onClick = { Links.open(context, Links.GITHUB) },
            ),
        )
        ButtonPair(stringResource(R.string.not_now), onNotNow, stringResource(R.string.support), onSupport, ButtonSize.Sheet)
        if (weekly) FootNote(stringResource(R.string.support_never), center = true, onClick = onNever)
    }
}

/** Distance units for the app's own text (the console always gets metres / km). */
@Composable
fun UnitsSheet(current: Units, onDismiss: () -> Unit, onPick: (Units) -> Unit) {
    PillionSheet(onDismiss) {
        SheetHeader(stringResource(R.string.distance_units), stringResource(R.string.units_line))
        RowGroup(
            RowSpec(stringResource(R.string.kilometres), trailing = if (current == Units.KM) Trailing.Check else Trailing.None, onClick = { onPick(Units.KM) }),
            RowSpec(stringResource(R.string.miles), trailing = if (current == Units.MI) Trailing.Check else Trailing.None, onClick = { onPick(Units.MI) }),
        )
    }
}
