package com.voicall.voicecall.ui.screens

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumberFormattingTest {
    @Test
    fun typingAfterFormattingKeepsTheCursorAfterTheNewDigit() {
        val afterFifthDigit = formatPhoneNumber(
            TextFieldValue("09044", TextRange(5)),
        )

        assertEquals("0904 4", afterFifthDigit.text)
        assertEquals(6, afterFifthDigit.selection.start)

        val nextDigit = TextFieldValue(
            text = afterFifthDigit.text + "1",
            selection = TextRange(afterFifthDigit.selection.end + 1),
        )
        val formatted = formatPhoneNumber(nextDigit)

        assertEquals("0904 41", formatted.text)
        assertEquals(7, formatted.selection.start)
    }
}
