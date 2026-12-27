package spikeremote.remote

val PORTS = listOf("A", "B", "C", "D", "E", "F")

enum class PortRole(val label: String) {
    NONE("Ikke brugt"),
    LEFT_WHEEL("Venstre hjul"),
    RIGHT_WHEEL("Højre hjul"),
    HELPER("Hjælpemotor (højre pind)"),
    DPAD_VERTICAL("Kryds op/ned"),
    DPAD_HORIZONTAL("Kryds venstre/højre"),
    ;

    val isTool: Boolean get() = this != NONE && this != LEFT_WHEEL && this != RIGHT_WHEEL
}

data class PortSetup(
    val role: PortRole = PortRole.NONE,
    val reversed: Boolean = false,
    val toolSpeed: Int = DEFAULT_TOOL_SPEED,
    val key: GamepadButton? = null,
)

const val DEFAULT_TOOL_SPEED = 300

data class PortDevice(val id: Int) {
    val isMotor: Boolean get() = id in MOTORS
    val label: String get() = MOTORS[id] ?: SENSORS[id] ?: "Ukendt enhed ($id)"

    companion object {
        private val MOTORS = mapOf(
            48 to "Mellem motor",
            49 to "Stor motor",
            65 to "Lille motor",
            75 to "Mellem motor",
            76 to "Stor motor",
        )
        private val SENSORS = mapOf(
            61 to "Farvesensor",
            62 to "Afstandssensor",
            63 to "Kraftsensor",
            64 to "Lysmatrix",
        )
        private val ENTRY = Regex("\"([A-F])\"\\s*:\\s*(\\d+)")

        fun parseReport(text: String): Map<String, PortDevice>? {
            if (!text.contains("\"ports\"")) return null
            return ENTRY.findAll(text).associate { it.groupValues[1] to PortDevice(it.groupValues[2].toInt()) }
        }
    }
}
