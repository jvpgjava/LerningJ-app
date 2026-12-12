package br.org.educacao.mobile.features.tutor.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SseParserTest {

    @Test
    fun parsesNamedEventsInOrder() {
        val parser = SseParser()
        val events = parser.feed(
            "event: metadata\ndata: {\"a\":1}\n\nevent: delta\ndata: {\"text\":\"oi\"}\n\n",
        )
        assertEquals(
            listOf(
                RawSseEvent("metadata", "{\"a\":1}"),
                RawSseEvent("delta", "{\"text\":\"oi\"}"),
            ),
            events,
        )
    }

    @Test
    fun parsesChunksSplitMidLineAndMidEvent() {
        val parser = SseParser()
        assertTrue(parser.feed("event: del").isEmpty())
        assertTrue(parser.feed("ta\nda").isEmpty())
        assertTrue(parser.feed("ta: {\"text\":\"a\"}").isEmpty())
        assertEquals(
            listOf(RawSseEvent("delta", "{\"text\":\"a\"}")),
            parser.feed("\n\n"),
        )
    }

    @Test
    fun handlesCrlfCommentsAndUnknownFields() {
        val parser = SseParser()
        val events = parser.feed(
            ": heartbeat\r\nid: 7\r\nretry: 1000\r\nevent: done\r\ndata: {}\r\n\r\n",
        )
        assertEquals(listOf(RawSseEvent("done", "{}")), events)
    }

    @Test
    fun joinsMultipleDataLinesAndDefaultsEventName() {
        val parser = SseParser()
        val events = parser.feed("data: linha1\ndata: linha2\n\n")
        assertEquals(listOf(RawSseEvent("message", "linha1\nlinha2")), events)
    }

    @Test
    fun dataWithoutSpaceAfterColonIsKept() {
        val parser = SseParser()
        val events = parser.feed("event:error\ndata:{\"code\":\"x\"}\n\n")
        assertEquals(listOf(RawSseEvent("error", "{\"code\":\"x\"}")), events)
    }

    @Test
    fun finishFlushesEventWithoutTrailingBlankLine() {
        val parser = SseParser()
        assertTrue(parser.feed("event: done\ndata: {}").isEmpty())
        assertEquals(listOf(RawSseEvent("done", "{}")), parser.finish())
    }

    @Test
    fun blankLinesAndCommentsAloneEmitNothing() {
        val parser = SseParser()
        assertTrue(parser.feed("\n\n: ping\n\n").isEmpty())
        assertTrue(parser.finish().isEmpty())
    }
}
