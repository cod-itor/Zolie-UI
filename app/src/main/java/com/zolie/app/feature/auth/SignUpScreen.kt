package com.zolie.app.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.BirthDate
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class UsernameStatus {
    IDLE,
    INVALID,
    CHECKING,
    AVAILABLE,
    TAKEN,
    ERROR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignUpScreen(
    authRepository: AuthRepository,
    sessionManager: SessionManager,
    existingFirebaseAccount: FirebaseAuthAccount? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val isKhmer = LocaleController.current() == AppLocale.KHMER
    val isCompleteProfile = existingFirebaseAccount != null

    val prefillParts = existingFirebaseAccount?.displayName
        ?.trim()
        ?.split(Regex("\\s+"), limit = 2)
        .orEmpty()

    var firstName by rememberSaveable { mutableStateOf(prefillParts.getOrNull(0).orEmpty()) }
    var lastName by rememberSaveable { mutableStateOf(prefillParts.getOrNull(1).orEmpty()) }
    var username by rememberSaveable { mutableStateOf("") }
    var usernameStatus by rememberSaveable { mutableStateOf(UsernameStatus.IDLE) }
    var usernameCheckTrigger by rememberSaveable { mutableIntStateOf(0) }
    var email by rememberSaveable { mutableStateOf(existingFirebaseAccount?.email.orEmpty()) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var birthYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var birthMonth by rememberSaveable { mutableStateOf<Int?>(null) }
    var birthDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var hasUnsyncedFirebaseAccount by rememberSaveable {
        mutableStateOf(isCompleteProfile || authRepository.currentAccount() != null)
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val errorNameText = stringResource(R.string.signup_error_name)
    val errorBirthdayText = stringResource(R.string.signup_error_birthday)
    val errorPasswordMismatchText = stringResource(R.string.new_password_mismatch)

    fun handleBack() {
        if (!isCompleteProfile && (hasUnsyncedFirebaseAccount || authRepository.currentAccount() != null)) {
            authRepository.signOutFirebase()
            hasUnsyncedFirebaseAccount = false
        }
        onBack()
    }

    BackHandler(enabled = !isCompleteProfile && hasUnsyncedFirebaseAccount) {
        handleBack()
    }

    // Live Debounced Username Check
    LaunchedEffect(username, usernameCheckTrigger) {
        val normalized = AuthValidator.normalizeUsername(username)
        if (normalized.isEmpty()) {
            usernameStatus = UsernameStatus.IDLE
            return@LaunchedEffect
        }
        if (!AuthValidator.isValidUsername(normalized)) {
            usernameStatus = UsernameStatus.INVALID
            return@LaunchedEffect
        }
        usernameStatus = UsernameStatus.CHECKING
        delay(400L)
        when (val result = authRepository.checkUsernameAvailability(normalized)) {
            is ApiResult.Success -> {
                usernameStatus = if (result.data.available) UsernameStatus.AVAILABLE else UsernameStatus.TAKEN
            }
            is ApiResult.Failure -> {
                usernameStatus = UsernameStatus.ERROR
            }
        }
    }

    val selectedBirthDate = if (birthYear != null && birthMonth != null && birthDay != null) {
        BirthDate(birthYear!!, birthMonth!!, birthDay!!)
    } else {
        null
    }

    fun submit() {
        if (isSubmitting) return
        val fullName = listOf(firstName.trim(), lastName.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        if (fullName.isEmpty()) {
            errorMessage = errorNameText
            return
        }
        if (selectedBirthDate == null) {
            errorMessage = errorBirthdayText
            return
        }
        if (!isCompleteProfile && authRepository.currentAccount() == null && password != confirmPassword) {
            errorMessage = errorPasswordMismatchText
            return
        }
        val profileValidationError = authRepository.validateProfileSync(
            username = username,
            displayName = fullName,
            birthDate = selectedBirthDate,
            termsAccepted = true
        )
        if (profileValidationError != null) {
            errorMessage = profileValidationError.resolveMessage(context)
            return
        }

        errorMessage = null
        scope.launch {
            isSubmitting = true
            // Step 1: Ensure Firebase account exists (only after all local Step 2 checks pass)
            if (authRepository.currentAccount() == null) {
                val created = authRepository.signUpWithEmail(email, password)
                if (created is ApiResult.Failure) {
                    errorMessage = created.error.resolveMessage(context)
                    isSubmitting = false
                    return@launch
                }
                hasUnsyncedFirebaseAccount = true
            }
            // Step 2: Sync profile to Zolie-Api
            when (val synced = authRepository.syncProfile(
                username = username,
                displayName = fullName,
                birthDate = selectedBirthDate,
                termsAccepted = true
            )) {
                is ApiResult.Success -> {
                    sessionManager.onProfileSynced(synced.data, showInterests = true)
                }
                is ApiResult.Failure -> {
                    errorMessage = synced.error.resolveMessage(context)
                }
            }
            isSubmitting = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header + Stepper
        Column(modifier = Modifier.padding(horizontal = ZolieSpacing.xxl)) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZolieCircleBackButton(onClick = ::handleBack)
                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                Column {
                    Text(
                        text = stringResource(
                            if (isCompleteProfile) R.string.signup_complete_title else R.string.signup_title
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.signup_step_1),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.lg))
            OnboardingStepBar(currentStep = 1)
        }

        // Form Fields
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.xl)
        ) {
            // First & Last Name Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                ZolieTextField(
                    value = firstName,
                    onValueChange = {
                        firstName = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.signup_first_name),
                    placeholder = stringResource(R.string.signup_first_name_hint),
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                ZolieTextField(
                    value = lastName,
                    onValueChange = {
                        lastName = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.signup_last_name),
                    placeholder = stringResource(R.string.signup_last_name_hint),
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            // Username Field with Live Availability Check
            val usernameHelper = when (usernameStatus) {
                UsernameStatus.CHECKING -> stringResource(R.string.signup_username_checking)
                UsernameStatus.AVAILABLE -> stringResource(R.string.signup_username_available)
                else -> null
            }
            val usernameError = when (usernameStatus) {
                UsernameStatus.INVALID -> stringResource(R.string.signup_username_invalid)
                UsernameStatus.TAKEN -> stringResource(R.string.signup_username_taken)
                UsernameStatus.ERROR -> stringResource(R.string.signup_username_check_failed)
                else -> null
            }

            ZolieTextField(
                value = username,
                onValueChange = {
                    username = it.replace(" ", "")
                    errorMessage = null
                },
                label = stringResource(R.string.signup_username),
                placeholder = stringResource(R.string.signup_username_hint),
                enabled = !isSubmitting,
                helperText = usernameHelper,
                helperColor = if (usernameStatus == UsernameStatus.AVAILABLE) colors.statusSuccess else colors.textTertiary,
                errorText = usernameError,
                reserveSupportingSpace = true,
                leadingIcon = {
                    Text(
                        text = "@",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textSecondary
                    )
                },
                trailingIcon = {
                    when (usernameStatus) {
                        UsernameStatus.CHECKING -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.brandPrimary
                        )
                        UsernameStatus.AVAILABLE -> Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = colors.statusSuccess
                        )
                        UsernameStatus.TAKEN, UsernameStatus.INVALID -> Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = colors.statusError
                        )
                        UsernameStatus.ERROR -> IconButton(onClick = { usernameCheckTrigger += 1 }) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                tint = colors.statusError
                            )
                        }
                        UsernameStatus.IDLE -> {}
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )

            // Email & Password (hidden when already signed in via Google/Phone)
            if (!isCompleteProfile) {
                Spacer(modifier = Modifier.height(ZolieSpacing.xs))

                ZolieTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.signup_email),
                    placeholder = stringResource(R.string.signup_email_hint),
                    enabled = !isSubmitting && !hasUnsyncedFirebaseAccount,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Mail,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    )
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                ZolieTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.signup_password),
                    placeholder = stringResource(R.string.signup_password_hint),
                    enabled = !isSubmitting && !hasUnsyncedFirebaseAccount,
                    isPassword = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                val confirmMismatch = confirmPassword.isNotEmpty() && confirmPassword != password
                ZolieTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.new_password_confirm),
                    placeholder = stringResource(R.string.signup_confirm_password_hint),
                    enabled = !isSubmitting && !hasUnsyncedFirebaseAccount,
                    isPassword = true,
                    errorText = if (confirmMismatch) errorPasswordMismatchText else null,
                    reserveSupportingSpace = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = colors.textTertiary
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xs))

            // Birthday Picker Trigger
            Text(
                text = stringResource(R.string.signup_birthday),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.xs))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.surfaceContainer)
                    .clickable(enabled = !isSubmitting) { showDatePicker = true }
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = colors.textTertiary
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                Text(
                    text = selectedBirthDate?.let { formatReadableDate(it, isKhmer) }
                        ?: stringResource(R.string.signup_birthday_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selectedBirthDate != null) colors.textPrimary else colors.textTertiary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textTertiary
                )
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.xs))
            Text(
                text = stringResource(R.string.signup_birthday_helper),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.statusError
                )
            }
        }

        // Pinned Continue Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val canSubmit = firstName.isNotBlank() &&
                usernameStatus == UsernameStatus.AVAILABLE &&
                selectedBirthDate != null &&
                (
                    isCompleteProfile ||
                        hasUnsyncedFirebaseAccount ||
                        (email.isNotBlank() && password.length >= AuthValidator.MIN_PASSWORD_LENGTH && password == confirmPassword)
                    )

            ZolieButton(
                text = stringResource(R.string.action_continue),
                onClick = ::submit,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = isSubmitting,
                enabled = canSubmit
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Text(
                text = stringResource(R.string.signup_terms),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showDatePicker) {
        val today = BirthDate.today()
        val maxSelectableMillis = toUtcMillis(today)
        val initialMillis = selectedBirthDate?.let(::toUtcMillis) ?: defaultBirthMillis()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            yearRange = BirthDate.MIN_BIRTH_YEAR..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= maxSelectableMillis

                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = fromUtcMillis(millis)
                            birthYear = picked.year
                            birthMonth = picked.month
                            birthDay = picked.day
                            errorMessage = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun defaultBirthMillis(): Long = toUtcMillis(BirthDate(2003, 3, 12))

private fun toUtcMillis(date: BirthDate): Long {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    cal.clear()
    cal.set(date.year, date.month - 1, date.day, 0, 0, 0)
    return cal.timeInMillis
}

private fun fromUtcMillis(millis: Long): BirthDate {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = millis
    return BirthDate(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        day = cal.get(Calendar.DAY_OF_MONTH)
    )
}

private fun formatReadableDate(date: BirthDate, isKhmer: Boolean): String {
    val locale = if (isKhmer) Locale.forLanguageTag("km") else Locale.ENGLISH
    val months = DateFormatSymbols(locale).months
    val monthName = months.getOrNull(date.month - 1).orEmpty()
    return "${date.day} $monthName ${date.year}"
}