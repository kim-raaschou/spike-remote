package spikeremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import spikeremote.remote.ControlMode
import spikeremote.remote.GamepadButton
import spikeremote.remote.HELPER_KEYS
import spikeremote.remote.Gears
import spikeremote.remote.PORTS
import spikeremote.remote.Phase
import spikeremote.remote.PortDevice
import spikeremote.remote.PortRole
import spikeremote.remote.PortSetup
import spikeremote.remote.RemoteConfig
import spikeremote.remote.RemoteController
import spikeremote.remote.RemoteState
import spikeremote.remote.Sticks
import spikeremote.remote.TextSize

internal val Yellow = Color(0xFFFFCF00)
internal val Red = Color(0xFFE3000B)
internal val Green = Color(0xFF2EB82E)
internal val Panel = Color(0xFF1F2329)
internal val Track = Color(0xFF343A44)
internal val Light = Color(0xFFDCE0E6)
internal val Muted = Color(0xFFABB2BD)

@Composable
fun RemoteApp(controller: RemoteController) {
    val state by controller.state.collectAsState()
    var showSettings by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val scale = state.config.textSize.scale * windowScale(maxWidth, maxHeight)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            AppContent(state, controller, showSettings, onToggleSettings = { showSettings = !showSettings })
        }
    }
}

private fun windowScale(width: Dp, height: Dp): Float = minOf(width / 1500.dp, height / 1000.dp).coerceIn(1f, 2.5f)

@Composable
private fun AppContent(state: RemoteState, controller: RemoteController, showSettings: Boolean, onToggleSettings: () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Yellow,
        onPrimary = Color.Black,
        secondaryContainer = Yellow,
        onSecondaryContainer = Color.Black,
        onSurfaceVariant = Light,
        error = Red,
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101215), contentColor = Color.White) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                TopBar(state, controller, showSettings, onToggleSettings)
                Spacer(Modifier.height(12.dp))
                if (showSettings) {
                    SettingsPanel(
                        state = state,
                        onChange = controller::updateConfig,
                        onTest = controller::testPort,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Dashboard(state, controller, onToggleSettings, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TopBar(state: RemoteState, controller: RemoteController, showSettings: Boolean, onToggleSettings: () -> Unit) {
    val hub = @Composable { modifier: Modifier ->
        StatusPill(state.hubName ?: state.config.hubName.ifBlank { "SPIKE-hub" }, state.status, phaseColor(state.phase), modifier)
    }
    val gamepad = @Composable { modifier: Modifier ->
        val connected = state.gamepad != null
        StatusPill("Controller", if (connected) "Forbundet" else "Tryk på Home for at vække den", if (connected) Green else Color.Gray, modifier)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth > 800.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                hub(Modifier.weight(1f))
                gamepad(Modifier.weight(1f))
                ConnectButton(state, controller, Modifier.width(210.dp))
                SettingsButton(showSettings, onToggleSettings)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    hub(Modifier.weight(1f))
                    gamepad(Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ConnectButton(state, controller, Modifier.weight(1f))
                    SettingsButton(showSettings, onToggleSettings)
                }
            }
        }
    }
}

@Composable
private fun StatusPill(title: String, detail: String, color: Color, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(detail, fontSize = 14.sp, lineHeight = 18.sp, color = Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ConnectButton(state: RemoteState, controller: RemoteController, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    when (state.phase) {
        Phase.DISCONNECTED -> Button(controller::connect, modifier.height(52.dp), shape = shape) {
            Text("Forbind", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Phase.CONNECTING -> OutlinedButton(controller::disconnect, modifier.height(52.dp), shape = shape) {
            Text("Annullér", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Phase.CONNECTED -> OutlinedButton(controller::disconnect, modifier.height(52.dp), shape = shape) {
            Text("Afbryd", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsButton(open: Boolean, onToggle: () -> Unit) {
    OutlinedButton(onToggle, Modifier.height(52.dp), shape = RoundedCornerShape(14.dp)) {
        Text(if (open) "Færdig" else "Indstillinger", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Dashboard(state: RemoteState, controller: RemoteController, onOpenSettings: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth > maxHeight && maxWidth > 640.dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DrivePanel(state, controller, false, Modifier.weight(1.5f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MotorBoard(state, 1, controller, onOpenSettings, Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    LogPanel(state.log, 96.dp)
                }
            }
        } else {
            val short = maxHeight < 680.dp
            val page = if (short) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()
            Column(page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DrivePanel(state, controller, true, (if (short) Modifier.height(460.dp) else Modifier.weight(1f)).fillMaxWidth())
                MotorBoard(state, 2, controller, onOpenSettings)
                LogPanel(state.log, 56.dp)
            }
        }
    }
}

@Composable
private fun DrivePanel(state: RemoteState, controller: RemoteController, narrow: Boolean, modifier: Modifier) {
    val active = state.phase == Phase.CONNECTED
    val tank = state.config.mode == ControlMode.TANK

    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (narrow) {
            HelperKeys(state, controller, Modifier.fillMaxWidth())
            GearKeys(state, controller, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                HelperKeys(state, controller, Modifier.weight(1f))
                GearKeys(state, controller, Modifier.weight(2.6f))
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PadColumn("Venstre pind", if (tank) "venstre hjul" else "kør og drej", Modifier.weight(1f)) {
                StickPad(tank, Offset(if (tank) 0f else state.sticks.leftX, state.sticks.leftY), active, Yellow, Track, it, controller::leftStick)
            }
            PadColumn("Kryds", axisLabel(state.config, PortRole.DPAD_VERTICAL, PortRole.DPAD_HORIZONTAL), Modifier.width(96.dp)) {
                DPad(state.sticks, active, it, controller::dpad)
            }
            PadColumn("Højre pind", if (tank) "højre hjul" else state.helper?.let { "hjælpemotor $it" } ?: "ingen hjælpemotor", Modifier.weight(1f)) {
                StickPad(tank, Offset(if (tank) 0f else state.sticks.rightX, state.sticks.rightY), active, Yellow, Track, it, controller::rightStick)
            }
        }
        val stopping = GamepadButton.STOP in state.pressed
        Button(
            onClick = controller::stop,
            enabled = active || stopping,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (stopping) Color.White else Red,
                contentColor = if (stopping) Red else Color.White,
            ),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("STOP  (A / B)", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        if (state.gamepad == null) {
            Text(
                "Tastatur: piletaster eller WASD · mellemrum = stop",
                fontSize = 14.sp,
                color = Muted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun HelperKeys(state: RemoteState, controller: RemoteController, modifier: Modifier) {
    KeyGroup("Hjælpemotor", modifier) {
        KeyTile("ZL", "forrige", keyLook(GamepadButton.PREVIOUS_HELPER, state), Modifier.weight(1f).clickable(onClick = controller::previousHelper))
        KeyTile(state.helper ?: "–", if (state.helper == null) "ingen" else "valgt", if (state.helper == null) Look.IDLE else Look.CHOSEN, Modifier.weight(1f))
        KeyTile("L", "næste", keyLook(GamepadButton.NEXT_HELPER, state), Modifier.weight(1f).clickable(onClick = controller::nextHelper))
    }
}

@Composable
private fun GearKeys(state: RemoteState, controller: RemoteController, modifier: Modifier) {
    val percent = state.config.maxSpeedPercent
    val current = Gears.PERCENT.lastOrNull { it <= percent } ?: Gears.PERCENT.first()
    KeyGroup("Gear", modifier) {
        KeyTile("ZR", "ned", keyLook(GamepadButton.GEAR_DOWN, state), Modifier.weight(1f).clickable(onClick = controller::gearDown))
        Gears.PERCENT.forEachIndexed { index, gear ->
            val look = if (gear == current) Look.CHOSEN else Look.IDLE
            val shown = if (gear == current) percent else gear
            KeyTile("${index + 1}", "$shown%", look, Modifier.weight(1f).clickable { controller.setSpeed(gear) })
        }
        KeyTile("R", "op", keyLook(GamepadButton.GEAR_UP, state), Modifier.weight(1f).clickable(onClick = controller::gearUp))
    }
}

@Composable
private fun KeyGroup(title: String, modifier: Modifier, keys: @Composable RowScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Light)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = keys)
    }
}

private enum class Look(val background: Color, val text: Color, val detail: Color) {
    IDLE(Track, Color.White, Light),
    CHOSEN(Yellow, Color.Black, Color.Black),
    PRESSED(Color.White, Color.Black, Color.Black),
}

private fun keyLook(button: GamepadButton, state: RemoteState): Look = if (button in state.pressed) Look.PRESSED else Look.IDLE

@Composable
private fun KeyTile(label: String, detail: String, look: Look, modifier: Modifier) {
    Column(
        modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).background(look.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = look.text)
        Text(detail, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1, color = look.detail)
    }
}

@Composable
private fun DPad(sticks: Sticks, enabled: Boolean, modifier: Modifier, onMove: (x: Float, y: Float) -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        DPadKey(sticks.dpadY > 0f, enabled) { onMove(0f, if (it) 1f else 0f) }
        Row {
            DPadKey(sticks.dpadX < 0f, enabled) { onMove(if (it) -1f else 0f, 0f) }
            Box(Modifier.size(32.dp).background(Track))
            DPadKey(sticks.dpadX > 0f, enabled) { onMove(if (it) 1f else 0f, 0f) }
        }
        DPadKey(sticks.dpadY < 0f, enabled) { onMove(0f, if (it) -1f else 0f) }
    }
}

@Composable
private fun DPadKey(lit: Boolean, enabled: Boolean, onHold: (Boolean) -> Unit) {
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(if (lit) Yellow else Track).holdable(enabled, onHold))
}

@Composable
private fun Modifier.holdable(enabled: Boolean, onHold: (Boolean) -> Unit): Modifier {
    val hold by rememberUpdatedState(onHold)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown()
            hold(true)
            try {
                waitForUpOrCancellation()
            } finally {
                hold(false)
            }
        }
    }
}

@Composable
private fun PadColumn(title: String, detail: String, modifier: Modifier, pad: @Composable (Modifier) -> Unit) {
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        pad(Modifier.weight(1f).fillMaxWidth())
        Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(detail, fontSize = 15.sp, lineHeight = 20.sp, color = Light, maxLines = 1)
    }
}

@Composable
private fun LogPanel(lines: List<String>, height: Dp) {
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) listState.scrollToItem(lines.size - 1) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(Panel).padding(8.dp),
    ) {
        items(lines) { Text(it, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = Light) }
    }
}

@Composable
private fun SettingsPanel(state: RemoteState, onChange: (RemoteConfig) -> Unit, onTest: (String) -> Unit, modifier: Modifier) {
    val config = state.config
    val editable = state.phase == Phase.DISCONNECTED
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!editable) Text("Afbryd forbindelsen for at ændre hub og slot.", color = Yellow, fontSize = 15.sp)

        OutlinedTextField(
            value = config.hubName,
            onValueChange = { onChange(config.copy(hubName = it)) },
            label = { Text("Hubbens navn (tomt = første SPIKE-hub)") },
            singleLine = true,
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        )

        Section("Tekststørrelse") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextSize.entries.forEach { size ->
                    FilterChip(config.textSize == size, { onChange(config.copy(textSize = size)) }, { Text(size.label) })
                }
            }
        }

        Section("Styring") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(config.mode == ControlMode.JOYSTICK, { onChange(config.copy(mode = ControlMode.JOYSTICK)) }, { Text("Joystick") })
                FilterChip(config.mode == ControlMode.TANK, { onChange(config.copy(mode = ControlMode.TANK)) }, { Text("Tank (to pinde)") })
            }
        }

        Section("Porte på hubben") {
            Text(
                "Vælg, hvad hver port styrer. Test kører motoren frem i ét sekund. Kører den forkert vej, så skift Vend retning. Højre pind styrer én hjælpemotor ad gangen, og L eller motorens egen knap (X eller Y) skifter mellem dem. Det virker kun, når Styring er Joystick.",
                fontSize = 14.sp,
                color = Muted,
            )
            PORTS.forEach { port ->
                PortCard(
                    port = port,
                    setup = config.port(port),
                    connected = state.phase == Phase.CONNECTED,
                    device = state.devices?.get(port),
                    scanned = state.devices != null,
                    testing = state.testing == port,
                    onChange = { onChange(config.withPort(port, it)) },
                    onTest = { onTest(port) },
                )
            }
        }

        HorizontalDivider()

        Section("Hjulenes topfart: ${config.motorMaxSpeed} °/s") {
            Slider(
                value = config.motorMaxSpeed.toFloat(),
                onValueChange = { onChange(config.copy(motorMaxSpeed = (it / 50).roundToInt() * 50)) },
                valueRange = 200f..1100f,
            )
            Text("Farten i højeste gear. De lavere gear giver ${Gears.PERCENT.dropLast(1).joinToString()} % af den.", fontSize = 14.sp, color = Muted)
        }
        Section("Fart i sving: ${config.turnPercent} %") {
            Slider(
                value = config.turnPercent.toFloat(),
                onValueChange = { onChange(config.copy(turnPercent = (it / 5).roundToInt() * 5)) },
                valueRange = 10f..100f,
            )
            Text("Farten falder, jo mere du drejer. Ved fuldt udslag kører den med så meget af gearets fart. Gælder kun, når Styring er Joystick.", fontSize = 14.sp, color = Muted)
        }
        Section("Programslot på hubben: ${config.slot}") {
            Slider(
                value = config.slot.toFloat(),
                onValueChange = { onChange(config.copy(slot = it.roundToInt())) },
                valueRange = 0f..19f,
                steps = 18,
                enabled = editable,
            )
            Text("Styreprogrammet overskriver det, der ligger i dette slot.", fontSize = 14.sp, color = Muted)
        }
        TextButton(onClick = { onChange(RemoteConfig()) }, enabled = editable) { Text("Nulstil til standard") }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun PortCard(
    port: String,
    setup: PortSetup,
    connected: Boolean,
    device: PortDevice?,
    scanned: Boolean,
    testing: Boolean,
    onChange: (PortSetup) -> Unit,
    onTest: () -> Unit,
) {
    val unusedMotor = setup.role == PortRole.NONE && device?.isMotor == true
    val missingMotor = scanned && setup.role != PortRole.NONE && device?.isMotor != true
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Track).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(port, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Yellow, modifier = Modifier.width(32.dp))
            Text(
                when {
                    missingMotor -> "${device?.label ?: "Tom"} – her mangler en motor"
                    unusedMotor -> "${device?.label} – vælg en funktion"
                    device != null -> device.label
                    scanned -> "Tom"
                    else -> "Forbind for at se, hvad der sidder her"
                },
                fontSize = 15.sp,
                color = if (missingMotor || unusedMotor) Yellow else Light,
                modifier = Modifier.weight(1f),
            )
            if (connected && device?.isMotor == true) {
                OutlinedButton(onClick = onTest, enabled = !testing) { Text(if (testing) "Kører" else "Test") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PortRole.entries.forEach { role ->
                FilterChip(setup.role == role, { onChange(setup.copy(role = role)) }, { Text(role.label) })
            }
        }
        if (setup.role != PortRole.NONE) SwitchRow("Vend retning", setup.reversed) { onChange(setup.copy(reversed = it)) }
        if (setup.role == PortRole.HELPER) {
            Text("Vælges med knappen")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (HELPER_KEYS + null).forEach { key ->
                    FilterChip(setup.key == key, { onChange(setup.copy(key = key)) }, { Text(key?.name ?: "Ingen") })
                }
            }
        }
        if (setup.role.isTool) {
            Text("Fart: ${setup.toolSpeed} °/s")
            Slider(
                value = setup.toolSpeed.toFloat(),
                onValueChange = { onChange(setup.copy(toolSpeed = (it / 50).roundToInt() * 50)) },
                valueRange = 50f..1000f,
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

private fun axisLabel(config: RemoteConfig, vertical: PortRole, horizontal: PortRole): String {
    val up = config.portsWith(vertical)
    val side = config.portsWith(horizontal)
    return listOfNotNull("↕ $up".takeIf { up.isNotEmpty() }, "↔ $side".takeIf { side.isNotEmpty() })
        .joinToString("  ")
        .ifEmpty { "ledig" }
}

private fun phaseColor(phase: Phase): Color = when (phase) {
    Phase.DISCONNECTED -> Color.Gray
    Phase.CONNECTING -> Yellow
    Phase.CONNECTED -> Green
}

