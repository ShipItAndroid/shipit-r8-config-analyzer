package dev.shipit.r8configanalyzer.export

data class Order(
    val id: String,
    val customer: String,
    val totalCents: Long,
)

interface Exporter {
    val label: String

    fun export(orders: List<Order>): String
}

class CsvExporter : Exporter {
    override val label = "CSV"

    override fun export(orders: List<Order>): String {
        val header = "id,customer,total"
        val rows = orders.map { order ->
            "${order.id},${order.customer},${order.totalCents / 100.0}"
        }
        return (listOf(header) + rows).joinToString("\n")
    }
}

class JsonExporter : Exporter {
    override val label = "JSON"

    override fun export(orders: List<Order>): String {
        val items = orders.joinToString(",") { order ->
            "{\"id\":\"${order.id}\",\"total\":${order.totalCents}}"
        }
        return "[$items]"
    }
}
