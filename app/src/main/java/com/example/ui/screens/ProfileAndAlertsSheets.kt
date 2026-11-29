package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SessionState
import com.example.data.model.AccountRole
import com.example.data.model.NotificationAlertEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfileEntity
import com.example.data.model.isCreatorEmail
import com.example.notifications.NotificationHelper
import com.example.ui.components.AlertItemCard
import com.example.ui.components.UserAvatarImage
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    alerts: List<NotificationAlertEntity>,
    onMarkAllRead: () -> Unit,
    onSendTestPush: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Notificações Push & Alertas",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onMarkAllRead,
                    modifier = Modifier.testTag("mark_alerts_read_button")
                ) {
                    Text("Ler tudo")
                }
            }

            OutlinedButton(
                onClick = onSendTestPush,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("send_test_push_button")
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Disparar Push Local de Teste")
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(alerts, key = { it.id }) { alert ->
                    AlertItemCard(alert = alert)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsSheet(
    profile: UserProfileEntity,
    session: SessionState,
    onSaveProfile: (
        fullName: String,
        role: AccountRole,
        companyOrVehicle: String,
        documentId: String,
        corridor: String,
        twoFactorEnabled: Boolean,
        avatarUri: String?
    ) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onTogglePushNotifications: (Boolean) -> Unit,
    onToggleAutonomousMode: (Boolean) -> Unit,
    onOpenSubscriptions: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current

    var fullName by remember(profile) { mutableStateOf(profile.fullName) }
    var selectedRole by remember(profile) {
        mutableStateOf(AccountRole.entries.firstOrNull { it.name == profile.role } ?: AccountRole.DRIVER)
    }
    var companyOrVehicle by remember(profile) { mutableStateOf(profile.companyOrVehicleName) }
    var documentId by remember(profile) { mutableStateOf(profile.documentId) }
    var corridor by remember(profile) { mutableStateOf(profile.preferredCorridor) }
    var twoFactorEnabled by remember(profile) { mutableStateOf(profile.twoFactorEnabled) }
    var avatarUri by remember(profile) { mutableStateOf(profile.avatarUri) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            avatarUri = uri.toString()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onTogglePushNotifications(granted)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Perfil Personalizado & Segurança 2FA",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                UserAvatarImage(avatarUri = avatarUri, size = 64.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pick_avatar_button")
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Alterar Foto")
                    }
                }
            }

            val isCreator = isCreatorEmail(profile.email)
            val availableRoles = if (isCreator) {
                AccountRole.entries
            } else {
                listOf(AccountRole.DRIVER, AccountRole.COMPANY)
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                availableRoles.forEachIndexed { idx, role ->
                    SegmentedButton(
                        selected = selectedRole == role,
                        onClick = { selectedRole = role },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = availableRoles.size)
                    ) {
                        Text(
                            when (role) {
                                AccountRole.DRIVER -> "Caminhoneiro"
                                AccountRole.COMPANY -> "Empresa"
                                AccountRole.ADMIN -> "Criador"
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            val currentPlan = SubscriptionPlan.entries.firstOrNull { it.name == profile.subscriptionPlanId }
                ?: SubscriptionPlan.FREE_TRIAL
            Surface(
                color = AmberCargo.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, AmberCargo.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isCreator) "Painel do Criador (Assinaturas)" else "Assinatura: ${currentPlan.titlePt}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isCreator) "Gerenciar receita recorrente e assinantes" else "Status: ${profile.subscriptionStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onOpenSubscriptions()
                        },
                        modifier = Modifier.testTag("profile_open_subscriptions_button")
                    ) {
                        Text(if (isCreator) "Receita MRR" else "Planos")
                    }
                }
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Nome completo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = companyOrVehicle,
                onValueChange = { companyOrVehicle = it },
                label = {
                    Text(
                        when (selectedRole) {
                            AccountRole.DRIVER -> "Caminhão e Placa"
                            AccountRole.COMPANY -> "Transportadora"
                            AccountRole.ADMIN -> "Plataforma / Organização"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = documentId,
                onValueChange = { documentId = it },
                label = {
                    Text(
                        when (selectedRole) {
                            AccountRole.DRIVER -> "ANTT / CNH"
                            AccountRole.COMPANY -> "CNPJ"
                            AccountRole.ADMIN -> "Identificador Admin"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = corridor,
                onValueChange = { corridor = it },
                label = { Text("Corredor preferencial") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 2FA Security Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = EmeraldRoute)
                            Column {
                                Text("Autenticação 2FA (TOTP)", style = MaterialTheme.typography.titleSmall)
                                Text("Proteção em duas etapas no login", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = twoFactorEnabled,
                            onCheckedChange = { twoFactorEnabled = it },
                            modifier = Modifier.testTag("toggle_2fa_switch")
                        )
                    }
                    Text(
                        text = "Chave Secreta: ${profile.totpSecret} • Backup: ${profile.backupCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAi
                    )
                }
            }

            HorizontalDivider()

            // System Preferences
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Modo Escuro (Painel Noturno)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = session.darkMode, onCheckedChange = onToggleDarkMode)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notificações Push de Cargas", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = session.pushNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasNotificationPermission(context)) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onTogglePushNotifications(enabled)
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gerenciamento Autônomo IA", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = session.autonomousModeEnabled, onCheckedChange = onToggleAutonomousMode)
            }

            Button(
                onClick = {
                    onSaveProfile(fullName, selectedRole, companyOrVehicle, documentId, corridor, twoFactorEnabled, avatarUri)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_profile_button")
            ) {
                Text("Salvar Perfil e Configurações")
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onLogout()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("logout_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sair da Conta")
            }
        }
    }
}
