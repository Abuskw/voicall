package com.voicall.voicecall.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Shared palette with PhoneScreen / OtpScreen / ProfileScreen
private val BgTop = Color(0xFF0B1220)
private val BgBottom = Color(0xFF070B12)
private val BottomBar = Color(0xFF0A101C)
private val SurfaceDark = Color(0xFF101826)
private val BorderIdle = Color(0xFF1F2A3C)
private val Accent = Color(0xFF22D3A7)
private val AccentInk = Color(0xFF04120E)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)
private val ErrorRed = Color(0xFFF87171)
private val ErrorSurface = Color(0xFF1D1317)
private val ErrorBorder = Color(0xFF4A2329)

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    var hasAgreed by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Scrollable main content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            ) {
                Spacer(Modifier.height(20.dp))

                // Brand header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Accent.copy(alpha = 0.22f),
                                        Accent.copy(alpha = 0.06f)
                                    )
                                )
                            )
                            .border(1.dp, Accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(Modifier.width(14.dp))

                    Column {
                        Text(
                            text = "Voicall",
                            style = TextStyle(
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            )
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Voice calls over the internet",
                            style = TextStyle(
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        )
                    }
                }

                Spacer(Modifier.height(36.dp))

                // Hero copy
                Text(
                    text = "Call people you know over the internet.",
                    style = TextStyle(
                        color = TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 34.sp,
                        letterSpacing = (-0.5).sp
                    )
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Make voice calls using Wi-Fi or mobile data. Data charges from your carrier may apply.",
                    style = TextStyle(
                        color = TextSecondary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                )

                Spacer(Modifier.height(28.dp))

                // Feature card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderIdle, RoundedCornerShape(20.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    WelcomeFeatureRow(
                        icon = Icons.Rounded.Call,
                        text = "Talk over Wi-Fi or mobile data"
                    )
                    WelcomeFeatureRow(
                        icon = Icons.Rounded.Sms,
                        text = "Sign in with your phone and a one-time code"
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Emergency warning card (softened dark red)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ErrorSurface)
                        .border(1.dp, ErrorBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ErrorRed.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = ErrorRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Not for emergency calls",
                            style = TextStyle(
                                color = ErrorRed,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "For emergencies in Nigeria, call 112 from your phone's dialer.",
                            style = TextStyle(
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            // Sticky bottom consent + CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BottomBar)
                    .border(width = 1.dp, color = BorderIdle.copy(alpha = 0.7f))
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                // Checkbox + agreement row (whole row tappable)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { hasAgreed = !hasAgreed }
                        .padding(vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = hasAgreed,
                        onCheckedChange = { hasAgreed = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = Accent,
                            uncheckedColor = BorderIdle,
                            checkmarkColor = AccentInk,
                            disabledCheckedColor = Accent.copy(alpha = 0.4f)
                        )
                    )

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = buildAnnotatedString {
                            append("I agree to the ")
                            withStyle(SpanStyle(color = TextSecondary)) {
                                append("Terms of Service")
                            }
                            append(" and ")
                            withStyle(SpanStyle(color = TextSecondary)) {
                                append("Privacy Policy")
                            }
                            append(".")
                        },
                        style = TextStyle(
                            color = TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    )
                }

                Spacer(Modifier.height(4.dp))

                TextButton(
                    onClick = {
                        SettingsActions.openUrl(context, SettingsActions.TERMS_URL)
                    },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        text = "Read the terms and privacy policy",
                        color = Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = onContinue,
                    enabled = hasAgreed,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = AccentInk,
                        disabledContainerColor = SurfaceDark,
                        disabledContentColor = TextMuted
                    ),
                    border = if (!hasAgreed) BorderStroke(1.dp, BorderIdle) else null,
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                        disabledElevation = 0.dp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = "Continue with phone number",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Accent,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.width(14.dp))

        Text(
            text = text,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}