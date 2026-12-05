package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.BusinessSettingsRepository
import com.example.data.preferences.ThemeMode
import com.example.data.remote.authStateFlow
import com.example.data.remote.signOutFromGoogle
import com.example.ui.PrecificaDoceApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.PrecificaDoceTheme
import com.example.viewmodel.PrecificaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val currentUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val localSettingsRepo = remember { BusinessSettingsRepository(applicationContext) }
            val localSettings by localSettingsRepo.settingsFlow
                .collectAsStateWithLifecycle(initialValue = BusinessSettings())

            val coroutineScope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(applicationContext) }

            val user = currentUser
            if (user == null) {
                val darkTheme = when (localSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                PrecificaDoceTheme(darkTheme = darkTheme) {
                    AuthScreen(onAuthSuccess = {})
                }
            } else {
                key(user.uid) {
                    val viewModel: PrecificaViewModel = viewModel(
                        key = user.uid,
                        factory = PrecificaViewModel.provideFactory(
                            application = application,
                            userId = user.uid,
                            userEmail = user.email,
                            userName = user.displayName
                        )
                    )
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val darkTheme = when (uiState.settings.themeMode) {
                        ThemeMode.SYSTEM -> isSystemInDarkTheme()
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    }

                    PrecificaDoceTheme(darkTheme = darkTheme) {
                        PrecificaDoceApp(
                            viewModel = viewModel,
                            onSignOut = {
                                signOutFromGoogle(
                                    credentialManager = credentialManager,
                                    scope = coroutineScope
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
