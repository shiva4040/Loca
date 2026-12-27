package com.loca.app.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.loca.app.R
import com.loca.app.core.design.*
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToSignup: () -> Unit,
    viewModel: AuthViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val playSound = rememberInteractionSound()

    // Pre-warm Render backend as soon as LoginScreen opens so Google/Email login is instant
    LaunchedEffect(Unit) {
        runCatching {
            com.loca.app.LocaApplication.instance.networkService.apiGet("/health")
        }
    }

    val obsidianFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LocaColors.VioletCore,
        unfocusedBorderColor = LocaColors.Hairline,
        focusedTextColor = LocaColors.TextPrimary,
        unfocusedTextColor = LocaColors.TextPrimary,
        focusedLabelColor = LocaColors.VioletBright,
        unfocusedLabelColor = LocaColors.TextSecondary,
        focusedContainerColor = LocaColors.ObsidianElevated,
        unfocusedContainerColor = Color(0xFF0E0E12),
        cursorColor = LocaColors.VioletBright
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // HorizonX-inspired ambient shader hero backdrop (auth hero only)
        HorizonShaderBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Live engine pill
            AgentStatusPill(
                label = if (uiState.isLoading) "AUTHENTICATING" else "LOCA SAFETY NETWORK",
                active = true,
                accentColor = if (uiState.isLoading) LocaColors.VioletBright else LocaColors.SafetyGreen
            )

            Spacer(modifier = Modifier.height(22.dp))

            // App Brand Mark
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFFA78BFA), Color(0xFF7C3AED), Color(0xFF4C1D95))
                        )
                    )
                    .border(1.dp, Color(0x88DDD6FE), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "LOCA",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp,
                    color = LocaColors.TextPrimary
                )
            )

            Text(
                text = "Family & Personal Safety Platform",
                style = MaterialTheme.typography.bodyMedium,
                color = LocaColors.TextSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 28.dp)
            )

            // Libraries.dev Border Beam wrapping the dark obsidian Auth Card
            BorderBeamContainer(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                beamColor = LocaColors.VioletBright,
                secondaryColor = LocaColors.VioletCore,
                backgroundColor = Color(0xE6111116),
                active = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sign In to Your Account",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = LocaColors.TextPrimary,
                        modifier = Modifier.padding(bottom = 18.dp)
                    )

                    // Error Alert
                    uiState.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .clip(FieldShape)
                                .background(LocaColors.EmergencyRedBg)
                                .border(1.dp, LocaColors.EmergencyRed.copy(alpha = 0.4f), FieldShape)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRedLight,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = error,
                                color = Color(0xFFFECACA),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Email Field
                    OutlinedTextField(
                        value = uiState.email,
                        onValueChange = { viewModel.onEmailChange(it) },
                        label = { Text("Email Address") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = LocaColors.TextTertiary)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        colors = obsidianFieldColors,
                        shape = FieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Password Field
                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = { viewModel.onPasswordChange(it) },
                        label = { Text("Password") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = LocaColors.TextTertiary)
                        },
                        trailingIcon = {
                            IconButton(onClick = { viewModel.togglePasswordVisibility() }) {
                                Icon(
                                    imageVector = if (uiState.isPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (uiState.isPasswordVisible) "Hide password" else "Show password",
                                    tint = LocaColors.TextSecondary
                                )
                            }
                        },
                        visualTransformation = if (uiState.isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                viewModel.login(onLoginSuccess)
                            }
                        ),
                        colors = obsidianFieldColors,
                        shape = FieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    var showForgotPasswordDialog by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showForgotPasswordDialog = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "Forgot Password?",
                                color = LocaColors.VioletBright,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (showForgotPasswordDialog) {
                        var resetEmail by remember { mutableStateOf(uiState.email) }
                        var resetOtp by remember { mutableStateOf("") }
                        var resetNewPassword by remember { mutableStateOf("") }
                        var codeSent by remember { mutableStateOf(false) }
                        var dialogMsg by remember { mutableStateOf<String?>(null) }
                        var dialogIsError by remember { mutableStateOf(false) }
                        var isSubmitting by remember { mutableStateOf(false) }

                        AlertDialog(
                            onDismissRequest = { if (!isSubmitting) showForgotPasswordDialog = false },
                            containerColor = LocaColors.ObsidianSurface,
                            titleContentColor = LocaColors.TextPrimary,
                            textContentColor = LocaColors.TextSecondary,
                            title = {
                                Text(
                                    text = "Reset Password",
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextPrimary
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Enter your email address to receive a 6-digit OTP verification code and create a new password.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary
                                    )
                                    OutlinedTextField(
                                        value = resetEmail,
                                        onValueChange = { resetEmail = it },
                                        label = { Text("Email Address") },
                                        singleLine = true,
                                        colors = obsidianFieldColors,
                                        shape = FieldShape,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (codeSent) {
                                        OutlinedTextField(
                                            value = resetOtp,
                                            onValueChange = { resetOtp = it },
                                            label = { Text("6-Digit Verification Code") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            colors = obsidianFieldColors,
                                            shape = FieldShape,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = resetNewPassword,
                                            onValueChange = { resetNewPassword = it },
                                            label = { Text("New Password (min 8 chars)") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            colors = obsidianFieldColors,
                                            shape = FieldShape,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    dialogMsg?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (dialogIsError) LocaColors.EmergencyRedLight else LocaColors.SafetyGreenLight
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isSubmitting,
                                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.VioletCore),
                                    onClick = {
                                        isSubmitting = true
                                        dialogMsg = null
                                        if (!codeSent) {
                                            viewModel.requestPasswordReset(
                                                email = resetEmail,
                                                onCodeReady = { devOtp ->
                                                    isSubmitting = false
                                                    codeSent = true
                                                    dialogIsError = false
                                                    dialogMsg = if (devOtp.isNotBlank()) {
                                                        "Verification code: $devOtp (valid 10 mins)"
                                                    } else {
                                                        "Verification code sent. Enter it below."
                                                    }
                                                },
                                                onError = { err ->
                                                    isSubmitting = false
                                                    dialogIsError = true
                                                    dialogMsg = err
                                                }
                                            )
                                        } else {
                                            viewModel.resetPassword(
                                                email = resetEmail,
                                                otp = resetOtp,
                                                newPassword = resetNewPassword,
                                                onSuccess = {
                                                    isSubmitting = false
                                                    showForgotPasswordDialog = false
                                                },
                                                onError = { err ->
                                                    isSubmitting = false
                                                    dialogIsError = true
                                                    dialogMsg = err
                                                }
                                            )
                                        }
                                    }
                                ) {
                                    Text(if (!codeSent) "Send Code" else "Reset Password", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    enabled = !isSubmitting,
                                    onClick = { showForgotPasswordDialog = false }
                                ) {
                                    Text("Cancel", color = LocaColors.TextSecondary)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Login Button
                    Button(
                        onClick = {
                            playSound()
                            viewModel.login(onLoginSuccess)
                        },
                        enabled = !uiState.isLoading,
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LocaColors.VioletCore,
                            disabledContainerColor = LocaColors.ObsidianElevated
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (uiState.isLoading) {
                            ThinkingOrbIndicator(color = Color.White, size = 22.dp)
                        } else {
                            Text(
                                text = "LOG IN",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Continue with Google
                    OutlinedButton(
                        onClick = {
                            val clientId = context.getString(R.string.google_web_client_id).trim()
                            if (clientId.isBlank()) {
                                viewModel.setError("Google Sign-In requires GOOGLE_WEB_CLIENT_ID in local.properties")
                                return@OutlinedButton
                            }
                            coroutineScope.launch {
                                try {
                                    val credentialManager = CredentialManager.create(context)
                                    val result = try {
                                        val googleIdOption = GetGoogleIdOption.Builder()
                                            .setFilterByAuthorizedAccounts(false)
                                            .setServerClientId(clientId)
                                            .build()
                                        credentialManager.getCredential(
                                            context,
                                            GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
                                        )
                                    } catch (_: NoCredentialException) {
                                        val signInWithGoogle = GetSignInWithGoogleOption.Builder(clientId).build()
                                        credentialManager.getCredential(
                                            context,
                                            GetCredentialRequest.Builder().addCredentialOption(signInWithGoogle).build()
                                        )
                                    }
                                    val credential = result.credential
                                    if (credential is CustomCredential &&
                                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                    ) {
                                        val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                                        viewModel.loginWithGoogle(googleCred.idToken, onLoginSuccess)
                                    } else {
                                        viewModel.setError("Unexpected Google credential type")
                                    }
                                } catch (e: Exception) {
                                    val rawMsg = e.message.orEmpty()
                                    val friendly = when {
                                        rawMsg.contains("16") || rawMsg.contains("Reauth", ignoreCase = true) ->
                                            "Google Sign-In Error 16: Set a Web Application Client ID in GOOGLE_WEB_CLIENT_ID and register this APK's SHA-1 in Google Cloud Console."
                                        rawMsg.isNotBlank() -> rawMsg
                                        else -> "Google Sign-In failed. Use Email or 1-Tap Demo Login."
                                    }
                                    viewModel.setError(friendly)
                                }
                            }
                        },
                        enabled = !uiState.isLoading,
                        shape = PillShape,
                        border = BorderStroke(1.dp, LocaColors.Hairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = LocaColors.ObsidianElevated,
                            contentColor = LocaColors.TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = LocaColors.VioletBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.labelLarge,
                            color = LocaColors.TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1-Tap Quick Demo Auto-Fill & Sign In
                    OutlinedButton(
                        onClick = {
                            playSound()
                            viewModel.onEmailChange("demo@loca.app")
                            viewModel.onPasswordChange("Password123!")
                            viewModel.login(onLoginSuccess)
                        },
                        shape = PillShape,
                        border = BorderStroke(1.dp, LocaColors.VioletBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = LocaColors.VioletSoftBg,
                            contentColor = LocaColors.VioletBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlashOn,
                            contentDescription = null,
                            tint = LocaColors.VioletBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Quick Demo Sign In",
                            color = LocaColors.VioletBright,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Switch to Signup
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Don't have an account?",
                    color = LocaColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onNavigateToSignup) {
                    Text(
                        text = "CREATE ACCOUNT",
                        color = LocaColors.VioletBright,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
