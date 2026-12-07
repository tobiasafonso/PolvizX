package com.example.stancetrees.ui.screens.login

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stancetrees.data.auth.AuthRepository
import com.example.stancetrees.data.auth.GoogleAuthService
import com.example.stancetrees.state.LoginController
import com.example.stancetrees.state.LoginMode
import com.example.stancetrees.state.LoginScreenState
import com.example.stancetrees.ui.theme.AppColors

//------------------------------------------------------------------#
//                          LoginScreen                             #
//----Responsabilidad:----------------------------------------------#
//    - Renderizar los formularios de ingreso, registro y recuperacion#
//      delegando toda validacion y red en LoginController          #
//------------------------------------------------------------------#

@Composable
fun LoginScreen(
    authRepository: AuthRepository,
    googleAuthService: GoogleAuthService,
    onLoginSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state = remember { LoginScreenState() }
    val controller = remember(authRepository, googleAuthService) {
        LoginController(state, authRepository, googleAuthService, scope, onLoginSuccess)
    }
    val keyboard = LocalSoftwareKeyboardController.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.BackgroundStart, AppColors.BackgroundEnd))),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
            colors = CardDefaults.cardColors(containerColor = AppColors.CardSurface.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LoginTitle(mode = state.mode)
                LoginFormFields(state = state, onHideKeyboard = { keyboard?.hide() })
                LoginStatusMessages(error = state.errorMessage, info = state.infoMessage)
                LoginPrimaryButton(
                    mode = state.mode,
                    isLoading = state.isLoading,
                    onClick = {
                        keyboard?.hide()
                        controller.submitPrimaryAction()
                    }
                )
                OrDivider()
                GoogleSignInButton(isLoading = state.isLoading, onClick = { controller.submitGoogleSignIn() })
                LoginFooterLinks(mode = state.mode, onSwitchMode = { controller.switchMode(it) })
            }
        }
    }
}

@Composable
private fun LoginTitle(mode: LoginMode) {
    val title = when (mode) {
        LoginMode.SIGN_IN -> "Sign in"
        LoginMode.REGISTER -> "Create account"
        LoginMode.FORGOT_PASSWORD -> "Reset password"
    }
    Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
}

@Composable
private fun LoginFormFields(state: LoginScreenState, onHideKeyboard: () -> Unit) {
    AnimatedContent(targetState = state.mode, label = "LoginForm") { mode ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AuthTextField(
                value = state.email,
                onValueChange = { state.email = it; state.clearMessages() },
                label = "Email",
                keyboardType = KeyboardType.Email,
                imeAction = if (mode == LoginMode.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next,
                onDone = { if (mode == LoginMode.FORGOT_PASSWORD) onHideKeyboard() }
            )
            if (mode == LoginMode.SIGN_IN || mode == LoginMode.REGISTER) {
                AuthTextField(
                    value = state.password,
                    onValueChange = { state.password = it; state.clearMessages() },
                    label = "Password",
                    keyboardType = KeyboardType.Password,
                    isPassword = true,
                    showPassword = state.showPassword,
                    onTogglePassword = { state.showPassword = !state.showPassword },
                    imeAction = if (mode == LoginMode.SIGN_IN) ImeAction.Done else ImeAction.Next,
                    onDone = { if (mode == LoginMode.SIGN_IN) onHideKeyboard() }
                )
            }
            if (mode == LoginMode.REGISTER) {
                AuthTextField(
                    value = state.confirmPassword,
                    onValueChange = { state.confirmPassword = it; state.clearMessages() },
                    label = "Confirm password",
                    keyboardType = KeyboardType.Password,
                    isPassword = true,
                    showPassword = state.showPassword,
                    onTogglePassword = { state.showPassword = !state.showPassword },
                    imeAction = ImeAction.Done,
                    onDone = onHideKeyboard
                )
            }
        }
    }
}

@Composable
private fun LoginStatusMessages(error: String?, info: String?) {
    error?.let { Text(it, color = AppColors.ErrorRed, fontSize = 13.sp) }
    info?.let { Text(it, color = AppColors.AccentTeal, fontSize = 13.sp) }
}

@Composable
private fun LoginPrimaryButton(mode: LoginMode, isLoading: Boolean, onClick: () -> Unit) {
    val label = when (mode) {
        LoginMode.SIGN_IN -> "Sign in"
        LoginMode.REGISTER -> "Create account"
        LoginMode.FORGOT_PASSWORD -> "Send reset email"
    }
    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentPurple, contentColor = Color.Black),
        shape = RoundedCornerShape(12.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
        } else {
            Text(label, color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = AppColors.TextSecondary.copy(alpha = 0.3f))
        Text("  or  ", color = AppColors.TextSecondary, fontSize = 12.sp)
        HorizontalDivider(modifier = Modifier.weight(1f), color = AppColors.TextSecondary.copy(alpha = 0.3f))
    }
}

@Composable
private fun GoogleSignInButton(isLoading: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = AppColors.TextPrimary,
            containerColor = Color.White.copy(alpha = 0.02f)
        )
    ) {
        Text("Continue with Google", fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LoginFooterLinks(mode: LoginMode, onSwitchMode: (LoginMode) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (mode == LoginMode.SIGN_IN) {
            TextButton(onClick = { onSwitchMode(LoginMode.FORGOT_PASSWORD) }) {
                Text("Forgot password?", color = AppColors.TextSecondary, fontSize = 12.sp)
            }
            TextButton(onClick = { onSwitchMode(LoginMode.REGISTER) }) {
                Text("Create account", color = AppColors.AccentPurple, fontSize = 12.sp)
            }
        } else {
            TextButton(onClick = { onSwitchMode(LoginMode.SIGN_IN) }) {
                Text("← Back to sign in", color = AppColors.TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    showPassword: Boolean = false,
    onTogglePassword: (() -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = AppColors.TextSecondary) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        visualTransformation = if (isPassword && !showPassword) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        trailingIcon = if (isPassword && onTogglePassword != null) {
            {
                TextButton(onClick = onTogglePassword) {
                    Text(if (showPassword) "Hide" else "Show", fontSize = 11.sp, color = AppColors.TextSecondary)
                }
            }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppColors.TextPrimary,
            unfocusedTextColor = AppColors.TextPrimary,
            focusedContainerColor = Color.White.copy(alpha = 0.03f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.01f),
            focusedBorderColor = AppColors.AccentPurple,
            unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
            cursorColor = AppColors.AccentPurple
        ),
        shape = RoundedCornerShape(10.dp)
    )
}
