package com.dantelin.healthjournal

import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.data.validateAttachment
import com.dantelin.healthjournal.domain.formatSleep
import com.dantelin.healthjournal.domain.joinSymptoms
import com.dantelin.healthjournal.domain.parseSleep
import com.dantelin.healthjournal.domain.sleepMinutes
import com.dantelin.healthjournal.domain.splitSymptoms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DomainTest {
    @Test
    fun symptomsRoundTripLikeWebVersion() {
        val text = joinSymptoms(setOf("cough", "low_fever"), "晚上咳得多")
        assertEquals("低烧、咳嗽\n晚上咳得多", text)
        assertEquals(setOf("low_fever", "cough") to "晚上咳得多", splitSymptoms(text))
    }

    @Test
    fun unknownSymptomTextIsKept() {
        assertEquals(emptySet<String>() to "头疼、低烧", splitSymptoms("头疼、低烧"))
        assertEquals(setOf("vomiting") to "", splitSymptoms("呕吐"))
    }

    @Test
    fun sleepFormats() {
        assertEquals("21:30–06:45", formatSleep("21:30", "06:45"))
        assertEquals("入睡 21:30", formatSleep("21:30", ""))
        assertEquals("醒来 06:45", formatSleep("", "06:45"))
        assertEquals("21:30", parseSleep("入睡 21:30").start)
        assertEquals("睡得不好", parseSleep("睡得不好").legacy)
        assertEquals(555, sleepMinutes("21:30", "06:45"))
        assertEquals(90, sleepMinutes("13:00", "14:30"))
        assertNull(sleepMinutes("21:30", "21:30"))
    }

    @Test
    fun attachmentSignatureMustMatch() {
        val pdf = "%PDF-1.7 test".encodeToByteArray()
        assertEquals("检查报告.pdf", validateAttachment("检查报告.PDF", pdf))
        assertFailsWith<UserError> { validateAttachment("x.png", pdf) }
        assertFailsWith<UserError> { validateAttachment("x.pdf", ByteArray(0)) }
    }
}
