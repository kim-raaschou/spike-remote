package spikeremote.remote

class LinkMeter(private val now: () -> Long) {
    private var sentId = 0
    private var sentAt: Long? = null
    private val answers = mutableListOf<Long>()

    fun ping(): String? {
        val waitingSince = sentAt
        if (waitingSince != null && now() - waitingSince < LOST_AFTER_MS) return null
        if (waitingSince != null) answers += now() - waitingSince
        sentId++
        sentAt = now()
        return "{\"p\":$sentId}\n"
    }

    fun answered(text: String): Boolean {
        val id = ANSWER.find(text)?.groupValues?.get(1)?.toInt() ?: return false
        val since = sentAt
        if (id == sentId && since != null) {
            answers += now() - since
            sentAt = null
        }
        return true
    }

    fun report(): String? {
        if (answers.size < REPORT_SIZE) return null
        val sorted = answers.sorted()
        answers.clear()
        return "Svartid fra hubben: ${sorted[sorted.size / 2]} ms, langsomst ${sorted.last()} ms"
    }

    private companion object {
        const val LOST_AFTER_MS = 2000L
        const val REPORT_SIZE = 10
        val ANSWER = Regex("\"p\"\\s*:\\s*(\\d+)")
    }
}
