package com.example.ui.screens.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.repository.attemptAutoSignIn
import com.example.data.repository.isGoogleWebOAuthInFlight
import com.example.data.repository.onGoogleSignInClicked
import com.example.data.repository.onGoogleWebSignInClicked
import com.example.ui.components.IpTvBrandLogo
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueGlow
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit = {},
    enableAutoSignIn: Boolean = true,
    externalInfoMessage: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var authMode by rememberSaveable { mutableStateOf(AuthMode.WELCOME) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoBannerMessage by remember { mutableStateOf<String?>(null) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var hasAutoLaunchedPicker by rememberSaveable { mutableStateOf(false) }

    val triggerGoogleSignIn: () -> Unit = {
        errorMessage = null
        infoBannerMessage = null
        isLoading = true
        val cm = credentialManager
        if (cm == null) {
            infoBannerMessage = "Device account picker unavailable. Opening Google Web Sign-In."
            onGoogleWebSignInClicked(
                context = context,
                loginHintEmail = null,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    errorMessage = msg
                },
                onAuthCancelled = {
                    isLoading = false
                },
                scope = scope
            )
        } else {
            onGoogleSignInClicked(
                context = context,
                credentialManager = cm,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    errorMessage = msg
                },
                scope = scope,
                onAuthCancelled = {
                    isLoading = false
                },
                fallbackToWebOAuth = true,
                onFallbackInfo = { note ->
                    infoBannerMessage = note
                }
            )
        }
    }

    val triggerGoogleWebSignIn: (String?) -> Unit = { hintEmail ->
        errorMessage = null
        isLoading = true
        onGoogleWebSignInClicked(
            context = context,
            loginHintEmail = hintEmail,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onAuthCancelled = {
                isLoading = false
            },
            scope = scope
        )
    }

    DisposableEffect(lifecycleOwner, enableAutoSignIn, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (!enableAutoSignIn || event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            if (runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)) {
                if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
                    isLoading = false
                    onAuthSuccess()
                    return@LifecycleEventObserver
                }
                if (isGoogleWebOAuthInFlight()) {
                    return@LifecycleEventObserver
                }
                val pending = runCatching { Firebase.auth.pendingAuthResult }.getOrNull()
                if (pending != null) {
                    isLoading = true
                    scope.launch {
                        runCatching { pending.await() }
                            .onSuccess { res ->
                                isLoading = false
                                if (res.user != null) {
                                    onAuthSuccess()
                                }
                            }
                            .onFailure { err ->
                                isLoading = false
                                errorMessage = AuthErrorMapper.mapErrorMessage(null, err.localizedMessage)
                            }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(enableAutoSignIn) {
        if (!enableAutoSignIn) return@LaunchedEffect
        val pending = runCatching { Firebase.auth.pendingAuthResult }.getOrNull()
        if (pending != null) {
            isLoading = true
            runCatching { pending.await() }
                .onSuccess {
                    isLoading = false
                    onAuthSuccess()
                }
                .onFailure { err ->
                    isLoading = false
                    errorMessage = AuthErrorMapper.mapErrorMessage(null, err.localizedMessage)
                }
            return@LaunchedEffect
        }
        if (!hasAutoLaunchedPicker) {
            lifecycleOwner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            delay(250L)
            hasAutoLaunchedPicker = true
            val cm = credentialManager
            if (cm != null) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = cm,
                    onAuthSuccess = {
                        isLoading = false
                        onAuthSuccess()
                    },
                    onUnauthenticated = {
                        isLoading = false
                    },
                    scope = scope,
                    onNeedsAccountPicker = {
                        isLoading = false
                    }
                )
            } else {
                isLoading = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("auth_screen")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_broadcast),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBlack.copy(alpha = 0.40f),
                            DeepNavy.copy(alpha = 0.92f),
                            ObsidianBlack
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(modifier = Modifier.widthIn(max = 480.dp)) {
                AnimatedContent(
                    targetState = authMode,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        if (forward) {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { -it / 3 } + fadeOut())
                        } else {
                            (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                                (slideOutHorizontally { it / 3 } + fadeOut())
                        }
                    },
                    label = "auth_mode_transition"
                ) { mode ->
                    when (mode) {
                        AuthMode.WELCOME -> WelcomeAuthContent(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            infoBannerMessage = infoBannerMessage ?: externalInfoMessage,
                            onContinueWithGoogle = triggerGoogleSignIn,
                            onContinueWithEmail = {
                                errorMessage = null
                                infoBannerMessage = null
                                authMode = AuthMode.EMAIL_SIGN_IN
                            },
                            onCreateNewAccount = {
                                errorMessage = null
                                infoBannerMessage = null
                                authMode = AuthMode.CREATE_ACCOUNT
                            },
                            onOpenDiagnostics = { showDiagnosticsDialog = true }
                        )

                        AuthMode.EMAIL_SIGN_IN -> EmailSignInContent(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onBack = {
                                errorMessage = null
                                authMode = AuthMode.WELCOME
                            },
                            onContinueWithGoogle = triggerGoogleSignIn,
                            onContinueWithGoogleHint = { hint -> triggerGoogleWebSignIn(hint) },
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onSetLoading = { loading -> isLoading = loading },
                            onNavigateCreateAccount = {
                                errorMessage = null
                                authMode = AuthMode.CREATE_ACCOUNT
                            }
                        )

                        AuthMode.CREATE_ACCOUNT -> CreateAccountContent(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onBack = {
                                errorMessage = null
                                authMode = AuthMode.WELCOME
                            },
                            onContinueWithGoogle = triggerGoogleSignIn,
                            onContinueWithGoogleHint = { hint -> triggerGoogleWebSignIn(hint) },
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onSetLoading = { loading -> isLoading = loading },
                            onNavigateEmailSignIn = {
                                errorMessage = null
                                authMode = AuthMode.EMAIL_SIGN_IN
                            }
                        )
                    }
                }
            }
        }

        if (showDiagnosticsDialog) {
            AuthDiagnosticsDialog(
                onDismiss = { showDiagnosticsDialog = false },
                onOpenWebGoogleSignIn = { triggerGoogleWebSignIn(null) }
            )
        }
    }
}

@Composable
private fun WelcomeAuthContent(
    isLoading: Boolean,
    errorMessage: String?,
    infoBannerMessage: String?,
    onContinueWithGoogle: () -> Unit,
    onContinueWithEmail: () -> Unit,
    onCreateNewAccount: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Logo Halo Header (compact so all sign-in options fit above the fold)
        Box(
            modifier = Modifier
                .size(68.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricBlueGlow.copy(alpha = 0.65f), DeepNavy.copy(alpha = 0.0f))
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
                .border(
                    width = 1.dp,
                    color = ElectricBlueBright.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            IpTvBrandLogo(badgeSize = 46.dp, showWordmark = false)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ElectricBlueBright
            )
            Text(
                text = stringResource(R.string.auth_welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = CrispWhite,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.auth_welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )
        }

        if (errorMessage != null) {
            AuthStatusBanner(
                message = errorMessage,
                isError = true,
                modifier = Modifier.testTag("auth_error_banner")
            )
        } else if (infoBannerMessage != null) {
            AuthStatusBanner(
                message = infoBannerMessage,
                isError = false,
                modifier = Modifier.testTag("auth_fallback_info_banner")
            )
        }

        // Primary Authentication Options Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy.copy(alpha = 0.90f)),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.38f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoogleSignInBrandedButton(
                    text = stringResource(R.string.auth_continue_with_google),
                    isLoading = isLoading,
                    enabled = !isLoading,
                    onClick = onContinueWithGoogle,
                    modifier = Modifier.testTag("google_sign_in_button")
                )

                Button(
                    onClick = onContinueWithEmail,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("continue_with_email_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.auth_continue_with_email),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onCreateNewAccount,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CrispWhite.copy(alpha = 0.28f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_account_nav_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.auth_create_new_account),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

            }
        }

        TextButton(
            onClick = onOpenDiagnostics,
            modifier = Modifier.testTag("open_auth_diagnostics_button")
        ) {
            Text(
                text = "Login Help & Diagnostics (SHA-1 / Play Services)",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricBlueBright
            )
        }

        AuthSecurityFooter()

        AuthCreatorFooter()
    }
}
