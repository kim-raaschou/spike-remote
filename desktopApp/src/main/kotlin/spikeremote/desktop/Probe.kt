package spikeremote.desktop

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import spikeremote.hub.BridgeProgram
import spikeremote.hub.HubEvent
import spikeremote.hub.SpikeHub
import spikeremote.remote.DriveMixer
import kotlin.system.exitProcess

fun probe(nameFilter: String): Nothing = runBlocking {
    val config = FileConfigStore().load()
    val link = BluezConnector().connect(nameFilter) { println(it) }
    var ok = false
    coroutineScope {
        val hub = SpikeHub(link, this)
        val log = launch { hub.events.collect { println("event: $it") } }
        try {
            val info = hub.handshake()
            println("info: $info, write length ${link.maxWriteLength}")
            val ready = launch { hub.events.first { it is HubEvent.Tunnel && it.text.contains("ready") } }
            hub.uploadAndStart(BridgeProgram.source, config.slot) { print("\rupload ${(it * 100).toInt()} %") }
            println()
            withTimeout(10_000) { ready.join() }
            println("bridge is ready")
            hub.sendTunnel(DriveMixer.STOP_COMMAND)
            delay(1500)
            hub.stopProgram(config.slot)
            ok = true
        } finally {
            log.cancel()
            hub.close()
        }
    }
    println(if (ok) "PROBE OK" else "PROBE FAILED")
    exitProcess(if (ok) 0 else 1)
}
