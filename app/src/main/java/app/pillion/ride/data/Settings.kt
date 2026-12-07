package app.pillion.ride.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pillion.console.protocol.Flavor
import app.pillion.ride.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.store by preferencesDataStore("pillion")

@Serializable
enum class PlaceKind { HOME, WORK, OTHER }

/** A place to ride to. [query] is what Google Maps gets: an address, a name, or a Maps link. */
@Serializable
data class Place(val kind: PlaceKind, val query: String, val label: String = "", val link: String = "") {
    val title: String get() = label.ifBlank { query.substringBefore(',').trim() }
    val line: String? get() = query.substringAfter(',', "").trim().ifEmpty { null }
}

@Serializable
data class Bike(val address: String, val name: String) {
    companion object {
        /**
         * Consoles advertise a code, not a name (the Xpulse 210 says `MDL0100000028139`). Show
         * "Your bike" for those (BUGS.md B11). Letters then 8+ digits, no spaces.
         */
        fun isConsoleCode(name: String): Boolean = Regex("^[A-Za-z]{0,4}\\d{8,}$").matches(name.trim())
    }
}

enum class Units { KM, MI }

/** Console alerts (screen 41). Music stays off until a rich console proves it. */
data class Alerts(
    val callerName: Boolean = true,
    val answerFromBike: Boolean = true,
    val missedCalls: Boolean = true,
    val smsCount: Boolean = true,
    val battery: Boolean = true,
    val music: Boolean = false,
)

data class AppSettings(
    val loaded: Boolean = false,
    val onboarded: Boolean = false,
    val bike: Bike? = null,
    val flavor: Flavor = Flavor.MUSIC, // "Full": the only type proven on the Xpulse 210 (docs/CONSOLE-TYPE.md)
    val alerts: Alerts = Alerts(),
    val bubble: Boolean = true,
    val units: Units = Units.KM,
    val places: List<Place> = emptyList(),
    val recent: List<Place> = emptyList(),
    val installedAt: Long = 0,
    val supportNextAt: Long = 0,
    val supportNever: Boolean = false,
) {
    val home: Place? get() = places.firstOrNull { it.kind == PlaceKind.HOME }
    val work: Place? get() = places.firstOrNull { it.kind == PlaceKind.WORK }
    val others: List<Place> get() = places.filter { it.kind == PlaceKind.OTHER }
}

/** Everything Pillion remembers, in one DataStore file on the phone. */
class Settings(private val context: Context, scope: CoroutineScope) {

    private val json = Json { ignoreUnknownKeys = true }

    val state: StateFlow<AppSettings> = context.store.data.map(::read)
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    init {
        scope.launch {
            context.store.edit { if (it[INSTALLED] == null) it[INSTALLED] = System.currentTimeMillis() }
        }
    }

    private fun read(p: Preferences) = AppSettings(
        loaded = true,
        onboarded = p[ONBOARDED] ?: false,
        bike = p[BIKE]?.let { runCatching { json.decodeFromString<Bike>(it) }.getOrNull() }
            ?.let { if (Bike.isConsoleCode(it.name)) it.copy(name = context.getString(R.string.your_bike)) else it },
        flavor = p[FLAVOR]?.let { runCatching { Flavor.valueOf(it) }.getOrNull() } ?: Flavor.MUSIC,
        alerts = Alerts(
            callerName = p[A_CALLER] ?: true,
            answerFromBike = p[A_ANSWER] ?: true,
            missedCalls = p[A_MISSED] ?: true,
            smsCount = p[A_SMS] ?: true,
            battery = p[A_BATTERY] ?: true,
            music = p[A_MUSIC] ?: false,
        ),
        bubble = p[BUBBLE] ?: true,
        units = if (p[UNITS] == Units.MI.name) Units.MI else Units.KM,
        places = p[PLACES]?.let { runCatching { json.decodeFromString<List<Place>>(it) }.getOrNull() }.orEmpty(),
        recent = p[RECENT]?.let { runCatching { json.decodeFromString<List<Place>>(it) }.getOrNull() }.orEmpty(),
        installedAt = p[INSTALLED] ?: System.currentTimeMillis(),
        supportNextAt = p[SUPPORT_NEXT] ?: 0,
        supportNever = p[SUPPORT_NEVER] ?: false,
    )

    suspend fun setOnboarded() = context.store.edit { it[ONBOARDED] = true }

    /** Dev smoke test only: back to the Welcome screen. */
    suspend fun resetOnboarded() = context.store.edit { it[ONBOARDED] = false }

    suspend fun setBike(bike: Bike?) = context.store.edit {
        // Console type is per bike: a new bike starts again from Full until its test says otherwise.
        val old = it[BIKE]?.let { s -> runCatching { json.decodeFromString<Bike>(s) }.getOrNull() }
        if (bike?.address != old?.address) it.remove(FLAVOR)
        if (bike == null) it.remove(BIKE) else it[BIKE] = json.encodeToString(Bike.serializer(), bike)
    }

    suspend fun setFlavor(flavor: Flavor) = context.store.edit { it[FLAVOR] = flavor.name }
    suspend fun setBubble(on: Boolean) = context.store.edit { it[BUBBLE] = on }
    suspend fun setUnits(units: Units) = context.store.edit { it[UNITS] = units.name }

    suspend fun setAlerts(alerts: Alerts) = context.store.edit {
        it[A_CALLER] = alerts.callerName
        it[A_ANSWER] = alerts.answerFromBike
        it[A_MISSED] = alerts.missedCalls
        it[A_SMS] = alerts.smsCount
        it[A_BATTERY] = alerts.battery
        it[A_MUSIC] = alerts.music
    }

    /** Home and Work are one each; a new one replaces the old. A blank query removes [old]. */
    suspend fun savePlace(place: Place, old: Place? = null) = context.store.edit {
        val list = state.value.places.toMutableList()
        if (old != null) list.remove(old)
        if (place.kind != PlaceKind.OTHER) list.removeAll { p -> p.kind == place.kind }
        if (place.query.isNotBlank()) list.add(place)
        it[PLACES] = json.encodeToString(LIST, list)
    }

    suspend fun removePlace(place: Place) = context.store.edit {
        it[PLACES] = json.encodeToString(LIST, state.value.places - place)
    }

    /** Most recent first, no repeats, at most [MAX_RECENT]. */
    suspend fun addRecent(place: Place) = context.store.edit {
        val r = place.copy(kind = PlaceKind.OTHER)
        val list = (listOf(r) + state.value.recent.filter { p -> p.query != r.query }).take(MAX_RECENT)
        it[RECENT] = json.encodeToString(LIST, list)
    }

    suspend fun snoozeSupport(days: Int) = context.store.edit {
        it[SUPPORT_NEXT] = System.currentTimeMillis() + days * DAY_MS
    }

    suspend fun neverAskSupport() = context.store.edit { it[SUPPORT_NEVER] = true }

    companion object {
        const val MAX_RECENT = 5
        const val DAY_MS = 24 * 60 * 60 * 1000L
        private val LIST = kotlinx.serialization.builtins.ListSerializer(Place.serializer())
        private val ONBOARDED = booleanPreferencesKey("onboarded")
        private val BIKE = stringPreferencesKey("bike")
        private val FLAVOR = stringPreferencesKey("flavor")
        private val A_CALLER = booleanPreferencesKey("alert_caller")
        private val A_ANSWER = booleanPreferencesKey("alert_answer")
        private val A_MISSED = booleanPreferencesKey("alert_missed")
        private val A_SMS = booleanPreferencesKey("alert_sms")
        private val A_BATTERY = booleanPreferencesKey("alert_battery")
        private val A_MUSIC = booleanPreferencesKey("alert_music")
        private val BUBBLE = booleanPreferencesKey("bubble")
        private val UNITS = stringPreferencesKey("units")
        private val PLACES = stringPreferencesKey("places")
        private val RECENT = stringPreferencesKey("recent")
        private val INSTALLED = longPreferencesKey("installed_at")
        private val SUPPORT_NEXT = longPreferencesKey("support_next_at")
        private val SUPPORT_NEVER = booleanPreferencesKey("support_never")
    }
}
