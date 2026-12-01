package app.pillion.console.protocol

/**
 * Which frame set the console speaks (Hero's "featureType"). The Xpulse 210 shows MUSIC frames and
 * nothing on NAVIGATION (bench, 2026-12-01). Riders pick or test it: docs/CONSOLE-TYPE.md. NAVIGATION and COMMON_FEATURES share the short nav frame and
 * type-2 call frame; they differ only in the battery frame. MUSIC is the rich console.
 */
enum class Flavor {
    NAVIGATION,
    COMMON_FEATURES,
    MUSIC,
    ;

    val isRich: Boolean get() = this == MUSIC
}
