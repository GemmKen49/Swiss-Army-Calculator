package com.offline.calculator

import com.offline.calculator.calc.CalcMode
import com.offline.calculator.guide.Guide
import com.offline.calculator.guide.GuideTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    @Test
    fun everyTopicHasExactlyOneFullEntry() {
        for (topic in GuideTopic.entries) {
            assertEquals("entries for $topic", 1, Guide.all.count { it.topic == topic })
            val entry = Guide.entry(topic)
            assertTrue(entry.title.isNotBlank() && entry.summary.isNotBlank())
            assertTrue("$topic has no sections", entry.sections.isNotEmpty())
            for (section in entry.sections) {
                assertTrue("$topic: empty heading", section.heading.isNotBlank())
                assertTrue("$topic/${section.heading}: no points", section.points.isNotEmpty())
                assertTrue(section.points.all { it.isNotBlank() })
            }
        }
        assertEquals(GuideTopic.entries.size, Guide.all.size)
    }

    @Test
    fun everyCalculatorModeLeadsToItsOwnEntry() {
        val topics = CalcMode.entries.map { Guide.topicFor(it) }
        assertEquals(CalcMode.entries.size, topics.distinct().size)
        assertEquals(GuideTopic.TRIG, Guide.topicFor(CalcMode.TRIG))
        assertEquals("Calculator", Guide.entry(Guide.topicFor(CalcMode.DEFAULT)).title)
    }

    @Test
    fun toolsAreAlphabeticalWithHistoryAndSettingsLast() {
        val titles = Guide.all.map { it.title }
        assertEquals(listOf("History", "Settings"), titles.takeLast(2))
        val tools = titles.dropLast(2)
        assertEquals(tools.sortedBy { it.lowercase() }, tools)
    }
}
