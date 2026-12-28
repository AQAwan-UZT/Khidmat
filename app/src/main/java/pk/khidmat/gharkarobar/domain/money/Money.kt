package pk.khidmat.gharkarobar.domain.money

@JvmInline
value class Money(val paisa: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(paisa + other.paisa)

    operator fun minus(other: Money): Money = Money(paisa - other.paisa)

    operator fun unaryMinus(): Money = Money(-paisa)

    val isNegative: Boolean get() = paisa < 0

    val isZero: Boolean get() = paisa == 0L

    fun format(): String {
        val abs = kotlin.math.abs(paisa)
        val rupees = abs / 100
        val remainder = (abs % 100).toInt()
        val grouped = groupThousands(rupees)
        val sign = if (paisa < 0) "-" else ""
        return if (remainder == 0) {
            "${sign}Rs $grouped"
        } else {
            "${sign}Rs $grouped.${remainder.toString().padStart(2, '0')}"
        }
    }

    override fun compareTo(other: Money): Int = paisa.compareTo(other.paisa)

    companion object {
        fun parse(input: String): Money {
            val raw = input.trim()
            if (raw.isEmpty()) throw IllegalArgumentException("Amount is required")
            if (raw.startsWith("-")) throw IllegalArgumentException("Amount must not be negative")
            val normalized = raw.replace(",", "")
            if (!normalized.matches(Regex("""\d+(\.\d{1,2})?"""))) {
                throw IllegalArgumentException("Invalid amount: $input")
            }
            val parts = normalized.split(".")
            val rupees = parts[0].toLongOrNull() ?: throw IllegalArgumentException("Invalid amount: $input")
            val paisaPart = when (parts.size) {
                1 -> 0L
                2 -> {
                    val p = parts[1]
                    when (p.length) {
                        1 -> (p.toLong() * 10)
                        2 -> p.toLong()
                        else -> throw IllegalArgumentException("Invalid amount: $input")
                    }
                }
                else -> throw IllegalArgumentException("Invalid amount: $input")
            }
            val total = rupees * 100 + paisaPart
            if (total < 0) throw IllegalArgumentException("Invalid amount: $input")
            return Money(total)
        }

        private fun groupThousands(value: Long): String {
            val s = value.toString()
            val sb = StringBuilder()
            var count = 0
            for (i in s.length - 1 downTo 0) {
                sb.append(s[i])
                count++
                if (count == 3 && i != 0) {
                    sb.append(',')
                    count = 0
                }
            }
            return sb.reverse().toString()
        }
    }
}
