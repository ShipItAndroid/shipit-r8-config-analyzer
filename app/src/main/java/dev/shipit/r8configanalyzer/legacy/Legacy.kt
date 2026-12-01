package dev.shipit.r8configanalyzer.legacy

import dev.shipit.r8configanalyzer.export.Order

// Code from an older reporting feature. Nothing calls it any more,
// so R8 should remove all of it from a shrunk build.

class LegacyXmlExporter {
    fun export(orders: List<Order>): String {
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        builder.append("<orders count=\"").append(orders.size)
        builder.append("\">\n")
        for (order in orders) {
            builder.append("  <order id=\"")
            builder.append(escape(order.id))
            builder.append("\">\n")
            builder.append("    <customer>")
            builder.append(escape(order.customer))
            builder.append("</customer>\n")
            builder.append("    <total>")
            builder.append(order.totalCents)
            builder.append("</total>\n")
            builder.append("  </order>\n")
        }
        builder.append("</orders>\n")
        return builder.toString()
    }

    private fun escape(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}

class LegacyReportLayout(
    private val columnWidths: IntArray = intArrayOf(12, 28, 14),
) {
    fun render(orders: List<Order>): List<String> {
        val lines = mutableListOf<String>()
        lines += row("ID", "CUSTOMER", "TOTAL")
        lines += divider()
        for (order in orders) {
            val total = LegacyCurrencyTable.format(order.totalCents, "USD")
            lines += row(order.id, order.customer, total)
        }
        lines += divider()
        val sum = orders.sumOf { it.totalCents }
        lines += row("", "SUM", LegacyCurrencyTable.format(sum, "USD"))
        return lines
    }

    private fun row(vararg cells: String): String {
        return cells.mapIndexed { index, cell ->
            val width = columnWidths.getOrElse(index) { 10 }
            if (cell.length > width) {
                cell.take(width - 1) + "~"
            } else {
                cell.padEnd(width)
            }
        }.joinToString(" | ")
    }

    private fun divider(): String {
        return columnWidths.joinToString("-+-") { "-".repeat(it) }
    }
}

object LegacyCurrencyTable {
    private val symbols = mapOf(
        "USD" to "$",
        "EUR" to "€",
        "GBP" to "£",
        "JPY" to "¥",
        "INR" to "₹",
        "CHF" to "CHF ",
        "SEK" to "kr ",
        "PLN" to "zł ",
    )

    private val minorDigits = mapOf(
        "JPY" to 0,
        "KWD" to 3,
        "BHD" to 3,
    )

    fun format(amountMinor: Long, currency: String): String {
        val digits = minorDigits[currency] ?: 2
        val symbol = symbols[currency] ?: "$currency "
        if (digits == 0) {
            return symbol + amountMinor
        }
        var divisor = 1L
        repeat(digits) {
            divisor *= 10
        }
        val major = amountMinor / divisor
        val minor = (amountMinor % divisor).toString().padStart(digits, '0')
        return "$symbol$major.$minor"
    }

    fun convert(amountMinor: Long, rate: Double): Long {
        return Math.round(amountMinor * rate)
    }
}
