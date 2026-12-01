package com.actionflow.presentation.screens.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.actionflow.R
import com.actionflow.presentation.viewmodels.AuthViewModel
import com.actionflow.presentation.viewmodels.SEEDED_DEV_ACCOUNTS
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AuthBottomSheet(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    var selectedAccountIndex by remember { mutableStateOf(0) }
    var useDifferentAccount by remember { mutableStateOf(false) }
    var isSignUp by remember { mutableStateOf(false) }

    val selectedAccount = SEEDED_DEV_ACCOUNTS.getOrElse(selectedAccountIndex) { SEEDED_DEV_ACCOUNTS.first() }
    var customEmail by remember { mutableStateOf("") }
    var customPassword by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.user) {
        if (uiState.user != null) {
            onDismiss()
        }
    }

    val primaryEmerald = MaterialTheme.colorScheme.primary
    val cardSurface = MaterialTheme.colorScheme.surface
    val pillSurface = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant

    // Full-screen dimmed backdrop + bottom-anchored floating rounded card (Apple Account style)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(30.dp)
                ),
            shape = RoundedCornerShape(30.dp),
            color = cardSurface,
            shadowElevation = 24.dp,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Row: "ActionFlow Account" + Circular Close / Back Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (useDifferentAccount && isSignUp) "Create Account" else "ActionFlow Account",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = onSurface
                    )

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(onSurface.copy(alpha = 0.10f))
                            .clickable {
                                if (useDifferentAccount) {
                                    useDifferentAccount = false
                                    isSignUp = false
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Back",
                            tint = onSurface.copy(alpha = if (useDifferentAccount) 0.9f else 0.45f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Hero Identity Row: Dotted Emerald Halo + ActionFlow Logo + Subtitle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DottedLogoHalo(primaryColor = primaryEmerald)
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = if (useDifferentAccount && isSignUp) {
                            "Create your ActionFlow Account to collaborate with your team."
                        } else {
                            "Sign in to your ActionFlow Account on actionflow.app."
                        },
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Error Message
                uiState.error?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    )
                }

                AnimatedContent(
                    targetState = useDifferentAccount,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "authCardMode"
                ) { manualMode ->
                    if (!manualMode) {
                        // Quick Account Card Mode (matching Apple Account reference image)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Selected Account Rounded Pill Card
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(pillSurface)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(20.dp)
                                    )
                                    .clickable {
                                        selectedAccountIndex = (selectedAccountIndex + 1) % SEEDED_DEV_ACCOUNTS.size
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(primaryEmerald, Color(0xFF059669))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedAccount.first.take(2).uppercase(),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedAccount.first,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${selectedAccount.second} • Your account",
                                        fontSize = 12.sp,
                                        color = onSurfaceMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.UnfoldMore,
                                    contentDescription = "Switch Account",
                                    tint = onSurfaceMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Compact Account Switcher Row for all Current Login Accounts
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(SEEDED_DEV_ACCOUNTS) { (name, accEmail) ->
                                    val idx = SEEDED_DEV_ACCOUNTS.indexOfFirst { it.second == accEmail }
                                    val isSelected = idx == selectedAccountIndex
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                if (isSelected) primaryEmerald.copy(alpha = 0.20f)
                                                else pillSurface.copy(alpha = 0.5f)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) primaryEmerald.copy(alpha = 0.65f)
                                                else Color.White.copy(alpha = 0.06f),
                                                RoundedCornerShape(20.dp)
                                            )
                                            .clickable { if (idx >= 0) selectedAccountIndex = idx }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = name,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) primaryEmerald else onSurfaceMuted
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            // Centered Capsule "Sign In" Button (matching Apple pill CTA in ActionFlow Emerald)
                            Button(
                                onClick = {
                                    viewModel.login(selectedAccount.second, "Password123!")
                                },
                                enabled = !uiState.isLoading,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primaryEmerald,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 40.dp, vertical = 12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = "Sign In",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // "Use a different ActionFlow Account" link
                            TextButton(
                                onClick = {
                                    useDifferentAccount = true
                                    isSignUp = false
                                }
                            ) {
                                Text(
                                    text = "Use a different ActionFlow Account",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryEmerald
                                )
                            }
                        }
                    } else {
                        // Manual Email / Password & Sign Up Form
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (isSignUp) {
                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    label = { Text("Display Name") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            OutlinedTextField(
                                value = customEmail,
                                onValueChange = { customEmail = it },
                                label = { Text("Email address") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = customPassword,
                                onValueChange = { customPassword = it },
                                label = { Text("Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle password"
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            Button(
                                onClick = {
                                    if (isSignUp) {
                                        viewModel.signup(customEmail, customPassword, displayName)
                                    } else {
                                        viewModel.login(customEmail, customPassword)
                                    }
                                },
                                enabled = !uiState.isLoading && customEmail.isNotBlank() && customPassword.isNotBlank(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primaryEmerald,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = if (isSignUp) "Create Account" else "Sign In",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            TextButton(onClick = { isSignUp = !isSignUp }) {
                                Text(
                                    text = if (isSignUp) "Already have an account? Sign In" else "Create a new ActionFlow Account",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryEmerald
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DottedLogoHalo(primaryColor: Color) {
    Box(
        modifier = Modifier.size(62.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val palette = listOf(
                primaryColor,
                Color(0xFF34D399),
                Color(0xFF38BDF8),
                Color(0xFF818CF8),
                Color(0xFFC084FC),
                Color(0xFF10B981)
            )
            // Outer dotted ring (18 dots)
            val outerRadius = size.minDimension * 0.45f
            for (i in 0 until 18) {
                val angle = (2.0 * PI * i) / 18.0
                val x = cx + (outerRadius * cos(angle)).toFloat()
                val y = cy + (outerRadius * sin(angle)).toFloat()
                drawCircle(
                    color = palette[i % palette.size].copy(alpha = 0.85f),
                    radius = 2.2.dp.toPx(),
                    center = Offset(x, y)
                )
            }
            // Inner dotted ring (12 dots)
            val innerRadius = size.minDimension * 0.34f
            for (i in 0 until 12) {
                val angle = (2.0 * PI * i) / 12.0 + (PI / 12.0)
                val x = cx + (innerRadius * cos(angle)).toFloat()
                val y = cy + (innerRadius * sin(angle)).toFloat()
                drawCircle(
                    color = palette[(i + 2) % palette.size].copy(alpha = 0.55f),
                    radius = 1.6.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }
        Image(
            painter = painterResource(id = R.drawable.ic_actionflow_logo),
            contentDescription = "ActionFlow",
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
        )
    }
}
