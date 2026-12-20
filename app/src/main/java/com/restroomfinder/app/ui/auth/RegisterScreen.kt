package com.restroomfinder.app.ui.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.AppTextField
import com.restroomfinder.app.ui.components.PrimaryButton
import com.restroomfinder.app.ui.components.SecondaryButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    state: RegisterFormState,
    onNameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onConfirmPasswordChanged: (String) -> Unit,
    onTermsChanged: (Boolean) -> Unit,
    onSubmitRegister: () -> Unit,
    onBackToLoginClick: () -> Unit,
    onGoogleSignInClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.auth_create_account),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackToLoginClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!state.generalError.isNullOrBlank()) {
                AuthErrorBanner(
                    message = state.generalError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_error_banner")
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            AppTextField(
                value = state.name,
                onValueChange = onNameChanged,
                label = stringResource(R.string.auth_name_label),
                placeholder = stringResource(R.string.auth_name_placeholder),
                errorMessage = state.nameError?.toLocalizedMessage(),
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.testTag("register_name_field")
            )

            Spacer(modifier = Modifier.height(4.dp))

            AppTextField(
                value = state.email,
                onValueChange = onEmailChanged,
                label = stringResource(R.string.auth_identifier_label) + " *",
                placeholder = stringResource(R.string.auth_identifier_placeholder),
                errorMessage = state.emailError?.toLocalizedMessage(),
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.testTag("register_email_field")
            )

            Spacer(modifier = Modifier.height(4.dp))

            AppTextField(
                value = state.password,
                onValueChange = onPasswordChanged,
                label = stringResource(R.string.auth_password_label) + " *",
                placeholder = stringResource(R.string.auth_register_password_placeholder),
                errorMessage = state.passwordError?.toLocalizedMessage(),
                isPassword = true,
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.testTag("register_password_field")
            )

            Spacer(modifier = Modifier.height(4.dp))

            AppTextField(
                value = state.confirmPassword,
                onValueChange = onConfirmPasswordChanged,
                label = stringResource(R.string.auth_confirm_password_label),
                placeholder = stringResource(R.string.auth_confirm_password_placeholder),
                errorMessage = state.confirmPasswordError?.toLocalizedMessage(),
                isPassword = true,
                enabled = !state.isLoading,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmitRegister() }),
                modifier = Modifier.testTag("register_confirm_password_field")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(
                        enabled = !state.isLoading,
                        role = Role.Checkbox,
                        onClick = { onTermsChanged(!state.termsAccepted) }
                    )
                    .testTag("register_terms_checkbox"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = state.termsAccepted,
                    onCheckedChange = null
                )
                Text(
                    text = stringResource(R.string.auth_terms_checkbox),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            if (state.termsError != null) {
                Text(
                    text = state.termsError.toLocalizedMessage(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, bottom = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            PrimaryButton(
                text = stringResource(R.string.auth_register_button),
                onClick = onSubmitRegister,
                isLoading = state.isLoading,
                modifier = Modifier.testTag("register_submit_button")
            )

            Spacer(modifier = Modifier.height(10.dp))

            SecondaryButton(
                text = stringResource(R.string.auth_continue_google),
                onClick = onGoogleSignInClick,
                enabled = !state.isLoading,
                modifier = Modifier.testTag("register_google_button")
            )

            Spacer(modifier = Modifier.height(12.dp))

            AppTextButton(
                text = stringResource(R.string.auth_already_have_account),
                onClick = onBackToLoginClick,
                enabled = !state.isLoading
            )
        }
    }
}
