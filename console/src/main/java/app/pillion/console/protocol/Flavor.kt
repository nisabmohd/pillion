package app.pillion.console.protocol

/**
 * Which frame set the console speaks (Hero's "featureType"). Not known for the Xpulse 210 yet:
 * protocol/open-questions.md #1. NAVIGATION and COMMON_FEATURES share the short nav frame and
 * type-2 call frame; they differ only in the battery frame. MUSIC is the rich console.
 */
enum class Flavor {
    NAVIGATION,
    COMMON_FEATURES,
    MUSIC,
    ;

    val isRich: Boolean get() = this == MUSIC
}
