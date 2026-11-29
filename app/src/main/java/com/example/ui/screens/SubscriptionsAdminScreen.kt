package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountRole
import com.example.data.model.CREATOR_ADMIN_EMAIL
import com.example.data.model.PlatformSubscriptionEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserProfileEntity
import com.example.ui.components.FleetKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsAdminScreen(
    profile: UserProfileEntity,
    isCreatorAdmin: Boolean,
    subscriptions: List<PlatformSubscriptionEntity>,
    onSubscribePlan: (
        plan: SubscriptionPlan,
        billingCycle: String,
        autoRenew: Boolean,
        paymentMethodSummary: String
    ) -> Unit,
    onAdminUpdateStatus: (PlatformSubscriptionEntity, SubscriptionStatus) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var billingCycle by remember { mutableStateOf("MONTHLY") }
    var autoRenew by remember { mutableStateOf(true) }
    var paymentMethod by remember { mutableStateOf("PIX Recorrente") }

    val activeSubs = subscriptions.filter { it.status == SubscriptionStatus.ACTIVE.name && it.planId != SubscriptionPlan.CREATOR_OWNER.name }
    val totalMrrBrl = activeSubs.sumOf { it.creatorNetRevenueBrl }
    val driverSubscribers = activeSubs.count { it.subscriberRole == AccountRole.DRIVER.name }
    val companySubscribers = activeSubs.count { it.subscriberRole == AccountRole.COMPANY.name }
    val currentPlan = SubscriptionPlan.entries.firstOrNull { it.name == profile.subscriptionPlanId }
        ?: SubscriptionPlan.FREE_TRIAL

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isCreatorAdmin) "Receita do Criador & Assinaturas" else "Planos de Assinatura",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("subscriptions_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isCreatorAdmin) {
                item {
                    Surface(
                        color = AmberCargo.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberCargo.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = AmberCargo, modifier = Modifier.size(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Painel do Criador e Administrador",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Conta proprietária: $CREATOR_ADMIN_EMAIL • 100% da receita de assinaturas de empresas e motoristas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FleetKpiCard(
                            label = "MRR RECEBIDO",
                            value = formatBrl(totalMrrBrl),
                            subtitle = "ARR proj. ${formatBrl(totalMrrBrl * 12)}",
                            accentColor = EmeraldRoute,
                            icon = Icons.Filled.AccountBalanceWallet,
                            modifier = Modifier.weight(1f)
                        )
                        FleetKpiCard(
                            label = "ASSINANTES ATIVOS",
                            value = "${activeSubs.size}",
                            subtitle = "$companySubscribers empresas • $driverSubscribers motoristas",
                            accentColor = CyanAi,
                            icon = Icons.Filled.Groups,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Current user's plan banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, EmeraldRoute.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Seu Plano Atual", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(text = profile.subscriptionStatus, color = EmeraldRoute)
                        }
                        Text(
                            text = "${currentPlan.titlePt} • ${formatBrl(currentPlan.monthlyPriceBrl)}/mês",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldRoute,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentPlan.featuresPt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Billing options
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Ciclo & Forma de Pagamento", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("MONTHLY" to "Mensal", "ANNUAL" to "Anual (-15%)").forEachIndexed { idx, (key, label) ->
                                SegmentedButton(
                                    selected = billingCycle == key,
                                    onClick = { billingCycle = key },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
                                ) {
                                    Text(label)
                                }
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf("PIX Recorrente", "Cartão Corporativo").forEachIndexed { idx, method ->
                                SegmentedButton(
                                    selected = paymentMethod == method,
                                    onClick = { paymentMethod = method },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
                                ) {
                                    Text(method)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Renovação automática mensal", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = autoRenew, onCheckedChange = { autoRenew = it })
                        }
                    }
                }
            }

            // Available Subscription Plans
            item {
                Text(
                    text = "Planos para Motoristas e Empresas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            val selectablePlans = listOf(
                SubscriptionPlan.DRIVER_PRO,
                SubscriptionPlan.COMPANY_FLEET,
                SubscriptionPlan.ENTERPRISE_FLEET
            )
            items(selectablePlans, key = { it.name }) { plan ->
                val isCurrent = profile.subscriptionPlanId == plan.name
                val effectivePrice = if (billingCycle == "ANNUAL") plan.monthlyPriceBrl * 0.85 else plan.monthlyPriceBrl
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isCurrent) EmeraldRoute else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.titlePt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(plan.targetAudiencePt, style = MaterialTheme.typography.labelSmall, color = CyanAi)
                            }
                            Text(
                                text = "${formatBrl(effectivePrice)}/mês",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldRoute,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(plan.featuresPt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(
                            onClick = { onSubscribePlan(plan, billingCycle, autoRenew, paymentMethod) },
                            enabled = !isCurrent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscribe_plan_${plan.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = if (isCurrent) Icons.Filled.Verified else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (isCurrent) "Plano Ativo" else "Assinar ${plan.titlePt}")
                        }
                    }
                }
            }

            if (isCreatorAdmin) {
                item {
                    Text(
                        text = "Assinantes Recebidos na Plataforma (${subscriptions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(subscriptions, key = { it.id.ifBlank { it.userId } }) { sub ->
                    val subStatus = SubscriptionStatus.entries.firstOrNull { it.name == sub.status } ?: SubscriptionStatus.TRIAL
                    val statusColor = when (subStatus) {
                        SubscriptionStatus.ACTIVE -> EmeraldRoute
                        SubscriptionStatus.TRIAL -> CyanAi
                        SubscriptionStatus.PAST_DUE -> AmberCargo
                        SubscriptionStatus.CANCELED -> CoralAlert
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.subscriberName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${sub.subscriberEmail} • ${sub.subscriberRole}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(text = subStatus.labelPt, color = statusColor)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${sub.planName} (${sub.billingCycle})", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${formatBrl(sub.monthlyPriceBrl)}/mês",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldRoute
                                )
                            }
                            Text(
                                text = "Pagamento: ${sub.paymentMethodSummary} • Próx. cobrança: ${sub.nextBillingDateLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (sub.planId != SubscriptionPlan.CREATOR_OWNER.name) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (subStatus != SubscriptionStatus.ACTIVE) {
                                        FilledTonalButton(
                                            onClick = { onAdminUpdateStatus(sub, SubscriptionStatus.ACTIVE) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Ativar")
                                        }
                                    }
                                    if (subStatus != SubscriptionStatus.PAST_DUE) {
                                        OutlinedButton(
                                            onClick = { onAdminUpdateStatus(sub, SubscriptionStatus.PAST_DUE) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Pendente")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
