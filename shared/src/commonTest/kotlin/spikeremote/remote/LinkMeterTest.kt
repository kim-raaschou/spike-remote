package spikeremote.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinkMeterTest {
    @Test
    fun reportsNormalAndSlowestAnswer() {
        // arrange
        var time = 0L
        val meter = LinkMeter { time }

        // act
        (1..10).forEach { id ->
            meter.ping()
            time += if (id == 4) 900 else 40
            meter.answered("{\"p\": $id}")
        }

        // assert
        assertEquals("Svartid fra hubben: 40 ms, langsomst 900 ms", meter.report())
        assertNull(meter.report())
    }

    @Test
    fun waitsForAnAnswerBeforeAskingAgain() {
        // arrange
        var time = 0L
        val meter = LinkMeter { time }
        meter.ping()

        // act
        time = 1000
        val early = meter.ping()
        time = 2500
        val late = meter.ping()

        // assert
        assertNull(early)
        assertEquals("{\"p\":2}\n", late)
    }

    @Test
    fun leavesOtherMessagesAlone() {
        // arrange
        val meter = LinkMeter { 0L }

        // act
        val ports = meter.answered("{\"ports\": {\"A\": 48}}")

        // assert
        assertFalse(ports)
        assertTrue(meter.answered("{\"p\": 1}"))
    }
}
