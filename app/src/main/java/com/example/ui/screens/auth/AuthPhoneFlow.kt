package com.example.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.PhoneOtpSession
import com.example.data.repository.sendPhoneOtpHelper
import com.example.data.repository.verifyPhoneOtpHelper
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.AppPreferences
import com.example.data.repository.DailyOtpQuotaStatus
import com.example.data.repository.SessionAndQuotaPolicy
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PhoneOtpSignInContent(
    isGlobalLoading: Boolean,
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit,
    onContinueWithGoogle: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val quotaStatus by preferences.dailyOtpQuotaFlow.collectAsStateWithLifecycle(
        initialValue = DailyOtpQuotaStatus(
            dayKey = SessionAndQuotaPolicy.currentDayKey(),
            usedCount = 0
        )
    )
    val countries = AuthFormValidator.SUPPORTED_COUNTRY_CODES

    var selectedCountryIndex by rememberSaveable { mutableIntStateOf(0) } // Defaults to +880 BD
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var otpInput by rememberSaveable { mutableStateOf("") }
    var otpSession by remember { mutableStateOf<PhoneOtpSession?>(null) }
    var resendSecondsRemaining by rememberSaveable { mutableIntStateOf(0) }

    var isSendingOtp by remember { mutableStateOf(false) }
    var isVerifyingOtp by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var pendingSmsConfirmTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (e164, isResend)

    val selectedCountry = countries.getOrElse(selectedCountryIndex) { countries.first() }
    val busy = isGlobalLoading || isSendingOtp || isVerifyingOtp

    LaunchedEffect(resendSecondsRemaining) {
        if (resendSecondsRemaining > 0) {
            delay(1_000L)
            resendSecondsRemaining -= 1
        }
    }

    val executeSendOtp: (String, Boolean) -> Unit = { e164, isResend ->
        inlineError = null
        infoMessage = null
        if (quotaStatus.isLimitReached) {
            inlineError = SessionAndQuotaPolicy.dailyOtpLimitReachedMessage()
        } else {
            isSendingOtp = true
            scope.launch {
                val updated = preferences.recordDailyPhoneOtpAttempt()
                if (updated.usedCount > updated.limit) {
                    isSendingOtp = false
                    inlineError = SessionAndQuotaPolicy.dailyOtpLimitReachedMessage()
                    return@launch
                }
                sendPhoneOtpHelper(
                    context = context,
                    e164PhoneNumber = e164,
                    resendToken = if (isResend) otpSession?.resendToken else null,
                    scope = scope,
                    onCodeSent = { session ->
                        isSendingOtp = false
                        otpSession = session
                        otpInput = ""
                        resendSecondsRemaining = 60
                        infoMessage = "Verification requested for ${session.e164PhoneNumber}. Enter the 6-digit code below (for Firebase Test Numbers, use your configured test code)."
                    },
                    onAutoVerified = {
                        isSendingOtp = false
                        onAuthSuccess()
                    },
                    onError = { err ->
                        isSendingOtp = false
                        inlineError = err
                    }
                )
            }
        }
    }

    val sendOtp: (Boolean) -> Unit = { isResend ->
        inlineError = null
        infoMessage = null
        val norm = AuthFormValidator.normalizePhoneToE164(selectedCountry.dialCode, phoneInput)
        when {
            quotaStatus.isLimitReached -> {
                inlineError = SessionAndQuotaPolicy.dailyOtpLimitReachedMessage()
            }
            !norm.isValid || norm.e164 == null -> {
                inlineError = norm.error ?: "Please enter a valid mobile number."
            }
            else -> {
                pendingSmsConfirmTarget = norm.e164 to isResend
            }
        }
    }

    val verifyOtp: () -> Unit = {
        inlineError = null
        val session = otpSession
        val codeErr = AuthFormValidator.validateOtpCode(otpInput)
        if (session == null) {
            inlineError = "Please request an OTP code first."
        } else if (codeErr != null) {
            inlineError = codeErr
        } else {
            isVerifyingOtp = true
            verifyPhoneOtpHelper(
                verificationId = session.verificationId,
                otpCode = otpInput,
                scope = scope,
                onSuccess = {
                    isVerifyingOtp = false
                    onAuthSuccess()
                },
                onError = { err ->
                    isVerifyingOtp = false
                    inlineError = err
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phone_otp_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (otpSession != null) {
                        otpSession = null
                        otpInput = ""
                        inlineError = null
                        infoMessage = null
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier.testTag("phone_otp_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = CrispWhite
                )
            }
            Text(
                text = if (otpSession == null) "Back to Login Options" else "Change Phone Number",
                style = MaterialTheme.typography.titleSmall,
                color = CrispWhite.copy(alpha = 0.88f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.auth_phone_signin_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = CrispWhite,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (otpSession == null) {
                    stringResource(R.string.auth_phone_signin_subtitle)
                } else {
                    "Enter the 6-digit code sent to ${otpSession?.e164PhoneNumber}."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("phone_sms_cost_notice_card"),
            shape = RoundedCornerShape(16.dp),
            color = AmberWarning.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.auth_sms_cost_notice_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = CrispWhite
                    )
                    Text(
                        text = stringResource(R.string.auth_sms_cost_notice_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispWhite.copy(alpha = 0.84f)
                    )
                    Text(
                        text = if (quotaStatus.isLimitReached) {
                            "আজকের দৈনিক OTP সীমা শেষ (${quotaStatus.limit}/${quotaStatus.limit}) — অনুগ্রহ করে Gmail দিয়ে লগইন করুন।"
                        } else {
                            "আজকের অবশিষ্ট Phone OTP অনুরোধ: ${quotaStatus.remainingCount}/${quotaStatus.limit} (১৫ দিন পর পুনরায় লগইন প্রয়োজন)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (quotaStatus.isLimitReached) AmberWarning else ElectricBlueBright
                    )
                }
            }
        }

        if (quotaStatus.isLimitReached) {
            AuthStatusBanner(
                message = SessionAndQuotaPolicy.dailyOtpLimitReachedMessage(quotaStatus.limit),
                isError = false,
                modifier = Modifier.testTag("phone_daily_limit_banner")
            )
        }

        if (inlineError != null) {
            AuthStatusBanner(
                message = inlineError.orEmpty(),
                isError = true,
                modifier = Modifier.testTag("phone_otp_error_banner")
            )
        } else if (infoMessage != null) {
            AuthStatusBanner(
                message = infoMessage.orEmpty(),
                isError = false,
                modifier = Modifier.testTag("phone_otp_info_banner")
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DeepNavy.copy(alpha = 0.92f)),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.40f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (otpSession == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { countryMenuExpanded = true },
                                enabled = !busy,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("phone_country_code_button")
                            ) {
                                Text(
                                    text = "${selectedCountry.isoCode} ${selectedCountry.dialCode}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Select country code"
                                )
                            }
                            DropdownMenu(
                                expanded = countryMenuExpanded,
                                onDismissRequest = { countryMenuExpanded = false }
                            ) {
                                countries.forEachIndexed { idx, country ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${country.countryName} (${country.dialCode})")
                                        },
                                        onClick = {
                                            selectedCountryIndex = idx
                                            countryMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { raw ->
                                phoneInput = raw.filter { it.isDigit() || it == ' ' || it == '-' || it == '+' }.take(16)
                                inlineError = null
                            },
                            label = { Text("Mobile Number") },
                            placeholder = { Text("17XXXXXXXX") },
                            leadingIcon = {
                                Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = ElectricBlueBright)
                            },
                            singleLine = true,
                            enabled = !busy,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { sendOtp(false) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = CrispWhite,
                                unfocusedTextColor = CrispWhite,
                                focusedBorderColor = ElectricBlueBright,
                                unfocusedBorderColor = CrispWhite.copy(alpha = 0.28f),
                                focusedLabelColor = ElectricBlueBright,
                                unfocusedLabelColor = MutedSlate,
                                focusedContainerColor = ObsidianBlack.copy(alpha = 0.4f),
                                unfocusedContainerColor = ObsidianBlack.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phone_number_input")
                        )
                    }

                    Button(
                        onClick = { sendOtp(false) },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = CrispWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("phone_send_otp_button")
                    ) {
                        if (isSendingOtp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CrispWhite
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sending OTP...")
                        } else {
                            Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.auth_send_otp_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldOnline.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldOnline,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "SMS code sent to ${otpSession?.e164PhoneNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CrispWhite
                            )
                        }
                    }

                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { raw ->
                            otpInput = raw.filter { it.isDigit() }.take(AuthFormValidator.OTP_CODE_LENGTH)
                            inlineError = null
                        },
                        label = { Text("6-Digit OTP Code") },
                        placeholder = { Text("••••••") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { verifyOtp() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = CrispWhite,
                            unfocusedTextColor = CrispWhite,
                            focusedBorderColor = ElectricBlueBright,
                            unfocusedBorderColor = CrispWhite.copy(alpha = 0.28f),
                            focusedLabelColor = ElectricBlueBright,
                            unfocusedLabelColor = MutedSlate,
                            focusedContainerColor = ObsidianBlack.copy(alpha = 0.4f),
                            unfocusedContainerColor = ObsidianBlack.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phone_otp_code_input")
                    )

                    Button(
                        onClick = verifyOtp,
                        enabled = !busy && otpInput.length == AuthFormValidator.OTP_CODE_LENGTH,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = CrispWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("phone_verify_otp_button")
                    ) {
                        if (isVerifyingOtp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CrispWhite
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Verifying...")
                        } else {
                            Text(
                                text = stringResource(R.string.auth_verify_otp_button),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                otpSession = null
                                otpInput = ""
                                inlineError = null
                                infoMessage = null
                            },
                            enabled = !busy,
                            modifier = Modifier.testTag("phone_change_number_button")
                        ) {
                            Text("Edit Number", color = MutedSlate)
                        }
                        TextButton(
                            onClick = { sendOtp(true) },
                            enabled = !busy && resendSecondsRemaining == 0,
                            modifier = Modifier.testTag("phone_resend_otp_button")
                        ) {
                            Text(
                                text = if (resendSecondsRemaining > 0) {
                                    "Resend in ${resendSecondsRemaining}s"
                                } else {
                                    "Resend OTP"
                                },
                                color = if (resendSecondsRemaining > 0) MutedSlate else ElectricBlueBright
                            )
                        }
                    }
                }

                AuthDividerWithLabel(label = "OR")

                GoogleSignInBrandedButton(
                    text = stringResource(R.string.auth_continue_with_google),
                    isLoading = isGlobalLoading,
                    enabled = !busy,
                    onClick = onContinueWithGoogle,
                    modifier = Modifier.testTag("phone_screen_google_button")
                )
            }
        }

        AuthSecurityFooter()
        AuthCreatorFooter()
    }

    val confirmTarget = pendingSmsConfirmTarget
    if (confirmTarget != null) {
        val (targetE164, targetIsResend) = confirmTarget
        AlertDialog(
            onDismissRequest = { pendingSmsConfirmTarget = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = AmberWarning
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.auth_sms_confirm_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.auth_sms_confirm_body, targetE164),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(
                        onClick = {
                            pendingSmsConfirmTarget = null
                            onContinueWithGoogle()
                        },
                        modifier = Modifier.testTag("sms_confirm_use_google_button")
                    ) {
                        Text(
                            text = stringResource(R.string.auth_sms_confirm_use_google),
                            color = ElectricBlueBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSmsConfirmTarget = null
                        executeSendOtp(targetE164, targetIsResend)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier.testTag("sms_confirm_send_button")
                ) {
                    Text(stringResource(R.string.auth_sms_confirm_send))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingSmsConfirmTarget = null },
                    modifier = Modifier.testTag("sms_confirm_cancel_button")
                ) {
                    Text(stringResource(R.string.auth_sms_confirm_cancel))
                }
            },
            modifier = Modifier.testTag("sms_cost_warning_dialog")
        )
    }
}
