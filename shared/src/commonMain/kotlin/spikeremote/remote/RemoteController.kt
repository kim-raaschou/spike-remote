package spikeremote.remote

import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import spikeremote.hub.BridgeProgram
import spikeremote.hub.HubConnector
import spikeremote.hub.HubEvent
import spikeremote.hub.SpikeHub

enum class Phase { DISCONNECTED, CONNECTING, CONNECTED }

data class RemoteState(
    val phase: Phase = Phase.DISCONNECTED,
    val status: String = "Ikke forbundet",
    val hubName: String? = null,
    val firmware: String? = null,
    val config: RemoteConfig = RemoteConfig(),
    val tracks: Tracks = Tracks.STOPPED,
    val tools: Tools = Tools.STOPPED,
    val sticks: Sticks = Sticks.CENTERED,
    val gamepad: String? = null,
    val pressed: Set<GamepadButton> = emptySet(),
    val devices: Map<String, PortDevice>? = null,
    val testing: String? = null,
    val chosenHelper: String? = null,
    val helperWaits: Boolean = false,
    val log: List<String> = emptyList(),
) {
    val helper: String?
        get() = config.helperPorts.let { ports -> chosenHelper.takeIf { it in ports } ?: ports.firstOrNull() }
}

class RemoteController(
    private val connector: HubConnector,
    private val store: ConfigStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(RemoteState(config = store.load()))
    val state: StateFlow<RemoteState> = _state.asStateFlow()

    private var hub: SpikeHub? = null
    private var session: Job? = null
    private var test: Job? = null
    private val clock = TimeSource.Monotonic.markNow()
    private var meter = LinkMeter { clock.elapsedNow().inWholeMilliseconds }

    fun connect() {
        if (_state.value.phase != Phase.DISCONNECTED) return
        session = scope.launch {
            _state.update { it.copy(phase = Phase.CONNECTING) }
            try {
                runSession()
            } catch (e: Exception) {
                log("Fejl: ${e.message ?: e::class.simpleName}")
                status("Forbindelsen mislykkedes")
            } finally {
                withContext(NonCancellable) { shutdown() }
            }
        }
    }

    fun disconnect() {
        val job = session ?: return
        scope.launch {
            withContext(NonCancellable) { shutdown() }
            job.cancel()
            status("Ikke forbundet")
        }
    }

    fun joystick(x: Float, y: Float) = when (_state.value.config.mode) {
        ControlMode.JOYSTICK -> leftStick(x, y)
        ControlMode.TANK -> DriveMixer.joystick(x, y, _state.value.config.turnPercent).let { sticks(Sticks(leftY = it.left, rightY = it.right)) }
    }

    fun leftStick(x: Float, y: Float) = steer { it.copy(leftX = x, leftY = y) }

    fun rightStick(x: Float, y: Float) = steer { it.copy(rightX = x, rightY = y) }

    fun dpad(x: Float, y: Float) = steer { it.copy(dpadX = x, dpadY = y) }

    fun sticks(sticks: Sticks) = steer { sticks }

    fun stop() {
        test?.cancel()
        _state.update { it.copy(testing = null) }
        sticks(Sticks.CENTERED)
    }

    fun testPort(port: String) {
        if (_state.value.phase != Phase.CONNECTED) return
        stop()
        test = scope.launch {
            _state.update { it.copy(testing = port) }
            delay(1000)
            _state.update { it.copy(testing = null) }
        }
    }

    fun nextHelper() = stepHelper(1)

    fun previousHelper() = stepHelper(-1)

    fun chooseHelper(port: String) {
        _state.update {
            if (port == it.helper) it else it.copy(chosenHelper = port, helperWaits = !it.sticks.rightCentered, tools = it.tools.copy(helper = null))
        }
    }

    fun chooseHelper(key: GamepadButton) {
        _state.value.config.helperWith(key)?.let(::chooseHelper)
    }

    private fun stepHelper(step: Int) {
        val current = _state.value
        val ports = current.config.helperPorts
        if (ports.isEmpty()) return
        chooseHelper(ports[(ports.indexOf(current.helper) + step).mod(ports.size)])
    }

    fun buttonsChanged(pressed: Set<GamepadButton>) {
        _state.update { it.copy(pressed = pressed) }
    }

    fun gamepadChanged(name: String?) {
        val previous = _state.value.gamepad
        _state.update { it.copy(gamepad = name, tracks = Tracks.STOPPED, tools = Tools.STOPPED, sticks = Sticks.CENTERED) }
        if (name != null) log("Controller tilsluttet: $name") else log("Controller mistet: $previous")
    }

    fun gearUp() = setSpeed(Gears.up(_state.value.config.maxSpeedPercent))

    fun gearDown() = setSpeed(Gears.down(_state.value.config.maxSpeedPercent))

    fun setSpeed(percent: Int) = updateConfig(_state.value.config.copy(maxSpeedPercent = percent))

    fun updateConfig(config: RemoteConfig) {
        store.save(config)
        _state.update { it.copy(config = config) }
    }

    private fun steer(change: (Sticks) -> Sticks) {
        _state.update {
            val sticks = change(it.sticks)
            val joystick = it.config.mode == ControlMode.JOYSTICK
            val waits = it.helperWaits && !sticks.rightCentered
            val helper = it.helper.takeIf { joystick && !waits }
            it.copy(
                sticks = sticks,
                tracks = if (joystick) DriveMixer.joystick(sticks.leftX, sticks.leftY, it.config.turnPercent) else DriveMixer.tank(sticks.leftY, sticks.rightY),
                tools = Tools(helper, DriveMixer.helper(sticks.rightX, sticks.rightY), sticks.dpadX, sticks.dpadY),
                helperWaits = waits,
            )
        }
    }

    private suspend fun runSession() {
        val config = _state.value.config
        val link = connector.connect(config.hubName) { status(it) }
        val connected = SpikeHub(link, scope)
        hub = connected
        _state.update { it.copy(hubName = link.name) }
        status("Forbundet til ${link.name}, læser info")
        val info = connected.handshake()
        log("Hub ${link.name}: firmware ${info.firmwareVersion}, pakke ${info.maxPacketSize} B, chunk ${info.maxChunkSize} B")
        _state.update { it.copy(firmware = info.firmwareVersion) }

        val ready = scope.launch {
            connected.events.first { it is HubEvent.Tunnel && it.text.contains("ready") }
        }
        val events = scope.launch { connected.events.collect(::onEvent) }
        try {
            status("Uploader styreprogram til slot ${config.slot}")
            connected.uploadAndStart(BridgeProgram.source, config.slot)
            status("Starter styreprogram")
            withTimeout(10_000) { ready.join() }
            _state.update { it.copy(phase = Phase.CONNECTED, tracks = Tracks.STOPPED, tools = Tools.STOPPED, sticks = Sticks.CENTERED) }
            status("Klar - kør!")
            driveLoop(connected)
        } finally {
            ready.cancel()
            events.cancel()
        }
    }

    private suspend fun driveLoop(connected: SpikeHub) {
        meter = LinkMeter { clock.elapsedNow().inWholeMilliseconds }
        var lastSent = emptyMap<String, Int>()
        var lastHold = emptySet<String>()
        var lastSpeeds = emptyMap<String, Int>()
        var lastTick = 0L
        var ticks = 0L
        while (true) {
            val current = _state.value
            val speeds = current.testing?.let { DriveMixer.testSpeeds(current.config, it) }
                ?: DriveMixer.motorSpeeds(current.config, current.tracks, current.tools)
            val released = (lastSpeeds.keys - speeds.keys).associateWith { 0 }
            lastSpeeds = speeds
            val next = speeds + released
            val hold = current.config.toolPorts
            if (DriveMixer.worthSending(lastSent, next) || hold != lastHold || ticks - lastTick >= 8) {
                connected.sendTunnel(DriveMixer.driveCommand(current.config, next))
                lastSent = next
                lastHold = hold
                lastTick = ticks
            }
            if (ticks % 40 == 20L) meter.ping()?.let { connected.sendTunnel(it) }
            meter.report()?.let(::log)
            ticks++
            delay(25)
        }
    }

    private fun onEvent(event: HubEvent) {
        when (event) {
            is HubEvent.Tunnel -> {
                val devices = PortDevice.parseReport(event.text)
                when {
                    meter.answered(event.text) -> Unit
                    devices != null -> _state.update { it.copy(devices = devices) }
                    !event.text.contains("ready") -> log("Hub: ${event.text}")
                }
            }
            is HubEvent.Console -> log("Hub-konsol: ${event.text}")
            HubEvent.ProgramStopped -> if (_state.value.phase == Phase.CONNECTED) {
                log("Styreprogrammet stoppede på hubben")
                session?.cancel()
            }
            HubEvent.Disconnected -> session?.cancel()
        }
    }

    private suspend fun shutdown() {
        val connected = hub
        hub = null
        if (connected != null) {
            runCatching { withTimeout(1000) { connected.sendTunnel(DriveMixer.STOP_COMMAND) } }
            runCatching { withTimeout(2000) { connected.stopProgram(_state.value.config.slot) } }
            runCatching { connected.close() }
            log("Afbrudt")
        }
        _state.update { it.copy(phase = Phase.DISCONNECTED, tracks = Tracks.STOPPED, tools = Tools.STOPPED, sticks = Sticks.CENTERED, firmware = null, devices = null, testing = null) }
    }

    private fun status(text: String) {
        _state.update { it.copy(status = text) }
        log(text)
    }

    private fun log(text: String) {
        println(text)
        _state.update { it.copy(log = (it.log + text).takeLast(60)) }
    }
}
