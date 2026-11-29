package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountRole
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.NegotiationProposalEntity
import com.example.data.model.NegotiationStatus
import com.example.data.model.UserProfileEntity
import com.example.data.repository.NegotiationAiAdvice
import com.example.ui.components.FleetKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute
import com.example.ui.viewmodel.AiTaskState

private enum class NegotiationFilter(val labelPt: String) {
    ALL("Todas"),
    ACTIVE("Em Negociação"),
    AGREED("Acordos Fechados")
}

@Composable
fun NegotiationsScreen(
    profile: UserProfileEntity,
    negotiations: List<FreightNegotiationEntity>,
    proposals: List<NegotiationProposalEntity>,
    aiAdviceState: AiTaskState<NegotiationAiAdvice>,
    onSelectNegotiation: (String?) -> Unit,
    onCreateNegotiation: (
        loadTitle: String,
        cargoType: String,
        originCity: String,
        destinationCity: String,
        distanceKm: Int,
        weightTons: Double,
        truckPlate: String,
        pickupWindow: String,
        deliveryDeadline: String,
        loadingToleranceHours: Int,
        proposedFreightBrl: Double,
        advancePaymentPct: Int,
        paymentTerms: String,
        tollIncluded: Boolean,
        tollValueBrl: Double,
        unloadingFeeBrl: Double,
        detentionHourlyRateBrl: Double,
        insuranceAndTaxPct: Double,
        notes: String
    ) -> Unit,
    onSubmitCounterProposal: (
        negotiation: FreightNegotiationEntity,
        actingAsRole: AccountRole,
        pickupWindow: String,
        deliveryDeadline: String,
        loadingToleranceHours: Int,
        proposedFreightBrl: Double,
        advancePaymentPct: Int,
        paymentTerms: String,
        tollIncluded: Boolean,
        tollValueBrl: Double,
        unloadingFeeBrl: Double,
        detentionHourlyRateBrl: Double,
        insuranceAndTaxPct: Double,
        notes: String
    ) -> Unit,
    onAcceptNegotiation: (FreightNegotiationEntity, AccountRole) -> Unit,
    onRejectNegotiation: (FreightNegotiationEntity, AccountRole) -> Unit,
    onEvaluateWithAi: (FreightNegotiationEntity, AccountRole) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(NegotiationFilter.ALL) }
    var showNewDialog by remember { mutableStateOf(false) }
    var activeNegotiationId by remember { mutableStateOf<String?>(null) }

    val activeNegotiation = remember(negotiations, activeNegotiationId) {
        negotiations.firstOrNull { it.id == activeNegotiationId }
    }

    val filtered = remember(negotiations, selectedFilter) {
        when (selectedFilter) {
            NegotiationFilter.ALL -> negotiations
            NegotiationFilter.ACTIVE -> negotiations.filter {
                it.status == NegotiationStatus.OPEN_OFFER.name || it.status == NegotiationStatus.COUNTER_PROPOSAL.name
            }
            NegotiationFilter.AGREED -> negotiations.filter { it.status == NegotiationStatus.AGREED.name }
        }
    }

    val openCount = negotiations.count {
        it.status == NegotiationStatus.OPEN_OFFER.name || it.status == NegotiationStatus.COUNTER_PROPOSAL.name
    }
    val agreedValue = negotiations.filter { it.status == NegotiationStatus.AGREED.name }
        .sumOf { it.proposedFreightBrl }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FleetKpiCard(
                    label = "MESA ATIVA",
                    value = "$openCount rodadas",
                    subtitle = "Empresa ↔ Motorista",
                    accentColor = CyanAi,
                    icon = Icons.Filled.Handshake,
                    modifier = Modifier.weight(1f)
                )
                FleetKpiCard(
                    label = "FRETES ACORDADOS",
                    value = formatBrl(agreedValue),
                    subtitle = "Valores + encargos",
                    accentColor = EmeraldRoute,
                    icon = Icons.Filled.Payments,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Negociações de Carga & Encargos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Horários, valores, vale-pedágio, descarga e diária parada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showNewDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_negotiation_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NegotiationFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.labelPt) },
                            modifier = Modifier.testTag("neg_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id.ifBlank { it.loadTitle + it.originCity } }) { item ->
            NegotiationCard(
                negotiation = item,
                onOpen = {
                    activeNegotiationId = item.id
                    onSelectNegotiation(item.id)
                }
            )
        }
    }

    if (activeNegotiation != null) {
        NegotiationDetailSheet(
            profile = profile,
            negotiation = activeNegotiation,
            proposals = proposals,
            aiAdviceState = aiAdviceState,
            onDismiss = {
                activeNegotiationId = null
                onSelectNegotiation(null)
            },
            onEvaluateWithAi = { role -> onEvaluateWithAi(activeNegotiation, role) },
            onSubmitCounter = { role, pickup, delivery, tolHours, freight, advPct, terms, tollInc, tollVal, unload, detention, taxPct, notes ->
                onSubmitCounterProposal(
                    activeNegotiation, role, pickup, delivery, tolHours, freight, advPct,
                    terms, tollInc, tollVal, unload, detention, taxPct, notes
                )
            },
            onAccept = { role -> onAcceptNegotiation(activeNegotiation, role) },
            onReject = { role -> onRejectNegotiation(activeNegotiation, role) }
        )
    }

    if (showNewDialog) {
        NewNegotiationDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { title, cargo, origin, dest, dist, weight, plate, pickup, delivery, tolH, freight, advPct, terms, tollInc, tollVal, unload, detention, taxPct, notes ->
                onCreateNegotiation(
                    title, cargo, origin, dest, dist, weight, plate,
                    pickup, delivery, tolH, freight, advPct, terms,
                    tollInc, tollVal, unload, detention, taxPct, notes
                )
                showNewDialog = false
            }
        )
    }
}

@Composable
private fun NegotiationCard(
    negotiation: FreightNegotiationEntity,
    onOpen: () -> Unit
) {
    val status = NegotiationStatus.entries.firstOrNull { it.name == negotiation.status } ?: NegotiationStatus.OPEN_OFFER
    val statusColor = when (status) {
        NegotiationStatus.OPEN_OFFER -> AmberCargo
        NegotiationStatus.COUNTER_PROPOSAL -> CyanAi
        NegotiationStatus.AGREED -> EmeraldRoute
        NegotiationStatus.REJECTED -> CoralAlert
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp),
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
                    Text(negotiation.loadTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${negotiation.originCity} → ${negotiation.destinationCity} • ${negotiation.distanceKm} km • ${negotiation.weightTons}t",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(text = status.labelPt, color = statusColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Empresa: ${negotiation.companyName}", style = MaterialTheme.typography.labelSmall)
                Text("Motorista: ${negotiation.driverName}", style = MaterialTheme.typography.labelSmall)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = CyanAi, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Coleta: ${negotiation.pickupWindow} | Entrega: ${negotiation.deliveryDeadline}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Frete: ${formatBrl(negotiation.proposedFreightBrl)} (${negotiation.advancePaymentPct}% adiant.)",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldRoute,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rodada #${negotiation.roundCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Encargos: Pedágio ${if (negotiation.tollIncluded) "Incluso (${formatBrl(negotiation.tollValueBrl)})" else "Por conta"} • Descarga ${formatBrl(negotiation.unloadingFeeBrl)} • Estadia ${formatBrl(negotiation.detentionHourlyRateBrl)}/h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = negotiation.lastNotes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilledTonalButton(
                onClick = onOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_negotiation_${negotiation.id}")
            ) {
                Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (status == NegotiationStatus.OPEN_OFFER || status == NegotiationStatus.COUNTER_PROPOSAL)
                        "Negociar Horários, Valores & Encargos"
                    else
                        "Ver Termos e Histórico (${negotiation.roundCount})"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NegotiationDetailSheet(
    profile: UserProfileEntity,
    negotiation: FreightNegotiationEntity,
    proposals: List<NegotiationProposalEntity>,
    aiAdviceState: AiTaskState<NegotiationAiAdvice>,
    onDismiss: () -> Unit,
    onEvaluateWithAi: (AccountRole) -> Unit,
    onSubmitCounter: (
        actingAsRole: AccountRole,
        pickupWindow: String,
        deliveryDeadline: String,
        loadingToleranceHours: Int,
        proposedFreightBrl: Double,
        advancePaymentPct: Int,
        paymentTerms: String,
        tollIncluded: Boolean,
        tollValueBrl: Double,
        unloadingFeeBrl: Double,
        detentionHourlyRateBrl: Double,
        insuranceAndTaxPct: Double,
        notes: String
    ) -> Unit,
    onAccept: (AccountRole) -> Unit,
    onReject: (AccountRole) -> Unit
) {
    val defaultRole = if (profile.role == AccountRole.DRIVER.name) AccountRole.DRIVER else AccountRole.COMPANY
    var actingAsRole by remember(negotiation.id) { mutableStateOf(defaultRole) }
    var pickupWindow by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.pickupWindow) }
    var deliveryDeadline by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.deliveryDeadline) }
    var toleranceHours by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.loadingToleranceHours.toString()) }
    var freightBrl by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.proposedFreightBrl.toInt().toString()) }
    var advancePct by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.advancePaymentPct.toString()) }
    var paymentTerms by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.paymentTerms) }
    var tollIncluded by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.tollIncluded) }
    var tollValueBrl by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.tollValueBrl.toInt().toString()) }
    var unloadingFeeBrl by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.unloadingFeeBrl.toInt().toString()) }
    var detentionRateBrl by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.detentionHourlyRateBrl.toInt().toString()) }
    var taxPct by remember(negotiation.id, negotiation.roundCount) { mutableStateOf(negotiation.insuranceAndTaxPct.toString()) }
    var notes by remember(negotiation.id, negotiation.roundCount) { mutableStateOf("") }

    val isEditable = negotiation.status == NegotiationStatus.OPEN_OFFER.name ||
        negotiation.status == NegotiationStatus.COUNTER_PROPOSAL.name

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
                text = negotiation.loadTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${negotiation.originCity} → ${negotiation.destinationCity} • ${negotiation.cargoType} • ${negotiation.weightTons}t",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Financial Summary Box (Driver Net vs Company Cost)
            Surface(
                color = EmeraldRoute.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, EmeraldRoute.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Líquido Motorista", style = MaterialTheme.typography.labelSmall)
                        Text(
                            formatBrl(negotiation.netDriverPayoutBrl),
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldRoute,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("Custo Total Empresa", style = MaterialTheme.typography.labelSmall)
                        Text(
                            formatBrl(negotiation.totalCompanyCostBrl),
                            style = MaterialTheme.typography.titleMedium,
                            color = CyanAi,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isEditable) {
                Text("Negociar como:", style = MaterialTheme.typography.labelLarge)
                val negotiationRoles = listOf(AccountRole.COMPANY, AccountRole.DRIVER)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    negotiationRoles.forEachIndexed { idx, r ->
                        SegmentedButton(
                            selected = actingAsRole == r,
                            onClick = { actingAsRole = r },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = negotiationRoles.size)
                        ) {
                            Text(if (r == AccountRole.COMPANY) "Empresa" else "Motorista")
                        }
                    }
                }

                OutlinedButton(
                    onClick = { onEvaluateWithAi(actingAsRole) },
                    enabled = aiAdviceState !is AiTaskState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_evaluate_negotiation_button")
                ) {
                    if (aiAdviceState is AiTaskState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Analisando ANTT, Pedágio & Horários...")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sugerir Contraproposta Justa (Gemini IA)")
                    }
                }

                if (aiAdviceState is AiTaskState.Success) {
                    val advice = aiAdviceState.data
                    Surface(
                        color = CyanAi.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Sugestão Gemini IA", style = MaterialTheme.typography.labelLarge, color = CyanAi)
                            Text(advice.fairnessSummary, style = MaterialTheme.typography.bodySmall)
                            TextButton(
                                onClick = {
                                    freightBrl = advice.suggestedFreightBrl.toInt().toString()
                                    tollValueBrl = advice.suggestedTollBrl.toInt().toString()
                                    unloadingFeeBrl = advice.suggestedUnloadingFeeBrl.toInt().toString()
                                    detentionRateBrl = advice.suggestedDetentionHourlyBrl.toInt().toString()
                                    pickupWindow = advice.suggestedPickupWindow
                                    notes = "Contraproposta ajustada com base na mediação IA."
                                }
                            ) {
                                Text("Aplicar Sugestão nos Campos")
                            }
                        }
                    }
                }

                // Horários
                Text("1. Horários & Janela", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = pickupWindow, onValueChange = { pickupWindow = it }, label = { Text("Janela de coleta") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = deliveryDeadline, onValueChange = { deliveryDeadline = it }, label = { Text("Prazo entrega") }, modifier = Modifier.weight(1.4f), singleLine = true)
                    OutlinedTextField(value = toleranceHours, onValueChange = { toleranceHours = it }, label = { Text("Tolerância (h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.8f), singleLine = true)
                }

                // Valores
                Text("2. Valores & Pagamento", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = freightBrl, onValueChange = { freightBrl = it }, label = { Text("Frete base (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = advancePct, onValueChange = { advancePct = it }, label = { Text("Adiantamento (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = paymentTerms, onValueChange = { paymentTerms = it }, label = { Text("Condição de pagamento") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                // Encargos
                Text("3. Encargos (Pedágio, Descarga, Estadia & Seguro)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vale-Pedágio pago pela Empresa", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = tollIncluded, onCheckedChange = { tollIncluded = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tollValueBrl, onValueChange = { tollValueBrl = it }, label = { Text("Pedágio (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = unloadingFeeBrl, onValueChange = { unloadingFeeBrl = it }, label = { Text("Descarga/Chapa (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = detentionRateBrl, onValueChange = { detentionRateBrl = it }, label = { Text("Estadia (R$/h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = taxPct, onValueChange = { taxPct = it }, label = { Text("Encargos/Seg (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observação da contraproposta") },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onSubmitCounter(
                            actingAsRole,
                            pickupWindow,
                            deliveryDeadline,
                            toleranceHours.toIntOrNull() ?: negotiation.loadingToleranceHours,
                            freightBrl.toDoubleOrNull() ?: negotiation.proposedFreightBrl,
                            advancePct.toIntOrNull() ?: negotiation.advancePaymentPct,
                            paymentTerms,
                            tollIncluded,
                            tollValueBrl.toDoubleOrNull() ?: negotiation.tollValueBrl,
                            unloadingFeeBrl.toDoubleOrNull() ?: negotiation.unloadingFeeBrl,
                            detentionRateBrl.toDoubleOrNull() ?: negotiation.detentionHourlyRateBrl,
                            taxPct.toDoubleOrNull() ?: negotiation.insuranceAndTaxPct,
                            notes.ifBlank { "Contraproposta atualizando horários, valor e encargos." }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("submit_counter_proposal_button")
                ) {
                    Text("Enviar Contraproposta")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            onAccept(actingAsRole)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("accept_negotiation_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fechar Acordo")
                    }
                    OutlinedButton(
                        onClick = {
                            onReject(actingAsRole)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reject_negotiation_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recusar")
                    }
                }
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.History, contentDescription = null, tint = CyanAi, modifier = Modifier.size(18.dp))
                Text("Histórico de Rodadas (${proposals.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            proposals.forEach { prop ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Rodada #${prop.roundNumber} • ${if (prop.proposerRole == AccountRole.DRIVER.name) "Motorista" else "Empresa"} (${prop.proposerName})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Frete ${formatBrl(prop.proposedFreightBrl)} • Pedágio ${formatBrl(prop.tollValueBrl)} • Descarga ${formatBrl(prop.unloadingFeeBrl)} • Estadia ${formatBrl(prop.detentionHourlyRateBrl)}/h",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldRoute
                        )
                        Text(
                            text = "Coleta: ${prop.pickupWindow} | Entrega: ${prop.deliveryDeadline}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(text = prop.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewNegotiationDialog(
    onDismiss: () -> Unit,
    onCreate: (
        loadTitle: String,
        cargoType: String,
        originCity: String,
        destinationCity: String,
        distanceKm: Int,
        weightTons: Double,
        truckPlate: String,
        pickupWindow: String,
        deliveryDeadline: String,
        loadingToleranceHours: Int,
        proposedFreightBrl: Double,
        advancePaymentPct: Int,
        paymentTerms: String,
        tollIncluded: Boolean,
        tollValueBrl: Double,
        unloadingFeeBrl: Double,
        detentionHourlyRateBrl: Double,
        insuranceAndTaxPct: Double,
        notes: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("Carga Industrial Paletizada") }
    var origin by remember { mutableStateOf("Curitiba - PR") }
    var dest by remember { mutableStateOf("São Paulo - SP") }
    var weight by remember { mutableStateOf("24") }
    var pickup by remember { mutableStateOf("Amanhã • 07:00 - 09:00") }
    var delivery by remember { mutableStateOf("Amanhã • até 20:00") }
    var freight by remember { mutableStateOf("7900") }
    var toll by remember { mutableStateOf("420") }
    var unloading by remember { mutableStateOf("320") }
    var detention by remember { mutableStateOf("95") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Abrir Mesa de Negociação") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Carga") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = origin, onValueChange = { origin = it }, label = { Text("Origem") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Destino") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = pickup, onValueChange = { pickup = it }, label = { Text("Horário coleta") }, singleLine = true)
                OutlinedTextField(value = delivery, onValueChange = { delivery = it }, label = { Text("Prazo entrega") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = freight, onValueChange = { freight = it }, label = { Text("Frete (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Peso (t)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.7f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = toll, onValueChange = { toll = it }, label = { Text("Pedágio (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = unloading, onValueChange = { unloading = it }, label = { Text("Descarga (R$)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = detention, onValueChange = { detention = it }, label = { Text("Estadia hora parada (R$/h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        title.ifBlank { "Frete Direto" },
                        "Paletes Secos",
                        origin.ifBlank { "Curitiba - PR" },
                        dest.ifBlank { "São Paulo - SP" },
                        408,
                        weight.toDoubleOrNull() ?: 24.0,
                        "RCG-4A21",
                        pickup,
                        delivery,
                        2,
                        freight.toDoubleOrNull() ?: 7900.0,
                        50,
                        "50% coleta + 50% PIX na descarga",
                        true,
                        toll.toDoubleOrNull() ?: 420.0,
                        unloading.toDoubleOrNull() ?: 320.0,
                        detention.toDoubleOrNull() ?: 95.0,
                        4.5,
                        "Oferta inicial publicada para negociação de carga, horários, valores e encargos."
                    )
                }
            ) {
                Text("Publicar Mesa")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
