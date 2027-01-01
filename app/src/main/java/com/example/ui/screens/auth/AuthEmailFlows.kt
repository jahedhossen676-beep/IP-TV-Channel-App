package com.example.ui.screens.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.createAccountWithEmailHelper
import com.example.data.repository.sendPasswordResetEmailHelper
import com.example.data.repository.signInWithEmailHelper
import com.example.ui.components.IpTvBrandLogo
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface

@Composable
fun EmailSignInContent(
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onContinueWithGoogleHint: (String) -> Unit,
    onAuthSuccess: () -> Unit = {},
    onSetLoading: (Boolean) -> Unit = {},
    onNavigateCreateAccount: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var providerInfoMessage by remember { mutableStateOf<String?>(null) }
    var localErrorMessage by remember { mutableStateOf<String?>(null) }
    var resetBusy by remember { mutableStateOf(false) }
    var emailAuthBusy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("auth_back_to_welcome_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = CrispWhite
                )
            }
            IpTvBrandLogo(badgeSize = 36.dp, showWordmark = true)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.auth_email_signin_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
            Text(
                text = stringResource(R.string.auth_email_signin_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )
        }

        val effectiveError = localErrorMessage ?: errorMessage
        if (effectiveError != null) {
            AuthStatusBanner(
                message = effectiveError,
                isError = true,
                modifier = Modifier.testTag("auth_error_banner")
            )
        }
        if (providerInfoMessage != null) {
            AuthStatusBanner(
                message = providerInfoMessage ?: "",
                isError = false,
                modifier = Modifier.testTag("auth_provider_info_banner")
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy.copy(alpha = 0.88f)),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        emailError = null
                        providerInfoMessage = null
                    },
                    label = { Text(stringResource(R.string.auth_email_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Email, contentDescription = null, tint = ElectricBlueBright)
                    },
                    isError = emailError != null,
                    supportingText = emailError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_signin_email_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        passwordError = null
                    },
                    label = { Text(stringResource(R.string.auth_password_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricBlueBright)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("email_signin_toggle_password")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = MutedSlate
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = passwordError != null,
                    supportingText = passwordError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("email_signin_password_input")
                )

                Button(
                    onClick = {
                        val trimmedEmail = email.trim()
                        val rawPassword = password
                        localErrorMessage = null
                        providerInfoMessage = null
                        val validation = AuthFormValidator.validateSignIn(trimmedEmail, rawPassword)
                        if (AuthFormValidator.isGmailAddress(trimmedEmail) && validation.emailError == null) {
                            password = ""
                            onContinueWithGoogleHint(trimmedEmail)
                            return@Button
                        }
                        emailError = validation.emailError
                        passwordError = validation.passwordError
                        if (validation.isValid) {
                            emailAuthBusy = true
                            onSetLoading(true)
                            signInWithEmailHelper(
                                context = context,
                                email = trimmedEmail,
                                password = rawPassword,
                                scope = scope,
                                onSuccess = {
                                    password = ""
                                    emailAuthBusy = false
                                    onSetLoading(false)
                                    onAuthSuccess()
                                },
                                onProviderNotice = { notice ->
                                    password = ""
                                    emailAuthBusy = false
                                    onSetLoading(false)
                                    providerInfoMessage = notice
                                },
                                onError = { err ->
                                    password = ""
                                    emailAuthBusy = false
                                    onSetLoading(false)
                                    localErrorMessage = err
                                }
                            )
                        }
                    },
                    enabled = !isLoading && !resetBusy && !emailAuthBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("email_signin_submit_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_signin_button),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !isLoading && !resetBusy,
                        onClick = {
                            val trimmed = email.trim()
                            val err = AuthFormValidator.validateEmailHint(trimmed)
                            if (err != null) {
                                emailError = err
                                return@TextButton
                            }
                            if (AuthFormValidator.isGmailAddress(trimmed)) {
                                providerInfoMessage = "Google accounts manage passwords directly at Google Account Recovery. Tap 'Continue with Google' to sign in."
                                return@TextButton
                            }
                            resetBusy = true
                            providerInfoMessage = null
                            sendPasswordResetEmailHelper(
                                email = trimmed,
                                scope = scope,
                                onSuccess = { msg ->
                                    resetBusy = false
                                    providerInfoMessage = msg
                                },
                                onError = { msg ->
                                    resetBusy = false
                                    providerInfoMessage = msg
                                }
                            )
                        },
                        modifier = Modifier.testTag("forgot_password_button")
                    ) {
                        Text(
                            text = if (resetBusy) "Sending Reset..." else "Forgot Password?",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricBlueBright
                        )
                    }
                }

                AuthDividerWithLabel(label = "OR")

                GoogleSignInBrandedButton(
                    text = stringResource(R.string.auth_continue_with_google),
                    isLoading = isLoading,
                    enabled = !isLoading,
                    onClick = {
                        password = ""
                        onContinueWithGoogle()
                    },
                    modifier = Modifier.testTag("email_signin_google_button")
                )

                Text(
                    text = stringResource(R.string.auth_console_email_password_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSlate
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Don't have an account?",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
            TextButton(
                onClick = {
                    password = ""
                    onNavigateCreateAccount()
                },
                modifier = Modifier.testTag("switch_to_create_account_button")
            ) {
                Text(
                    text = stringResource(R.string.auth_create_account_cta),
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlueBright,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        AuthSecurityFooter()
    }
}

@Composable
fun CreateAccountContent(
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onContinueWithGoogle: () -> Unit,
    onContinueWithGoogleHint: (String) -> Unit,
    onAuthSuccess: () -> Unit = {},
    onSetLoading: (Boolean) -> Unit = {},
    onNavigateEmailSignIn: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var fullNameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmPasswordError by remember { mutableStateOf<String?>(null) }
    var providerInfoMessage by remember { mutableStateOf<String?>(null) }
    var localErrorMessage by remember { mutableStateOf<String?>(null) }
    var signUpBusy by remember { mutableStateOf(false) }

    val strengthLabel = remember(password) { AuthFormValidator.passwordStrengthLabel(password) }
    val strengthColor = when (strengthLabel) {
        "Strong" -> EmeraldOnline
        "Fair" -> AmberWarning
        else -> LivePulseRed
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("create_account_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = CrispWhite
                )
            }
            IpTvBrandLogo(badgeSize = 36.dp, showWordmark = true)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.auth_create_account_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = CrispWhite
            )
            Text(
                text = stringResource(R.string.auth_create_account_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )
        }

        val effectiveError = localErrorMessage ?: errorMessage
        if (effectiveError != null) {
            AuthStatusBanner(
                message = effectiveError,
                isError = true,
                modifier = Modifier.testTag("create_account_error_banner")
            )
        }
        if (providerInfoMessage != null) {
            AuthStatusBanner(
                message = providerInfoMessage ?: "",
                isError = false,
                modifier = Modifier.testTag("create_account_info_banner")
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy.copy(alpha = 0.88f)),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                        fullNameError = null
                        providerInfoMessage = null
                    },
                    label = { Text(stringResource(R.string.auth_full_name_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = ElectricBlueBright)
                    },
                    isError = fullNameError != null,
                    supportingText = fullNameError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_account_name_input")
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        emailError = null
                        providerInfoMessage = null
                    },
                    label = { Text(stringResource(R.string.auth_email_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Email, contentDescription = null, tint = ElectricBlueBright)
                    },
                    isError = emailError != null,
                    supportingText = emailError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_account_email_input")
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        passwordError = null
                    },
                    label = { Text(stringResource(R.string.auth_password_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricBlueBright)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("create_account_toggle_password")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = MutedSlate
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = passwordError != null,
                    supportingText = when {
                        passwordError != null -> ({ Text(passwordError ?: "") })
                        strengthLabel.isNotEmpty() -> ({
                            Text(
                                text = "Password strength: $strengthLabel",
                                color = strengthColor
                            )
                        })
                        else -> null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_account_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        confirmPasswordError = null
                    },
                    label = { Text(stringResource(R.string.auth_confirm_password_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricBlueBright)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                            modifier = Modifier.testTag("create_account_toggle_confirm_password")
                        ) {
                            Icon(
                                imageVector = if (confirmPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password",
                                tint = MutedSlate
                            )
                        }
                    },
                    visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = confirmPasswordError != null,
                    supportingText = confirmPasswordError?.let { err -> { Text(err) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    colors = authTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_account_confirm_password_input")
                )

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = {
                        val trimmedEmail = email.trim()
                        val rawPassword = password
                        localErrorMessage = null
                        providerInfoMessage = null
                        val validation = AuthFormValidator.validateSignUp(
                            fullName = fullName,
                            email = trimmedEmail,
                            password = rawPassword,
                            confirmPassword = confirmPassword
                        )
                        fullNameError = validation.fullNameError
                        emailError = validation.emailError
                        passwordError = validation.passwordError
                        confirmPasswordError = validation.confirmPasswordError

                        if (validation.isValid) {
                            if (AuthFormValidator.isGmailAddress(trimmedEmail)) {
                                password = ""
                                confirmPassword = ""
                                onContinueWithGoogleHint(trimmedEmail)
                            } else {
                                signUpBusy = true
                                onSetLoading(true)
                                createAccountWithEmailHelper(
                                    context = context,
                                    fullName = fullName,
                                    email = trimmedEmail,
                                    password = rawPassword,
                                    scope = scope,
                                    onSuccess = {
                                        password = ""
                                        confirmPassword = ""
                                        signUpBusy = false
                                        onSetLoading(false)
                                        onAuthSuccess()
                                    },
                                    onProviderNotice = { notice ->
                                        password = ""
                                        confirmPassword = ""
                                        signUpBusy = false
                                        onSetLoading(false)
                                        providerInfoMessage = notice
                                    },
                                    onError = { err ->
                                        password = ""
                                        confirmPassword = ""
                                        signUpBusy = false
                                        onSetLoading(false)
                                        localErrorMessage = err
                                    }
                                )
                            }
                        }
                    },
                    enabled = !isLoading && !signUpBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("create_account_submit_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_create_account_cta),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                AuthDividerWithLabel(label = "OR")

                GoogleSignInBrandedButton(
                    text = stringResource(R.string.auth_continue_with_google),
                    isLoading = isLoading,
                    enabled = !isLoading,
                    onClick = {
                        password = ""
                        confirmPassword = ""
                        onContinueWithGoogle()
                    },
                    modifier = Modifier.testTag("create_account_google_button")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Already have an account?",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
            TextButton(
                onClick = {
                    password = ""
                    confirmPassword = ""
                    onNavigateEmailSignIn()
                },
                modifier = Modifier.testTag("switch_to_email_signin_button")
            ) {
                Text(
                    text = stringResource(R.string.auth_signin_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricBlueBright,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        AuthSecurityFooter()
    }
}

@Composable
private fun authTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = CrispWhite,
    unfocusedTextColor = CrispWhite,
    focusedContainerColor = NavySurface.copy(alpha = 0.7f),
    unfocusedContainerColor = NavySurface.copy(alpha = 0.45f),
    focusedBorderColor = ElectricBlueBright,
    unfocusedBorderColor = NavyOutline,
    focusedLabelColor = ElectricBlueBright,
    unfocusedLabelColor = MutedSlate,
    cursorColor = ElectricBlueBright
)

private fun contextSafeProviderNotice(isSignUp: Boolean, email: String): String {
    val actionLabel = if (isSignUp) "Email/Password registration" else "Email/Password sign-in"
    return "$actionLabel for $email requires enabling the Email/Password provider in Firebase Console " +
        "(Authentication > Sign-in method > Email/Password). " +
        "No password was saved. Please tap 'Continue with Google' to sign in securely right now."
}
