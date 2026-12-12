package br.org.educacao.mobile.features.tutor.data

/** Evento SSE bruto: nome (`event:`) e dados (`data:` concatenados). */
data class RawSseEvent(val name: String, val data: String)

/**
 * Parser incremental de Server-Sent Events. Aceita chunks arbitrários
 * (inclusive no meio de uma linha), linhas LF/CRLF/CR, comentários (`:`),
 * múltiplas linhas `data:` e campos desconhecidos (`id:`, `retry:`).
 * Um evento só é emitido na linha em branco que o encerra; [finish]
 * descarrega um evento final sem linha em branco.
 */
class SseParser {
    private var buffer = ""
    private var eventName: String? = null
    private val dataLines = mutableListOf<String>()

    fun feed(chunk: String): List<RawSseEvent> {
        buffer += chunk
        val events = mutableListOf<RawSseEvent>()
        while (true) {
            val line = nextLine() ?: break
            processLine(line)?.let { events += it }
        }
        return events
    }

    fun finish(): List<RawSseEvent> {
        val events = mutableListOf<RawSseEvent>()
        if (buffer.isNotEmpty()) {
            val rest = buffer.removeSuffix("\r")
            buffer = ""
            processLine(rest)?.let { events += it }
        }
        dispatch()?.let { events += it }
        return events
    }

    private fun nextLine(): String? {
        val lf = buffer.indexOf('\n')
        val cr = buffer.indexOf('\r')
        return when {
            lf >= 0 && (cr < 0 || lf < cr) -> take(lf, 1)
            cr >= 0 && cr + 1 < buffer.length ->
                take(cr, if (buffer[cr + 1] == '\n') 2 else 1)
            else -> null
        }
    }

    private fun take(end: Int, terminatorLength: Int): String {
        val line = buffer.substring(0, end)
        buffer = buffer.substring(end + terminatorLength)
        return line
    }

    private fun processLine(line: String): RawSseEvent? {
        if (line.isEmpty()) return dispatch()
        if (line.startsWith(":")) return null
        val colon = line.indexOf(':')
        val field = if (colon >= 0) line.substring(0, colon) else line
        var value = if (colon >= 0) line.substring(colon + 1) else ""
        if (value.startsWith(" ")) value = value.substring(1)
        when (field) {
            "event" -> eventName = value
            "data" -> dataLines += value
        }
        return null
    }

    private fun dispatch(): RawSseEvent? {
        val name = eventName
        val data = dataLines.joinToString("\n")
        eventName = null
        dataLines.clear()
        if (name == null && data.isEmpty()) return null
        return RawSseEvent(name ?: "message", data)
    }
}
