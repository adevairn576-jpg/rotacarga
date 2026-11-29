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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import com.example.data.model.LeadStage
import com.example.data.model.LeadTargetType
import com.example.data.model.SalesLeadEntity
import com.example.data.repository.SalesPitchResult
import com.example.ui.components.AiSimulationBanner
import com.example.ui.components.FleetKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute
import com.example.ui.viewmodel.AiTaskState

private enum class LeadFilter(val labelPt: String) {
    ALL("Todos"),
    COMPANY("Empresas"),
    DRIVER("Motoristas")
}

@Composable
fun SalesProspectionScreen(
    leads: List<SalesLeadEntity>,
    aiSimulationNotice: String,
    isCloudAiEnabled: Boolean,
    isAutoProspecting: Boolean,
    salesPitchState: AiTaskState<SalesPitchResult>,
    onAutoProspect: () -> Unit,
    onGeneratePitch: (SalesLeadEntity) -> Unit,
    onClearPitch: () -> Unit,
    onAdvanceLead: (SalesLeadEntity, String?) -> Unit,
    onAddLead: (
        targetType: LeadTargetType,
        companyName: String,
        sector: String,
        contactName: String,
        fleetOrTruckInfo: String,
        corridor: String,
        estimatedMonthlyBrl: Double
    ) -> Unit
) {
    var showNewLeadDialog by remember { mutableStateOf(false) }
    var activeLeadForPitch by remember { mutableStateOf<SalesLeadEntity?>(null) }
    var selectedFilter by remember { mutableStateOf(LeadFilter.ALL) }

    val filteredLeads = remember(leads, selectedFilter) {
        when (selectedFilter) {
            LeadFilter.ALL -> leads
            LeadFilter.COMPANY -> leads.filter { it.targetType != LeadTargetType.DRIVER.name }
            LeadFilter.DRIVER -> leads.filter { it.targetType == LeadTargetType.DRIVER.name }
        }
    }

    val totalPipeline = leads
        .filter { it.stage != LeadStage.CLOSED_WON.name }
        .sumOf { it.estimatedMonthlyBrl }
    val closedMonthly = leads
        .filter { it.stage == LeadStage.CLOSED_WON.name }
        .sumOf { it.estimatedMonthlyBrl }
    val companiesCount = leads.count { it.targetType != LeadTargetType.DRIVER.name }
    val driversCount = leads.count { it.targetType == LeadTargetType.DRIVER.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            AiSimulationBanner(
                noticeText = aiSimulationNotice,
                isCloudAiEnabled = isCloudAiEnabled
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FleetKpiCard(
                    label = "FUNIL ATIVO",
                    value = formatBrl(totalPipeline),
                    subtitle = "$companiesCount empresas • $driversCount motoristas",
                    accentColor = CyanAi,
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    modifier = Modifier.weight(1f)
                )
                FleetKpiCard(
                    label = "CONTRATOS FECHADOS",
                    value = formatBrl(closedMonthly),
                    subtitle = "Receita mensal recorrente",
                    accentColor = EmeraldRoute,
                    icon = Icons.Filled.AttachMoney,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Auto-Prospect Companies + Drivers via Gemini AI
        item {
            Button(
                onClick = onAutoProspect,
                enabled = !isAutoProspecting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("auto_prospect_mixed_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isAutoProspecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Prospectando Empresas e Motoristas...")
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Prospectar Empresas e Motoristas (IA)")
                }
            }
        }

        // Generated AI Sales Pitch Preview Card
        when (salesPitchState) {
            is AiTaskState.Loading -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Gerando abordagem comercial personalizada...")
                        }
                    }
                }
            }
            is AiTaskState.Success -> {
                item {
                    val pitch = salesPitchState.data
                    val targetLabel = if (pitch.targetType == LeadTargetType.DRIVER.name) "Motorista" else "Empresa"
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Proposta IA ($targetLabel) • ${pitch.companyName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(text = "Conversão ~${pitch.estimatedConversionPct}%", color = EmeraldRoute)
                            }
                            Text(
                                text = pitch.subjectLine,
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanAi
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = pitch.pitchBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        activeLeadForPitch?.let { lead ->
                                            onAdvanceLead(lead, "Proposta IA enviada: ${pitch.subjectLine}")
                                        }
                                        onClearPitch()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("send_pitch_advance_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Enviar & Avançar")
                                }
                                TextButton(onClick = onClearPitch) {
                                    Text("Fechar")
                                }
                            }
                        }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    Text(
                        text = salesPitchState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            else -> Unit
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Prospecção Comercial (${filteredLeads.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FilledTonalButton(
                        onClick = { showNewLeadDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_lead_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Novo Lead")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LeadFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.labelPt) },
                            modifier = Modifier.testTag("filter_lead_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        items(filteredLeads, key = { it.id.ifBlank { it.companyName + it.contactName } }) { lead ->
            val stage = LeadStage.entries.firstOrNull { it.name == lead.stage } ?: LeadStage.PROSPECTING
            val isDriver = lead.targetType == LeadTargetType.DRIVER.name
            val stageColor = when (stage) {
                LeadStage.PROSPECTING -> AmberCargo
                LeadStage.PITCH_SENT -> CyanAi
                LeadStage.NEGOTIATION -> MaterialTheme.colorScheme.primary
                LeadStage.CLOSED_WON -> EmeraldRoute
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, stageColor.copy(alpha = 0.42f)),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isDriver) Icons.Filled.LocalShipping else Icons.Filled.BusinessCenter,
                                contentDescription = null,
                                tint = if (isDriver) AmberCargo else CyanAi,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(text = lead.companyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${if (isDriver) "Motorista" else "Empresa"} • ${lead.sector} • ${lead.contactName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(text = stage.labelPt, color = stageColor)
                    }

                    if (lead.fleetOrTruckInfo.isNotBlank()) {
                        Text(
                            text = lead.fleetOrTruckInfo,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDriver) AmberCargo else CyanAi
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Corredor: ${lead.corridor}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${formatBrl(lead.estimatedMonthlyBrl)}/mês",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldRoute
                        )
                    }

                    Text(
                        text = lead.lastPitchSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                activeLeadForPitch = lead
                                onGeneratePitch(lead)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("generate_pitch_${lead.id}")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Abordagem IA", maxLines = 1)
                        }
                        if (stage != LeadStage.CLOSED_WON) {
                            OutlinedButton(
                                onClick = { onAdvanceLead(lead, null) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("advance_lead_${lead.id}")
                            ) {
                                Text("Avançar Etapa", maxLines = 1)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewLeadDialog) {
        NewLeadDialog(
            onDismiss = { showNewLeadDialog = false },
            onSave = { targetType, company, sector, contact, info, corridor, monthly ->
                onAddLead(targetType, company, sector, contact, info, corridor, monthly)
                showNewLeadDialog = false
            }
        )
    }
}

@Composable
private fun NewLeadDialog(
    onDismiss: () -> Unit,
    onSave: (LeadTargetType, String, String, String, String, String, Double) -> Unit
) {
    var targetType by remember { mutableStateOf(LeadTargetType.COMPANY) }
    var company by remember { mutableStateOf("") }
    var sector by remember { mutableStateOf("Agronegócio") }
    var contact by remember { mutableStateOf("") }
    var fleetInfo by remember { mutableStateOf("") }
    var corridor by remember { mutableStateOf("SP ↔ PR") }
    var monthly by remember { mutableStateOf("35000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Prospect (Empresa ou Motorista)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LeadTargetType.entries.forEachIndexed { idx, type ->
                        SegmentedButton(
                            selected = targetType == type,
                            onClick = { targetType = type },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = LeadTargetType.entries.size)
                        ) {
                            Text(type.badgePt)
                        }
                    }
                }
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text(if (targetType == LeadTargetType.DRIVER) "Nome do motorista / autônomo" else "Empresa") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = sector,
                    onValueChange = { sector = it },
                    label = { Text(if (targetType == LeadTargetType.DRIVER) "Tipo de operação" else "Setor") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text(if (targetType == LeadTargetType.DRIVER) "Telefone / Apelido" else "Responsável") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = fleetInfo,
                    onValueChange = { fleetInfo = it },
                    label = { Text(if (targetType == LeadTargetType.DRIVER) "Caminhão e capacidade" else "Demanda mensal de cargas") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = corridor,
                    onValueChange = { corridor = it },
                    label = { Text("Corredor de frete") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = monthly,
                    onValueChange = { monthly = it },
                    label = { Text("Potencial mensal (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val defaultName = if (targetType == LeadTargetType.DRIVER) "Motorista Autônomo" else "Indústria Nova Rota"
                    val defaultInfo = if (targetType == LeadTargetType.DRIVER) "Carreta 30t • ANTT" else "12 cargas/mês"
                    onSave(
                        targetType,
                        company.ifBlank { defaultName },
                        sector.ifBlank { "Logística" },
                        contact.ifBlank { "Contato Comercial" },
                        fleetInfo.ifBlank { defaultInfo },
                        corridor.ifBlank { "Brasil" },
                        monthly.toDoubleOrNull() ?: 25000.0
                    )
                }
            ) {
                Text("Adicionar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
