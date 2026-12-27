package spikeremote.remote

enum class ControlMode { JOYSTICK, TANK }

enum class TextSize(val label: String, val scale: Float) {
    NORMAL("Normal", 1.25f),
    LARGE("Stor", 1.5f),
    LARGEST("Størst", 1.75f),
}

data class RemoteConfig(
    val hubName: String = "Hupsi",
    val ports: Map<String, PortSetup> = mapOf(
        "A" to PortSetup(PortRole.LEFT_WHEEL, reversed = true),
        "B" to PortSetup(PortRole.RIGHT_WHEEL),
    ),
    val maxSpeedPercent: Int = 25,
    val turnPercent: Int = 40,
    val motorMaxSpeed: Int = 1000,
    val mode: ControlMode = ControlMode.JOYSTICK,
    val slot: Int = 19,
    val textSize: TextSize = TextSize.NORMAL,
) {
    fun port(name: String): PortSetup = ports[name] ?: PortSetup()

    fun portsWith(role: PortRole): String = PORTS.filter { port(it).role == role }.joinToString("+")

    val helperPorts: List<String> get() = PORTS.filter { port(it).role == PortRole.HELPER }

    val toolPorts: Set<String> get() = ports.filterValues { it.role.isTool }.keys

    fun helperWith(key: GamepadButton): String? = helperPorts.firstOrNull { port(it).key == key }

    fun withPort(name: String, setup: PortSetup): RemoteConfig {
        val becomesHelper = setup.role == PortRole.HELPER && port(name).role != PortRole.HELPER
        val key = when {
            setup.role != PortRole.HELPER -> null
            becomesHelper && setup.key == null -> freeKey()
            else -> setup.key
        }
        val others = ports.mapValues { (_, other) -> if (key != null && other.key == key) other.copy(key = null) else other }
        return copy(ports = others + (name to setup.copy(key = key)))
    }

    private fun freeKey(): GamepadButton? = HELPER_KEYS.firstOrNull { helperWith(it) == null }

    fun toMap(): Map<String, String> = mapOf(
        "hubName" to hubName,
        "maxSpeedPercent" to maxSpeedPercent.toString(),
        "turnPercent" to turnPercent.toString(),
        "motorMaxSpeed" to motorMaxSpeed.toString(),
        "mode" to mode.name,
        "slot" to slot.toString(),
        "textScale" to textSize.name,
    ) + PORTS.flatMap { name ->
        val setup = port(name)
        listOf(
            "port.$name.role" to setup.role.name,
            "port.$name.reversed" to setup.reversed.toString(),
            "port.$name.speed" to setup.toolSpeed.toString(),
            "port.$name.key" to setup.key?.name.orEmpty(),
        )
    }

    companion object {
        fun fromMap(values: Map<String, String>): RemoteConfig {
            val defaults = RemoteConfig()
            return RemoteConfig(
                hubName = values["hubName"] ?: defaults.hubName,
                ports = readPorts(values) ?: readWheelPorts(values) ?: defaults.ports,
                maxSpeedPercent = values["maxSpeedPercent"]?.toIntOrNull()?.coerceIn(5, 100) ?: defaults.maxSpeedPercent,
                turnPercent = values["turnPercent"]?.toIntOrNull()?.coerceIn(10, 100) ?: defaults.turnPercent,
                motorMaxSpeed = values["motorMaxSpeed"]?.toIntOrNull()?.coerceIn(100, 1500) ?: defaults.motorMaxSpeed,
                mode = values["mode"]?.let { name -> ControlMode.entries.firstOrNull { it.name == name } } ?: defaults.mode,
                slot = values["slot"]?.toIntOrNull()?.coerceIn(0, 19) ?: defaults.slot,
                textSize = TextSize.entries.firstOrNull { it.name == values["textScale"] } ?: defaults.textSize,
            )
        }

        private fun readPorts(values: Map<String, String>): Map<String, PortSetup>? {
            if (PORTS.none { "port.$it.role" in values }) return null
            val ports = PORTS.associateWith { name ->
                PortSetup(
                    role = readRole(values["port.$name.role"]),
                    reversed = values["port.$name.reversed"].toBoolean(),
                    toolSpeed = (values["port.$name.speed"] ?: values["toolSpeed"])?.toIntOrNull()?.coerceIn(50, 1000)
                        ?: DEFAULT_TOOL_SPEED,
                    key = HELPER_KEYS.firstOrNull { it.name == values["port.$name.key"] },
                )
            }
            val unassigned = ports.filter { (name, setup) -> setup.role == PortRole.HELPER && "port.$name.key" !in values }
            return unassigned.entries.fold(RemoteConfig(ports = ports - unassigned.keys)) { config, (name, setup) ->
                config.withPort(name, setup)
            }.ports
        }

        private fun readRole(name: String?): PortRole = when (name) {
            "LIFT", "SWING", "TRIGGERS" -> PortRole.HELPER
            else -> PortRole.entries.firstOrNull { it.name == name } ?: PortRole.NONE
        }

        private fun readWheelPorts(values: Map<String, String>): Map<String, PortSetup>? {
            val left = values["leftPort"]?.takeIf { it in PORTS } ?: return null
            val right = values["rightPort"]?.takeIf { it in PORTS } ?: return null
            return mapOf(
                right to PortSetup(PortRole.RIGHT_WHEEL, values["invertRight"].toBoolean()),
                left to PortSetup(PortRole.LEFT_WHEEL, values["invertLeft"].toBoolean()),
            )
        }
    }
}

interface ConfigStore {
    fun load(): RemoteConfig
    fun save(config: RemoteConfig)
}
