package com.example.mathbuddy

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MultiplicationViewModelTest {

    private lateinit var viewModel: MultiplicationViewModel

    @Before
    fun setUp() {
        // Basic Application instance works with unitTests.isReturnDefaultValues = true
        viewModel = MultiplicationViewModel(Application())
    }

    @Test
    fun `parseSpokenNumber converts numeric digit strings accurately`() {
        assertEquals(0, NumberParser.parseSpokenNumber("0"))
        assertEquals(6, NumberParser.parseSpokenNumber("6"))
        assertEquals(15, NumberParser.parseSpokenNumber("15"))
        assertEquals(50, NumberParser.parseSpokenNumber("50"))
    }

    @Test
    fun `parseSpokenNumber converts single number words accurately`() {
        assertEquals(0, NumberParser.parseSpokenNumber("zero"))
        assertEquals(1, NumberParser.parseSpokenNumber("one"))
        assertEquals(6, NumberParser.parseSpokenNumber("six"))
        assertEquals(6, NumberParser.parseSpokenNumber("SIX"))
        assertEquals(12, NumberParser.parseSpokenNumber("twelve"))
        assertEquals(19, NumberParser.parseSpokenNumber("nineteen"))
        assertEquals(20, NumberParser.parseSpokenNumber("twenty"))
    }

    @Test
    fun `parseSpokenNumber converts compound two-digit number words`() {
        assertEquals(21, NumberParser.parseSpokenNumber("twenty one"))
        assertEquals(24, NumberParser.parseSpokenNumber("twenty-four"))
        assertEquals(35, NumberParser.parseSpokenNumber("thirty five"))
        assertEquals(48, NumberParser.parseSpokenNumber("forty-eight"))
    }

    @Test
    fun `parseSpokenNumber handles child speech homophones and full sentences`() {
        assertEquals(2, NumberParser.parseSpokenNumber("to"))
        assertEquals(2, NumberParser.parseSpokenNumber("too"))
        assertEquals(4, NumberParser.parseSpokenNumber("for"))
        assertEquals(8, NumberParser.parseSpokenNumber("ate"))
        assertEquals(6, NumberParser.parseSpokenNumber("I think it is six"))
        assertEquals(18, NumberParser.parseSpokenNumber("answer is 18"))
    }

    @Test
    fun `parseSpokenNumber returns null for unrecognized or blank speech`() {
        assertNull(NumberParser.parseSpokenNumber(null))
        assertNull(NumberParser.parseSpokenNumber(""))
        assertNull(NumberParser.parseSpokenNumber("   "))
        assertNull(NumberParser.parseSpokenNumber("banana"))
        assertNull(NumberParser.parseSpokenNumber("I don't know"))
    }

    @Test
    fun `numberToIndianSpeechWord formats products naturally for TTS`() {
        assertEquals("six", NumberParser.numberToIndianSpeechWord(6))
        assertEquals("twelve", NumberParser.numberToIndianSpeechWord(12))
        assertEquals("twenty four", NumberParser.numberToIndianSpeechWord(24))
        assertEquals("fifty", NumberParser.numberToIndianSpeechWord(50))
    }

    @Test
    fun `generateGrade1Question always produces tables 1 to 5 multiplied by 1 to 10`() {
        var previous: MultiplicationQuestion? = null

        repeat(500) {
            val q = viewModel.generateGrade1Question(previous)
            assertTrue("Multiplicand ${q.multiplicand} out of range 1..5", q.multiplicand in 1..5)
            assertTrue("Multiplier ${q.multiplier} out of range 1..10", q.multiplier in 1..10)
            assertEquals(q.multiplicand * q.multiplier, q.product)
            assertTrue("Product ${q.product} out of range 1..50", q.product in 1..50)

            if (previous != null) {
                assertNotEquals("Consecutive questions should not be identical", previous, q)
            }
            previous = q
        }
    }
}
