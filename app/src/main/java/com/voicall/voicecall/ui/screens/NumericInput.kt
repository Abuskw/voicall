package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun formatPhoneNumber(input: String): String {
    val digits = input.filter(Char::isDigit).take(14)
    return if (digits.startsWith("234")) {
        buildString {
            append("+234")
            val rest = digits.drop(3)
            if (rest.isNotEmpty()) append(" ${rest.take(3)}")
            if (rest.length > 3) append(" ${rest.substring(3, minOf(6, rest.length))}")
            if (rest.length > 6) append(" ${rest.substring(6)}")
        }.trim()
    } else {
        buildString {
            append(digits.take(4))
            if (digits.length > 4) append(" ${digits.substring(4, minOf(7, digits.length))}")
            if (digits.length > 7) append(" ${digits.substring(7)}")
        }.trim()
    }
}

fun formatPhoneNumber(value: TextFieldValue): TextFieldValue {
    val formatted = formatPhoneNumber(value.text)

    fun mapCursor(position: Int): Int {
        val prefix = value.text.substring(0, position.coerceIn(0, value.text.length))
        val digitsBeforeCursor = prefix.count(Char::isDigit)
        if (digitsBeforeCursor == 0) {
            return prefix.length.coerceAtMost(formatted.length)
        }

        var digitsSeen = 0
        formatted.forEachIndexed { index, char ->
            if (char.isDigit() && ++digitsSeen == digitsBeforeCursor) {
                return index + 1
            }
        }
        return formatted.length
    }

    return TextFieldValue(
        text = formatted,
        selection = TextRange(
            mapCursor(value.selection.start),
            mapCursor(value.selection.end),
        ),
    )
}

fun phoneDigits(input: String): String = input.filter(Char::isDigit)

@Composable
fun PhoneNumberField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(formatPhoneNumber(it)) },
        label = { Text("Phone number") },
        placeholder = { Text("0801 234 5678") },
        supportingText = { Text("Enter a local or country-code number") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        singleLine = true,
        enabled = enabled,
        modifier = modifier,
    )
}

@Composable
fun OtpInput(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    DigitGroupInput(
        value = value,
        onValueChange = onValueChange,
        length = 6,
        groupSize = 3,
        enabled = enabled,
        modifier = modifier,
    )
}

@Composable
private fun DigitGroupInput(
    value: String,
    onValueChange: (String) -> Unit,
    length: Int,
    groupSize: Int,
    enabled: Boolean,
    label: String? = null,
    modifier: Modifier = Modifier,
) {
    val digits = value.filter(Char::isDigit).take(length)

    ColumnWithLabel(label = label, modifier = modifier) {
        BasicTextField(
            value = digits,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(length)) },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                ) {
                    repeat((length + groupSize - 1) / groupSize) { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(groupSize) { item ->
                                val index = group * groupSize + item
                                if (index >= length) return@repeat
                                val active = index == digits.length
                                val filled = index < digits.length
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .height(56.dp)
                                        .background(
                                            if (filled) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surface,
                                            RoundedCornerShape(12.dp),
                                        )
                                        .border(
                                            1.dp,
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(12.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (filled) digits[index].toString() else "",
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                }
                            }
                        }
                        if (group == 0 && length > groupSize) {
                            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ColumnWithLabel(
    label: String?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
        }
        content()
    }
}
