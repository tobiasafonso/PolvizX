package com.example.stancetrees.domain.csv

//------------------------------------------------------------------#
//                        CsvDatasetParser                          #
//----Responsabilidad:----------------------------------------------#
//    - Parsear encabezados y muestras desde archivos CSV crudos    #
//    - Autodetectar columnas relevantes y mapear etiquetas Pro/Anti#
//------------------------------------------------------------------#

data class CsvConfig(
    val fileName: String,
    val fileBytes: ByteArray,
    val headers: List<String>,
    val colSamples: Map<String, List<String>>
)

data class AutoDetectedColumns(
    val textColumn: String,
    val stanceColumn: String?,
    val latitudeColumn: String?,
    val longitudeColumn: String?,
    val tweetIdColumn: String?,
    val isTwitterDataset: Boolean,
    val inferredStances: Map<String, String>
)

object CsvDatasetParser {

    private const val MAX_SAMPLE_ROWS = 300
    private const val MAX_UNIQUE_PER_COLUMN = 20

    // Parsea hasta MAX_SAMPLE_ROWS filas respetando comillas RFC-4180 y extrae muestras unicas
    fun parseHeadersAndSamples(fileName: String, fileBytes: ByteArray): CsvConfig {
        val rows = readCsvRows(fileBytes.decodeToString(), MAX_SAMPLE_ROWS)
        if (rows.isEmpty()) return CsvConfig(fileName, fileBytes, emptyList(), emptyMap())

        val headers = rows.first()
        val samples = collectColumnSamples(headers, rows.drop(1))
        return CsvConfig(
            fileName = fileName,
            fileBytes = fileBytes,
            headers = headers,
            colSamples = samples
        )
    }

    // Aplica heuristicas sobre nombres de columna para preseleccionar el mapeo en la UI
    fun detectDefaultColumns(config: CsvConfig): AutoDetectedColumns {
        var textCol = ""
        var stanceCol: String? = null
        var latCol: String? = null
        var lonCol: String? = null
        var tweetIdCol: String? = null

        config.headers.forEach { col ->
            val lower = col.lowercase()
            if (textCol.isEmpty() && isTextHeader(lower)) textCol = col
            if (stanceCol == null && isStanceHeader(lower)) stanceCol = col
            if (latCol == null && lower in setOf("lat", "latitude", "latitud")) latCol = col
            if (lonCol == null && lower in setOf("lon", "lng", "longitude", "longitud")) lonCol = col
            if (tweetIdCol == null && isTweetIdHeader(lower)) tweetIdCol = col
        }

        if (textCol.isEmpty() && config.headers.isNotEmpty()) {
            textCol = config.headers.first()
        }

        val samples = stanceCol?.let { config.colSamples[it] }.orEmpty()
        return AutoDetectedColumns(
            textColumn = textCol,
            stanceColumn = stanceCol,
            latitudeColumn = latCol,
            longitudeColumn = lonCol,
            tweetIdColumn = tweetIdCol,
            isTwitterDataset = tweetIdCol != null || config.fileName.lowercase().contains("tweet"),
            inferredStances = inferStanceMappings(samples)
        )
    }

    // Clasifica valores crudos de postura en Pro, Anti o Neutral (regla unica reutilizable)
    fun inferStanceMappings(rawValues: List<String>): Map<String, String> {
        return rawValues.associateWith { raw ->
            val lower = raw.lowercase()
            when {
                lower == "2" || lower == "2.0" || lower.contains("pro") || lower.contains("favor") -> "Pro"
                lower == "0" || lower == "0.0" || lower.contains("anti") ||
                    lower.contains("contra") || lower.contains("denial") || lower.contains("against") -> "Anti"
                else -> "Neutral"
            }
        }
    }

    private fun isTextHeader(lower: String): Boolean {
        if (isTweetIdHeader(lower)) return false
        return lower.contains("text") || lower.contains("document") ||
            lower.contains("tweet") || lower.contains("body")
    }

    private fun isStanceHeader(lower: String): Boolean {
        return lower.contains("stance") || lower.contains("label") ||
            lower.contains("sentiment") || lower.contains("category")
    }

    private fun isTweetIdHeader(lower: String): Boolean {
        return lower in setOf("id", "tweet_id", "tweetid", "status_id", "statusid")
    }

    private fun readCsvRows(content: String, maxRows: Int): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var cell = StringBuilder()
        var row = mutableListOf<String>()
        var inQuotes = false
        var idx = 0

        while (idx < content.length && rows.size < maxRows) {
            val ch = content[idx]
            when {
                ch == '"' -> {
                    val escapedQuote = inQuotes && idx + 1 < content.length && content[idx + 1] == '"'
                    if (escapedQuote) {
                        cell.append('"')
                        idx++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    row.add(cell.toString().trim())
                    cell = StringBuilder()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    row.add(cell.toString().trim())
                    cell = StringBuilder()
                    if (isNonEmptyRow(row)) rows.add(row)
                    row = mutableListOf()
                    if (ch == '\r' && idx + 1 < content.length && content[idx + 1] == '\n') idx++
                }
                else -> cell.append(ch)
            }
            idx++
        }

        if (row.isNotEmpty() || cell.isNotEmpty()) {
            row.add(cell.toString().trim())
            if (isNonEmptyRow(row)) rows.add(row)
        }
        return rows
    }

    private fun isNonEmptyRow(row: List<String>): Boolean {
        return row.isNotEmpty() && (row.size > 1 || row[0].isNotEmpty())
    }

    private fun collectColumnSamples(
        headers: List<String>,
        dataRows: List<List<String>>
    ): Map<String, List<String>> {
        val samples = headers.associateWith { LinkedHashSet<String>() }
        for (row in dataRows) {
            for (colIdx in 0 until minOf(headers.size, row.size)) {
                val value = row[colIdx]
                if (value.isNotEmpty()) {
                    samples[headers[colIdx]]?.add(value)
                }
            }
        }
        return samples.mapValues { it.value.take(MAX_UNIQUE_PER_COLUMN) }
    }
}
