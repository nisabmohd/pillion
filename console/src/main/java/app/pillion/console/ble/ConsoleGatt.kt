package app.pillion.console.ble

import java.util.UUID

/**
 * GATT layout of the console (protocol/bluetooth.md). Telit Terminal I/O, or an alternate vendor
 * with the same four roles. RX/TX are named from the console's side: we write RX, it notifies TX.
 */
internal data class ConsoleGatt(
    val label: String,
    val service: UUID,
    val rxData: UUID,
    val txData: UUID,
    val rxCredits: UUID,
    val txCredits: UUID,
) {
    companion object {
        val TIO = ConsoleGatt(
            label = "TIO FEFB",
            service = UUID.fromString("0000fefb-0000-1000-8000-00805f9b34fb"),
            rxData = UUID.fromString("00000001-0000-1000-8000-008025000000"),
            txData = UUID.fromString("00000002-0000-1000-8000-008025000000"),
            rxCredits = UUID.fromString("00000003-0000-1000-8000-008025000000"),
            txCredits = UUID.fromString("00000004-0000-1000-8000-008025000000"),
        )
        val ALT = ConsoleGatt(
            label = "ALT E837D9A2",
            service = UUID.fromString("e837d9a2-9c49-4493-9547-8e6918a59ca8"),
            rxData = UUID.fromString("64aecb40-849a-44f1-934f-addc4b316423"),
            txData = UUID.fromString("b792a4bb-db87-436a-9066-db63c5fb3f00"),
            rxCredits = UUID.fromString("f535dd6e-7975-4abd-9719-491e38a81179"),
            txCredits = UUID.fromString("36e8614b-2ded-45c1-9ad3-c9f59a01f21e"),
        )
        val ALL = listOf(TIO, ALT)

        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val MTU = 65
        const val INITIAL_CREDITS = 10
    }
}
