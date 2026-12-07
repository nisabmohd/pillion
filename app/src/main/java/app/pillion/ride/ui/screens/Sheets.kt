package app.pillion.ride.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.pillion.console.protocol.Flavor
import app.pillion.ride.R
import app.pillion.ride.data.Place
import app.pillion.ride.data.PlaceKind
import app.pillion.ride.data.PlaceLink
import app.pillion.ride.data.Units
import app.pillion.ride.system.Links
import app.pillion.ride.ui.components.ButtonPair
import app.pillion.ride.ui.components.ButtonSize
import app.pillion.ride.ui.components.ButtonStyle
import app.pillion.ride.ui.components.PillionButton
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
    onConsoleType: () -> Unit,
    onRename: () -> Unit,
    onForget: () -> Unit,
    connected: Boolean = true,
) {
    // 30 (Dec 2026): no Reconnect (automatic, and on the offline card) and no Switch bike (Settings ›
    // Pair another bike). Offline: the test turn is disabled, not hidden (docs/STATES.md).
    PillionSheet(onDismiss, header = { SheetHeader(name, status) }) {
        RowGroup(
            RowSpec(stringResource(R.string.send_test_turn), lead = TileContent.Icon(R.drawable.ic_send), onClick = onTestTurn, enabled = connected),
            RowSpec(
                stringResource(R.string.console_type), stringResource(flavor.labelRes),
                TileContent.Icon(R.drawable.ic_widget), trailing = Trailing.Chevron, onClick = onConsoleType,
            ),
            RowSpec(stringResource(R.string.rename), lead = TileContent.Icon(R.drawable.ic_pen), trailing = Trailing.Chevron, onClick = onRename),
        )
        RowGroup(RowSpec(stringResource(R.string.forget_bike), lead = TileContent.Icon(R.drawable.ic_trash), onClick = onForget, danger = true))
    }
}

/** 39 Rename bike: one field, a hint line, Cancel | Save. The name lives only in Pillion. */
@Composable
fun RenameBikeSheet(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    val canSave = name.isNotBlank()
    val save = { if (canSave) onSave(name.trim()) }
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.rename_title), stringResource(R.string.rename_line)) },
        footer = {
            ButtonPair(
                stringResource(R.string.cancel), onDismiss, stringResource(R.string.save), save, ButtonSize.Sheet,
                rightStyle = if (canSave) ButtonStyle.Primary else ButtonStyle.Off,
            )
        },
    ) {
        FieldPill(
            name, { name = it }, stringResource(R.string.rename_field), R.drawable.ic_pen,
            clearDescription = stringResource(R.string.clear_text), onDone = save, text = true,
        )
        FootNote(stringResource(R.string.rename_hint))
    }
}

/** Console type names riders see (docs/CONSOLE-TYPE.md). Hero's names never show. */
val Flavor.labelRes: Int
    get() = when (this) {
        Flavor.MUSIC -> R.string.console_full
        Flavor.COMMON_FEATURES -> R.string.console_calls
        Flavor.NAVIGATION -> R.string.console_turns
    }

val Flavor.lineRes: Int
    get() = when (this) {
        Flavor.MUSIC -> R.string.console_full_line
        Flavor.COMMON_FEATURES -> R.string.console_calls_line
        Flavor.NAVIGATION -> R.string.console_turns_line
    }

/** The order the console test tries them in: Full → Turns + calls → Turns only. */
val ConsoleTestOrder = listOf(Flavor.MUSIC, Flavor.COMMON_FEATURES, Flavor.NAVIGATION)

/** 36 Console type: three radio rows, Run test (→ 07) and Done. */
@Composable
fun ConsoleTypeSheet(current: Flavor, onDismiss: () -> Unit, onPick: (Flavor) -> Unit, onRunTest: () -> Unit, canTest: Boolean = true) {
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.console_type), stringResource(R.string.console_type_line)) },
        footer = {
            ButtonPair(
                stringResource(R.string.run_test), { if (canTest) onRunTest() }, stringResource(R.string.done), onDismiss, ButtonSize.Sheet,
                leftIcon = R.drawable.ic_send, leftStyle = if (canTest) ButtonStyle.Tonal else ButtonStyle.Off,
            )
        },
    ) {
        RowGroup(
            ConsoleTestOrder.map { f ->
                RowSpec(
                    stringResource(f.labelRes), stringResource(f.lineRes),
                    trailing = Trailing.Radio(current == f), onClick = { onPick(f) },
                )
            },
        )
    }
}

/** 31 Forget bike. */
@Composable
fun ForgetSheet(name: String, onDismiss: () -> Unit, onForget: () -> Unit) {
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.forget_title, name), stringResource(R.string.forget_line)) },
        footer = {
            ButtonPair(
                stringResource(R.string.cancel), onDismiss, stringResource(R.string.forget), onForget, ButtonSize.Sheet,
                rightIcon = R.drawable.ic_trash, rightStyle = ButtonStyle.Danger,
            )
        },
    )
}

/**
 * 32 Save a place, or 37 Edit <place> when [initial] is set (long-press a pill on Home). docs/PLACES.md:
 * Type, Name, Google Maps link (with Paste). The link is read here, offline, into an address or lat,lng.
 */
@Composable
fun SavePlaceSheet(initial: Place?, kind: PlaceKind, onDismiss: () -> Unit, onSave: (Place) -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val homeName = stringResource(R.string.home)
    val workName = stringResource(R.string.work)
    fun defaultName(k: PlaceKind) = when (k) { PlaceKind.HOME -> homeName; PlaceKind.WORK -> workName; PlaceKind.OTHER -> "" }
    var selected by remember { mutableStateOf(initial?.kind ?: kind) }
    var name by remember { mutableStateOf(initial?.label?.ifBlank { null } ?: initial?.title ?: defaultName(kind)) }
    var link by remember { mutableStateOf(initial?.link?.ifBlank { null } ?: initial?.query.orEmpty()) }
    val parsed = remember(link) { PlaceLink.parse(link) }
    val canSave = link.isNotBlank()
    val save = {
        if (canSave) {
            val dest = parsed.destination ?: parsed.link ?: link.trim()
            onSave(Place(selected, dest, name.trim().ifBlank { parsed.name ?: dest }, parsed.link.orEmpty()))
        }
    }
    fun pick(k: PlaceKind) {
        // Keep a name the rider typed; swap only the default one.
        if (name.isBlank() || name == defaultName(selected)) name = defaultName(k)
        selected = k
    }
    val saveStyle = if (canSave) ButtonStyle.Primary else ButtonStyle.Off
    PillionSheet(
        onDismiss,
        header = {
            if (initial == null) {
                SheetHeader(stringResource(R.string.save_place), stringResource(R.string.save_place_line))
            } else {
                SheetHeader(stringResource(R.string.edit_place, placeName(initial)), stringResource(R.string.edit_place_line))
            }
        },
        footer = {
            if (initial == null) {
                ButtonPair(stringResource(R.string.cancel), onDismiss, stringResource(R.string.save), save, ButtonSize.Sheet, rightStyle = saveStyle)
            } else {
                ButtonPair(
                    stringResource(R.string.remove), onRemove, stringResource(R.string.save), save, ButtonSize.Sheet,
                    leftIcon = R.drawable.ic_trash, rightStyle = saveStyle, leftStyle = ButtonStyle.DangerTonal,
                )
            }
        },
    ) {
        ChipRow {
            Chip(stringResource(R.string.home), R.drawable.ic_home, selected == PlaceKind.HOME) { pick(PlaceKind.HOME) }
            Chip(stringResource(R.string.work), R.drawable.ic_work, selected == PlaceKind.WORK) { pick(PlaceKind.WORK) }
            Chip(stringResource(R.string.other), R.drawable.ic_map_point, selected == PlaceKind.OTHER) { pick(PlaceKind.OTHER) }
        }
        FieldPill(name, { name = it }, stringResource(R.string.place_name_hint), R.drawable.ic_flag, stringResource(R.string.clear), text = true)
        FieldPill(
            link, { link = it }, stringResource(R.string.place_link_hint), R.drawable.ic_map_point, stringResource(R.string.clear), onDone = save,
            action = stringResource(R.string.paste) to {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (pasted.isNotBlank()) {
                    link = pasted.trim()
                    val p = PlaceLink.parse(pasted)
                    if (selected == PlaceKind.OTHER && name.isBlank()) name = p.name.orEmpty()
                }
            },
        )
        if (parsed.linkOnly) FootNote(stringResource(R.string.place_link_only))
    }
}

@Composable
private fun placeName(place: Place): String = when (place.kind) {
    PlaceKind.HOME -> stringResource(R.string.home)
    PlaceKind.WORK -> stringResource(R.string.work)
    PlaceKind.OTHER -> place.title
}

/** 33 How's it riding? Opens the mail app. */
@Composable
fun FeedbackSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.feedback_title), stringResource(R.string.feedback_line)) },
        footer = { FootNote(stringResource(R.string.feedback_note)) },
    ) {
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
    }
}

/** 34 Google Maps not found. */
@Composable
fun MapsMissingSheet(onDismiss: () -> Unit, onGet: () -> Unit) {
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.maps_missing), stringResource(R.string.maps_missing_line), R.drawable.ic_map) },
        footer = { ButtonPair(stringResource(R.string.later), onDismiss, stringResource(R.string.get_maps), onGet, ButtonSize.Sheet) },
    )
}

/** 35 Enjoying Pillion? [weekly] = the automatic prompt (snooze rules apply). */
@Composable
fun SupportSheet(weekly: Boolean, onDismiss: () -> Unit, onNotNow: () -> Unit, onSupport: () -> Unit, onNever: () -> Unit) {
    val context = LocalContext.current
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.support_title), stringResource(R.string.support_line), R.drawable.ic_hand_heart) },
        footer = {
            ButtonPair(stringResource(R.string.not_now), onNotNow, stringResource(R.string.support), onSupport, ButtonSize.Sheet)
            if (weekly) FootNote(stringResource(R.string.support_never), center = true, onClick = onNever)
        },
    ) {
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
    }
}

/** 38 Distance units: only Pillion's own text; the console always gets m / km. */
@Composable
fun UnitsSheet(current: Units, onDismiss: () -> Unit, onPick: (Units) -> Unit) {
    PillionSheet(
        onDismiss,
        header = { SheetHeader(stringResource(R.string.distance_units), stringResource(R.string.units_line)) },
        footer = { PillionButton(stringResource(R.string.done), onDismiss, Modifier.fillMaxWidth(), size = ButtonSize.Sheet) },
    ) {
        RowGroup(
            RowSpec(
                stringResource(R.string.kilometres), stringResource(R.string.kilometres_line),
                trailing = Trailing.Radio(current == Units.KM), onClick = { onPick(Units.KM) },
            ),
            RowSpec(
                stringResource(R.string.miles), stringResource(R.string.miles_line),
                trailing = Trailing.Radio(current == Units.MI), onClick = { onPick(Units.MI) },
            ),
        )
    }
}

/** A licence's full text (About › Licences). */
@Composable
fun LicenceSheet(title: String, @androidx.annotation.RawRes vararg texts: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val body = remember(texts) {
        texts.joinToString("\n\n") { id -> context.resources.openRawResource(id).bufferedReader().use { it.readText() } }
    }
    PillionSheet(onDismiss, header = { SheetHeader(title) }) {
        FootNote(body)
    }
}
