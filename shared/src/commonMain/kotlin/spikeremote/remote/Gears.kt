package spikeremote.remote

object Gears {
    val PERCENT = listOf(5, 10, 15, 25, 50, 75, 100)

    fun up(percent: Int): Int = PERCENT.firstOrNull { it > percent } ?: PERCENT.last()

    fun down(percent: Int): Int = PERCENT.lastOrNull { it < percent } ?: PERCENT.first()
}
