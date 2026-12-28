package com.voicall.voicecall.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.ErrorMapper
import com.voicall.voicecall.data.ProfileBody
import kotlinx.coroutines.launch

class ProfileViewModel : ViewModel() {
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun save(name: String, token: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val trimmed = name.trim()
                val res = ApiClient.api.updateProfile("Bearer $token", ProfileBody(trimmed))
                if (res.isSuccessful) {
                    // Fetch full profile to populate AppCache so Settings shows data instantly
                    try {
                        val meRes = ApiClient.api.getMe("Bearer $token")
                        val body = meRes.body()
                        if (meRes.isSuccessful && body != null) {
                            AppCache.profileName = body.user.name
                            AppCache.profilePhone = body.user.phone
                            AppCache.profilePhotoUrl = body.user.photoUrl
                            AppCache.markProfileLoaded()
                        } else {
                            AppCache.profileName = trimmed
                            AppCache.markProfileLoaded()
                        }
                    } catch (_: Exception) {
                        AppCache.profileName = trimmed
                        AppCache.markProfileLoaded()
                    }
                    onSuccess()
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

// Shared palette with PhoneScreen / OtpScreen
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
fun ProfileScreen(
    token: String,
    onSaved: () -> Unit,
    vm: ProfileViewModel = viewModel(),
) {
    var name by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    val trimmed = name.trim()
    val canSubmit = trimmed.length >= 2 && !vm.loading

    fun submit() {
        if (!canSubmit) return
        keyboard?.hide()
        vm.save(name, token, onSaved)
    }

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

            // Brand/profile badge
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
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "What's your name?",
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
                text = "People you call will see this name.",
                style = TextStyle(
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            PremiumNameField(
                value = name,
                onValueChange = { newValue ->
                    if (vm.error != null) vm.error = null
                    name = newValue.take(40)
                },
                enabled = !vm.loading,
                isError = vm.error != null,
                onDone = { submit() },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            // Reserved helper/error line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = vm.error ?: "Use the name your friends recognize",
                    color = if (vm.error != null) ErrorRed else TextMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = { submit() },
                enabled = canSubmit,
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
                        text = "Next",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                }
            }

            Spacer(Modifier.weight(1.1f))

            Text(
                text = "You can change this anytime in Settings.",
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
private fun PremiumNameField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    isError: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> ErrorRed.copy(alpha = 0.85f)
            focused -> Accent
            else -> BorderIdle
        },
        label = "nameBorder"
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
            letterSpacing = 0.2.sp
        ),
        cursorBrush = SolidColor(Accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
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
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = "Your name",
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