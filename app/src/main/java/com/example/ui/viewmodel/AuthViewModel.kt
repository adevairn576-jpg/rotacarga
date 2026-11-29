package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.model.AccountRole
import com.example.data.model.AlertSeverity
import com.example.data.model.UserProfileEntity
import com.example.data.repository.FleetRepository
import com.example.security.SecurityUtils
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

sealed interface AuthGateState {
    data object Loading : AuthGateState
    data object Unauthenticated : AuthGateState
    data class TwoFactorPending(val user: UserProfileEntity) : AuthGateState
    data class Authenticated(val user: UserProfileEntity) : AuthGateState
}

data class TotpPreviewState(
    val code: String = "000000",
    val remainingSeconds: Int = 30
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModel(
    private val repository: FleetRepository,
    private val auth: FirebaseAuth = Firebase.auth
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _selectedRole = MutableStateFlow(AccountRole.DRIVER)
    val selectedRole: StateFlow<AccountRole> = _selectedRole.asStateFlow()

    private val _totpPreview = MutableStateFlow(TotpPreviewState())
    val totpPreview: StateFlow<TotpPreviewState> = _totpPreview.asStateFlow()

    private val _seededUid = MutableStateFlow<String?>(null)
    private var autoSignInAttempted = false

    private val firebaseUserFlow: StateFlow<FirebaseUser?> = auth.authStateFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = auth.currentUser
        )

    private val profileFlow: Flow<UserProfileEntity?> = firebaseUserFlow
        .flatMapLatest { user ->
            if (user == null || user.uid.isBlank()) {
                flowOf(null)
            } else {
                repository.observeProfile(user.uid).catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(AUTH_TAG, "Failed observing user profile", error)
                    emit(null)
                }
            }
        }

    val authGateState: StateFlow<AuthGateState> = combine(
        firebaseUserFlow,
        profileFlow,
        repository.sessionFlow,
        _seededUid
    ) { firebaseUser, profile, session, seededUid ->
        when {
            firebaseUser == null -> AuthGateState.Unauthenticated
            seededUid != firebaseUser.uid || profile == null -> AuthGateState.Loading
            profile.twoFactorEnabled && session.verifiedTwoFactorUid != firebaseUser.uid -> {
                AuthGateState.TwoFactorPending(profile)
            }
            else -> AuthGateState.Authenticated(profile)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = if (auth.currentUser == null) AuthGateState.Unauthenticated else AuthGateState.Loading
    )

    init {
        viewModelScope.launch {
            firebaseUserFlow.collect { user ->
                if (user != null && _seededUid.value != user.uid) {
                    val res = repository.ensureUserWorkspaceSeeded(
                        uid = user.uid,
                        displayName = user.displayName ?: "Gestor RotaCarga",
                        email = user.email ?: "usuario@rotacarga.com.br",
                        preferredRole = _selectedRole.value
                    )
                    res.onSuccess {
                        _seededUid.value = user.uid
                    }.onFailure { err ->
                        _authError.value = err.localizedMessage ?: "Erro ao preparar conta no Firestore."
                    }
                } else if (user == null) {
                    _seededUid.value = null
                }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                val gate = authGateState.value
                if (gate is AuthGateState.TwoFactorPending) {
                    val now = System.currentTimeMillis()
                    _totpPreview.value = TotpPreviewState(
                        code = SecurityUtils.generateTotpCode(gate.user.totpSecret, now),
                        remainingSeconds = SecurityUtils.remainingSecondsInWindow(now)
                    )
                }
                delay(1000L)
            }
        }
    }

    fun selectRole(role: AccountRole) {
        _selectedRole.value = role
        viewModelScope.launch {
            repository.sessionPreferences.setPreferredRole(role.name)
        }
    }

    fun clearError() {
        _authError.value = null
    }

    fun attemptAutoSignIn(context: Context) {
        if (autoSignInAttempted || auth.currentUser != null) return
        autoSignInAttempted = true
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        viewModelScope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(AUTH_TAG, "Silent auto sign-in unavailable: ${e.message}")
            }
        }
    }

    fun onGoogleSignInClicked(context: Context) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            _authError.value = "Configuração Google Sign-In ausente: default_web_client_id não encontrado."
            return
        }

        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            try {
                val activity = context as? Activity
                    ?: throw IllegalStateException("Contexto de Activity necessário para entrar com Google.")
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                } else {
                    _authError.value = "Tipo de credencial inesperado retornado pelo Google."
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_TAG, "Google Sign-In failed", e)
                _authError.value = e.localizedMessage ?: "Falha no login com Google."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun verifyTwoFactorCode(user: UserProfileEntity, code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val ok = repository.verifyTwoFactor(user, code)
            if (!ok) {
                _authError.value = "Código 2FA inválido ou expirado. Confira o token de 6 dígitos ou código de backup."
            }
            _isBusy.value = false
        }
    }

    fun pushTotpNotification(user: UserProfileEntity) {
        viewModelScope.launch {
            val code = SecurityUtils.generateTotpCode(user.totpSecret)
            repository.recordAndPushAlert(
                title = "Código 2FA RotaCarga: $code",
                message = "Use o token $code para concluir seu login seguro (válido por ${SecurityUtils.remainingSecondsInWindow()}s).",
                severity = AlertSeverity.SECURITY
            )
        }
    }

    fun signOut(context: Context) {
        val credentialManager = CredentialManager.create(context.applicationContext)
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    repository.sessionPreferences.clearTwoFactorSession()
                    auth.signOut()
                    _authError.value = null
                }
            }
        }
    }
}
