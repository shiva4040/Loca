package com.loca.app.feature.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.loca.app.R
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App Brand Logo
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(LocaColors.Life360Purple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "LOCA",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                    color = LocaColors.TextDark
                )
            )

            Text(
                text = "Family & Personal Safety Platform",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF6B7280),
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
            )

            // Life360 White Card for Form
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sign In to Your Account",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LocaColors.TextDark,
                        modifier = Modifier.padding(bottom = 18.dp)
                    )

                    // Error Alert
                    uiState.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .clip(PillShape)
                                .background(Color(0xFFFEE2E2))
                                .border(1.dp, Color(0xFFFCA5A5), PillShape)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = error,
                                color = Color(0xFF991B1B),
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
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = Color(0xFF9CA3AF))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LocaColors.Life360Purple,
                            unfocusedBorderColor = Color(0xFFE5E7EB),
                            focusedTextColor = LocaColors.TextDark,
                            unfocusedTextColor = LocaColors.TextDark,
                            focusedLabelColor = LocaColors.Life360Purple,
                            unfocusedLabelColor = Color(0xFF6B7280),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF9FAFB)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Password Field
                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = { viewModel.onPasswordChange(it) },
                        label = { Text("Password") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF9CA3AF))
                        },
                        trailingIcon = {
                            IconButton(onClick = { viewModel.togglePasswordVisibility() }) {
                                Icon(
                                    imageVector = if (uiState.isPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (uiState.isPasswordVisible) "Hide password" else "Show password",
                                    tint = Color(0xFF6B7280)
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
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LocaColors.Life360Purple,
                            unfocusedBorderColor = Color(0xFFE5E7EB),
                            focusedTextColor = LocaColors.TextDark,
                            unfocusedTextColor = LocaColors.TextDark,
                            focusedLabelColor = LocaColors.Life360Purple,
                            unfocusedLabelColor = Color(0xFF6B7280),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color(0xFFF9FAFB)
                        ),
                        shape = RoundedCornerShape(14.dp),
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
                                color = LocaColors.Life360Purple,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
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
                            containerColor = Color.White,
                            title = {
                                Text(
                                    text = "Reset Password",
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Verify your Loca account email with a 6-digit code, or open Google Account Recovery for your Google password.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF6B7280)
                                    )
                                    OutlinedTextField(
                                        value = resetEmail,
                                        onValueChange = { resetEmail = it },
                                        label = { Text("Email Address") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (codeSent) {
                                        OutlinedTextField(
                                            value = resetOtp,
                                            onValueChange = { resetOtp = it },
                                            label = { Text("6-Digit Verification Code") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = resetNewPassword,
                                            onValueChange = { resetNewPassword = it },
                                            label = { Text("New Password (min 8 chars)") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    dialogMsg?.let { msg ->
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (dialogIsError) Color(0xFFDC2626) else LocaColors.SafetyGreen
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val recoveryIntent = Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://accounts.google.com/signin/recovery")
                                            )
                                            context.startActivity(recoveryIntent)
                                        },
                                        shape = PillShape,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Google Account Recovery (SMS/Email)", fontSize = 12.sp)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isSubmitting,
                                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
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
                                    Text("Cancel", color = Color(0xFF6B7280))
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Login Button
                    Button(
                        onClick = { viewModel.login(onLoginSuccess) },
                        enabled = !uiState.isLoading,
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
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
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = LocaColors.Life360Purple,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = LocaColors.TextDark
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1-Tap Quick Demo Auto-Fill & Sign In
                    OutlinedButton(
                        onClick = {
                            viewModel.onEmailChange("demo@loca.app")
                            viewModel.onPasswordChange("Password123!")
                            viewModel.login(onLoginSuccess)
                        },
                        shape = PillShape,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, LocaColors.Life360Purple),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = LocaColors.Life360PurpleLight,
                            contentColor = LocaColors.Life360Purple
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlashOn,
                            contentDescription = null,
                            tint = LocaColors.Life360Purple,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Quick Demo Sign In",
                            color = LocaColors.Life360Purple,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Switch to Signup
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Don't have an account?",
                    color = Color(0xFF6B7280),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onNavigateToSignup) {
                    Text(
                        text = "CREATE ACCOUNT",
                        color = LocaColors.Life360Purple,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
