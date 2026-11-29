package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.SessionState
import com.example.data.repository.FirebaseAiRepository
import com.example.data.repository.FleetRepository
import com.example.data.repository.SubscriptionNegotiationRepository
import com.example.notifications.NotificationHelper
import com.example.security.configureAppCheck
import com.example.ui.MainAppScreen
import com.example.ui.screens.AuthCredentialsScreen
import com.example.ui.screens.TwoFactorVerificationScreen
import com.example.ui.theme.RotaCargaTheme
import com.example.ui.viewmodel.AuthGateState
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.FleetViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)

        setContent {
            val context = LocalContext.current
            val repository = remember(context) { FleetRepository(context.applicationContext) }
            val session by repository.sessionFlow.collectAsStateWithLifecycle(initialValue = SessionState())

            RotaCargaTheme(darkTheme = session.darkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RotaCargaRoot()
                }
            }
        }
    }
}

@Composable
private fun RotaCargaRoot() {
    val activityContext = LocalContext.current
    val authViewModel: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                AuthViewModel(FleetRepository(app.applicationContext))
            }
        }
    )

    LaunchedEffect(Unit) {
        authViewModel.attemptAutoSignIn(activityContext)
    }

    val gateState by authViewModel.authGateState.collectAsStateWithLifecycle()
    val selectedRole by authViewModel.selectedRole.collectAsStateWithLifecycle()
    val isBusy by authViewModel.isBusy.collectAsStateWithLifecycle()
    val authError by authViewModel.authError.collectAsStateWithLifecycle()
    val totpPreview by authViewModel.totpPreview.collectAsStateWithLifecycle()

    when (val state = gateState) {
        AuthGateState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        AuthGateState.Unauthenticated -> {
            AuthCredentialsScreen(
                selectedRole = selectedRole,
                isBusy = isBusy,
                errorMessage = authError,
                onSelectRole = authViewModel::selectRole,
                onGoogleSignInClick = { authViewModel.onGoogleSignInClicked(activityContext) },
                onClearError = authViewModel::clearError
            )
        }

        is AuthGateState.TwoFactorPending -> {
            TwoFactorVerificationScreen(
                user = state.user,
                totpPreview = totpPreview,
                isBusy = isBusy,
                errorMessage = authError,
                onVerifyCode = { code -> authViewModel.verifyTwoFactorCode(state.user, code) },
                onPushCodeNotification = { authViewModel.pushTotpNotification(state.user) },
                onCancelLogout = { authViewModel.signOut(activityContext) }
            )
        }

        is AuthGateState.Authenticated -> {
            val uid = state.user.userId
            key(uid) {
                val fleetViewModel: FleetViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            FleetViewModel(
                                userId = uid,
                                userEmail = state.user.email,
                                repository = FleetRepository(app.applicationContext),
                                subNegRepository = SubscriptionNegotiationRepository(app.applicationContext),
                                aiRepository = FirebaseAiRepository()
                            )
                        }
                    }
                )
                MainAppScreen(
                    initialUser = state.user,
                    viewModel = fleetViewModel,
                    onLogout = { authViewModel.signOut(activityContext) }
                )
            }
        }
    }
}
