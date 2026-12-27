package spikeremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import spikeremote.remote.ControlMode
import spikeremote.remote.DriveMixer
import spikeremote.remote.PORTS
import spikeremote.remote.PortRole
import spikeremote.remote.PortSetup
import spikeremote.remote.RemoteConfig
import spikeremote.remote.RemoteController
import spikeremote.remote.RemoteState

@Composable
fun MotorBoard(state: RemoteState, columns: Int, controller: RemoteController, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val speeds = state.testing?.let { DriveMixer.testSpeeds(state.config, it) }
        ?: DriveMixer.motorSpeeds(state.config, state.tracks, state.tools)
    val ports = PORTS.filter { state.config.port(it).role != PortRole.NONE || state.devices?.get(it)?.isMotor == true }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ports.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { port ->
                    val setup = state.config.port(port)
                    val onClick = when (setup.role) {
                        PortRole.HELPER -> ({ controller.chooseHelper(port) })
                        PortRole.NONE -> ({ controller.updateConfig(state.config.withPort(port, setup.copy(role = PortRole.HELPER))) })
                        else -> onOpenSettings
                    }
                    MotorCard(state, port, speeds[port] ?: 0, onClick, Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (ports.none { state.config.port(it).role != PortRole.LEFT_WHEEL && state.config.port(it).role != PortRole.RIGHT_WHEEL }) {
            NoHelperCard(connected = state.devices != null, onOpenSettings)
        }
    }
}

@Composable
private fun NoHelperCard(connected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(2.dp, Track, shape).clickable(onClick = onClick).padding(12.dp)) {
        Text("Ingen hjælpemotor endnu", fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            if (connected) "Sæt en motor i en ledig port, så dukker den op her." else "Forbind til hubben, så finder appen motorerne.",
            fontSize = 15.sp,
            lineHeight = 19.sp,
            color = Light,
        )
    }
}

@Composable
private fun MotorCard(state: RemoteState, port: String, motorSpeed: Int, onClick: () -> Unit, modifier: Modifier) {
    val setup = state.config.port(port)
    val speed = if (setup.reversed) -motorSpeed else motorSpeed
    val limit = if (setup.role.isTool) setup.toolSpeed else state.config.motorMaxSpeed
    val problem = when {
        setup.role == PortRole.NONE -> "Tryk: brug som hjælpemotor"
        state.devices != null && state.devices[port]?.isMotor != true -> "Ingen motor i porten"
        else -> null
    }
    val chosen = setup.role == PortRole.HELPER && port == state.helper && state.config.mode == ControlMode.JOYSTICK
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(Track).border(2.dp, if (speed != 0) Yellow else if (chosen) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (setup.role == PortRole.NONE) Muted else Yellow),
                contentAlignment = Alignment.Center,
            ) { Text(port, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.Black) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    boardTitle(setup.role),
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    problem ?: settingsSummary(state.config, port, chosen),
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (problem != null) Yellow else Light,
                )
            }
            setup.key?.let { key ->
                KeyBadge(key.name, pressed = key in state.pressed)
                Spacer(Modifier.width(12.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("$speed", fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = if (speed != 0) Yellow else Muted)
                if (setup.role != PortRole.NONE) {
                    Text("af ${topSpeed(state.config, setup)}", fontSize = 14.sp, lineHeight = 17.sp, color = Light)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        SpeedBar(speed.toFloat() / limit)
    }
}

@Composable
private fun KeyBadge(label: String, pressed: Boolean) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (pressed) Color.White else Panel).border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (pressed) Color.Black else Color.White) }
}

@Composable
private fun SpeedBar(value: Float) {
    val amount = abs(value).coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Panel)) {
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
            if (value < 0f) Box(Modifier.fillMaxWidth(amount).fillMaxHeight().background(Red))
        }
        Box(Modifier.width(2.dp).fillMaxHeight().background(Color.Gray))
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            if (value > 0f) Box(Modifier.fillMaxWidth(amount).fillMaxHeight().background(Green))
        }
    }
}

private fun boardTitle(role: PortRole): String = when (role) {
    PortRole.NONE -> "Ikke brugt"
    PortRole.LEFT_WHEEL -> "Venstre hjul"
    PortRole.RIGHT_WHEEL -> "Højre hjul"
    else -> "Hjælpemotor"
}

private fun settingsSummary(config: RemoteConfig, port: String, chosen: Boolean): String {
    val setup = config.port(port)
    val tank = config.mode == ControlMode.TANK
    val control = when (setup.role) {
        PortRole.NONE -> ""
        PortRole.LEFT_WHEEL -> "Venstre pind"
        PortRole.RIGHT_WHEEL -> if (tank) "Højre pind" else "Venstre pind"
        PortRole.HELPER -> if (tank) "Kun i Joystick" else if (chosen) "Højre pind" else setup.key?.let { "Tryk ${it.name}" } ?: "Skift med L"
        PortRole.DPAD_VERTICAL -> "Kryds ↕"
        PortRole.DPAD_HORIZONTAL -> "Kryds ↔"
    }
    return listOfNotNull(control, "vendt".takeIf { setup.reversed }).joinToString(" · ")
}

private fun topSpeed(config: RemoteConfig, setup: PortSetup): Int =
    if (setup.role.isTool) setup.toolSpeed else config.motorMaxSpeed * config.maxSpeedPercent / 100
