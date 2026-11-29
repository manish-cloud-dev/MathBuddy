package com.example.mathbuddy

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MultiplicationViewModelTest {

    private lateinit var viewModel: MultiplicationViewModel

    @Before
    fun setUp() {
        viewModel = MultiplicationViewModel(Application())
    }

    @Test
    fun `parseSpokenNumber converts numeric digit strings accurately`() {
        assertEquals(0, NumberParser.parseSpokenNumber("0"))
        assertEquals(6, NumberParser.parseSpokenNumber("6"))
        assertEquals(24, NumberParser.parseSpokenNumber("24"))
        assertEquals(100, NumberParser.parseSpokenNumber("100"))
    }

    @Test
    fun `parseSpokenNumber converts single and compound number words accurately`() {
        assertEquals(6, NumberParser.parseSpokenNumber("six"))
        assertEquals(12, NumberParser.parseSpokenNumber("twelve"))
        assertEquals(24, NumberParser.parseSpokenNumber("twenty-four"))
        assertEquals(63, NumberParser.parseSpokenNumber("sixty three"))
        assertEquals(81, NumberParser.parseSpokenNumber("eighty-one"))
        assertEquals(100, NumberParser.parseSpokenNumber("one hundred"))
    }

    @Test
    fun `parseSpokenNumber handles child speech homophones and sentences`() {
        assertEquals(2, NumberParser.parseSpokenNumber("to"))
        assertEquals(2, NumberParser.parseSpokenNumber("too"))
        assertEquals(4, NumberParser.parseSpokenNumber("for"))
        assertEquals(8, NumberParser.parseSpokenNumber("ate"))
        assertEquals(6, NumberParser.parseSpokenNumber("I think it is six"))
    }

    @Test
    fun `parseSpokenNumber returns null for unrecognized or blank speech`() {
        assertNull(NumberParser.parseSpokenNumber(null))
        assertNull(NumberParser.parseSpokenNumber(""))
        assertNull(NumberParser.parseSpokenNumber("banana"))
    }

    @Test
    fun `numberToIndianSpeechWord formats products up to 100 naturally for TTS`() {
        assertEquals("six", NumberParser.numberToIndianSpeechWord(6))
        assertEquals("twenty four", NumberParser.numberToIndianSpeechWord(24))
        assertEquals("seventy two", NumberParser.numberToIndianSpeechWord(72))
        assertEquals("one hundred", NumberParser.numberToIndianSpeechWord(100))
    }

    @Test
    fun `sequential progression starts at 2x1 and advances table by table up to 10x10`() {
        var current = viewModel.uiState.value.question
        assertEquals(MultiplicationQuestion(2, 1), current)

        // Verify all 90 steps from 2x1 through 10x10
        for (expectedTable in 2..10) {
            for (expectedMultiplier in 1..10) {
                assertEquals(
                    MultiplicationQuestion(expectedTable, expectedMultiplier),
                    current
                )
                current = viewModel.getNextSequentialQuestion(current)
            }
        }

        // After 10x10, it should wrap back to 2x1
        assertEquals(MultiplicationQuestion(2, 1), current)
    }
}
