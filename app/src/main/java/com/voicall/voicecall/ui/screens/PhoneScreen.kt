package com.voicall.voicecall.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppAnalytics
import com.voicall.voicecall.data.ErrorMapper
import com.voicall.voicecall.data.RequestOtpBody
import kotlinx.coroutines.launch

class PhoneViewModel : ViewModel() {
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun sendOtp(phone: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val res = ApiClient.api.requestOtp(RequestOtpBody(phone))
                if (res.isSuccessful) {
                    AppAnalytics.logEvent(AppAnalytics.OTP_REQUESTED)
                    onSuccess()
                } else error = ErrorMapper.fromResponse(res)
            } catch (e: Exception) {
                error = ErrorMapper.fromException(e)
            } finally {
                loading = false
            }
        }
    }
}

// Minimal premium palette
private val BgTop = Color(0xFF0B1220)
private val BgBottom = Color(0xFF070B12)
private val SurfaceDark = Color(0xFF101826)
private val BorderIdle = Color(0xFF1F2A3C)
private val Accent = Color(0xFF22D3A7)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)
private val ErrorRed = Color(0xFFF87171)

@Composable
fun PhoneScreen(
    onOtpSent: (phone: String) -> Unit,
    vm: PhoneViewModel = viewModel(),
) {
    var phone by remember { mutableStateOf(TextFieldValue()) }
    val digits = remember(phone.text) { phoneDigits(phone.text) }
    val canSubmit = digits.length >= 10 && !vm.loading

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .imePadding()
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.9f))

            // Brand mark
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Accent.copy(alpha = 0.22f), Accent.copy(alpha = 0.06f))
                        )
                    )
                    .border(1.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Voicall",
                style = TextStyle(
                    color = TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp
                )
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Call your people over data. No airtime.",
                style = TextStyle(
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(36.dp))

            // Phone input
            PremiumPhoneField(
                value = phone,
                onValueChange = { phone = it },
                enabled = !vm.loading,
                isError = vm.error != null,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = vm.error ?: "Enter a local or country-code number",
                color = if (vm.error != null) ErrorRed else TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )

            Spacer(Modifier.height(18.dp))

            // CTA
            Button(
                onClick = {
                    val normalizedPhone = phoneDigits(phone.text)
                    vm.sendOtp(normalizedPhone) { onOtpSent(normalizedPhone) }
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF04120E),
                    disabledContainerColor = SurfaceDark,
                    disabledContentColor = TextMuted
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    disabledElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                if (vm.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF04120E)
                    )
                } else {
                    Text(
                        text = "Send code",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                }
            }

            Spacer(Modifier.weight(1.1f))

            Text(
                text = "We’ll text you a 6-digit code. Standard data rates may apply.",
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun PremiumPhoneField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    enabled: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> ErrorRed.copy(alpha = 0.8f)
            focused -> Accent
            else -> BorderIdle
        },
        label = "border"
    )

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp
        ),
        cursorBrush = SolidColor(Accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        interactionSource = interaction,
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Subtle country/prefix hint or icon
                Text(
                    text = "+",
                    color = if (focused) Accent else TextMuted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "0801 234 5678",
                            color = TextMuted,
                            fontSize = 17.sp
                        )
                    }
                    inner()
                }
            }
        }
    )
}