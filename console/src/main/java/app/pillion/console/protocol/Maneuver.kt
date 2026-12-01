package app.pillion.console.protocol

/** Turn types the console draws, with the wire letter (protocol/maneuvers.md). */
enum class Maneuver(val letter: Char) {
    LEFT('I'), RIGHT('J'),
    SLIGHT_LEFT('C'), SLIGHT_RIGHT('D'),
    SHARP_LEFT('E'), SHARP_RIGHT('F'),
    KEEP_LEFT('Z'), KEEP_RIGHT('X'),
    STRAIGHT('G'),
    UTURN('P'),
    RAMP_LEFT('K'), RAMP_RIGHT('L'),
    MERGE('V'),
    ROUNDABOUT('U'),
    FERRY('Y'),
    REROUTING('B'),
    ARRIVED('H'),
    CANCELLED('G'),
    ;

    /** Lowercase "approaching" letters never apply to these. */
    val hasNearForm: Boolean get() = this != REROUTING && this != ARRIVED && this != CANCELLED
}
