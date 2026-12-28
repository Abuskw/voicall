package com.voicall.voicecall.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppAnalytics
import com.voicall.voicecall.data.ErrorMapper
import com.voicall.voicecall.data.RequestOtpBody
import com.voicall.voicecall.data.VerifyOtpBody
import com.voicall.voicecall.data.VerifyOtpResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class OtpViewModel : ViewModel() {
    var loading by mutableStateOf(false)
    var resending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun resend(phone: String, onSuccess: () -> Unit) {
        if (loading || resending) return

        viewModelScope.launch {
            resending = true
            error = null
            try {
                val res = ApiClient.api.requestOtp(RequestOtpBody(phone))
                if (res.isSuccessful) {
                    AppAnalytics.logEvent(AppAnalytics.OTP_RESENT)
                    onSuccess()
                } else error = ErrorMapper.fromResponse(res)
            } catch (e: Exception) {
                error = ErrorMapper.fromException(e)
            } finally {
                resending = false
            }
        }
    }

    fun verify(phone: String, code: String, onSuccess: (VerifyOtpResponse) -> Unit) {
        if (loading || resending) return

        viewModelScope.launch {
            loading = true
            error = null
            try {
                val res = ApiClient.api.verifyOtp(VerifyOtpBody(phone, code))
                val body = res.body()
                if (res.isSuccessful && body != null) {
                    if (!body.token.isNullOrBlank()) {
                        AppAnalytics.logPhoneLogin()
                    }
                    onSuccess(body)
                } else {
                    error = ErrorMapper.fromResponse(res)
                }
            } catch (e: Exception) {
                error = ErrorMapper.fromException(e)
            } finally {
                loading = false
            }
        }
    }
}

// Shared palette with PhoneScreen
private val BgTop = Color(0xFF0B1220)
private val BgBottom = Color(0xFF070B12)
private val SurfaceDark = Color(0xFF101826)
private val BorderIdle = Color(0xFF1F2A3C)
private val Accent = Color(0xFF22D3A7)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)
private val ErrorRed = Color(0xFFF87171)
private val AccentInk = Color(0xFF04120E)

@Composable
fun OtpScreen(
    phone: String,
    onResult: (VerifyOtpResponse) -> Unit,
    onChangePhone: () -> Unit,
    vm: OtpViewModel = viewModel(),
) {
    var code by remember { mutableStateOf("") }
    var resendSeconds by remember(phone) { mutableIntStateOf(60) }

    LaunchedEffect(phone) {
        while (resendSeconds > 0) {
            delay(1_000)
            resendSeconds--
        }
    }

    val canVerify = code.length == 6 && !vm.loading && !vm.resending
    val formattedPhone = formatPhoneNumber(phone)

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

            // Brand/security badge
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
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Enter the 6-digit code",
                style = TextStyle(
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp
                ),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = buildAnnotatedString {
                    append("We sent a code to ")
                    withStyle(
                        SpanStyle(
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append(formattedPhone)
                    }
                    append(".")
                },
                style = TextStyle(
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            PremiumOtpInput(
                value = code,
                onValueChange = { newValue ->
                    if (vm.error != null) vm.error = null
                    code = newValue
                },
                enabled = !vm.loading && !vm.resending,
                isError = vm.error != null,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            // Reserve inline helper/error space
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = vm.error ?: "Enter the code from your SMS",
                    color = if (vm.error != null) ErrorRed else TextMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = { vm.verify(phone, code, onResult) },
                enabled = canVerify,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = AccentInk,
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
                        color = AccentInk
                    )
                } else {
                    Text(
                        text = "Verify",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Clean resend / change-number row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val resendEnabled = resendSeconds == 0 && !vm.loading && !vm.resending

                TextButton(
                    enabled = resendEnabled,
                    onClick = {
                        vm.resend(phone) {
                            code = ""
                            resendSeconds = 60
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = when {
                            vm.resending -> "Sending…"
                            resendSeconds > 0 -> "Resend in ${resendSeconds}s"
                            else -> "Resend code"
                        },
                        fontSize = 13.sp,
                        fontWeight = if (resendEnabled) FontWeight.Medium else FontWeight.Normal,
                        color = when {
                            vm.resending -> TextSecondary
                            resendEnabled -> Accent
                            else -> TextMuted
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(TextMuted.copy(alpha = 0.5f))
                )

                TextButton(
                    enabled = !vm.loading && !vm.resending,
                    onClick = onChangePhone,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Change number",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.weight(1.1f))

            Text(
                text = "For your security, never share this code with anyone.",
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
private fun PremiumOtpInput(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val activeIndex = if (focused && value.length < 6) value.length else -1

    Box(
        modifier = modifier
            .height(58.dp)
            .alpha(if (enabled) 1f else 0.65f),
        contentAlignment = Alignment.Center
    ) {
        // Visual boxes behind the transparent text field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until 6) {
                val digit = value.getOrNull(i)
                val isActive = i == activeIndex

                val borderColor by animateColorAsState(
                    targetValue = when {
                        isError -> ErrorRed.copy(alpha = 0.85f)
                        isActive -> Accent
                        digit != null -> Accent.copy(alpha = 0.4f)
                        else -> BorderIdle
                    },
                    label = "otpBorder$i"
                )

                val bgColor by animateColorAsState(
                    targetValue = if (isActive) Accent.copy(alpha = 0.09f) else SurfaceDark,
                    label = "otpBg$i"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(bgColor)
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (digit != null) {
                        Text(
                            text = digit.toString(),
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (isActive) {
                        // Subtle cursor bar
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Accent)
                        )
                    }
                }

                if (i < 5) {
                    Spacer(
                        Modifier.width(
                            if (i == 2) 16.dp else 8.dp
                        )
                    )
                }
            }
        }

        // Invisible field capturing input & focus
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                val digitsOnly = raw.filter { it.isDigit() }.take(6)
                onValueChange(digitsOnly)
            },
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = Color.Transparent,
                fontSize = 1.sp
            ),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            interactionSource = interaction,
            modifier = Modifier.matchParentSize()
        )
    }
}