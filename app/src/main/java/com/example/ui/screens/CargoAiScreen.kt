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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.data.repository.AutonomousDispatchPlan
import com.example.data.repository.RouteOptimizationResult
import com.example.domain.FreightMatch
import com.example.ui.components.AiSimulationBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.components.formatKm
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute
import com.example.ui.viewmodel.AiTaskState

@Composable
fun CargoAiScreen(
    trucks: List<TruckEntity>,
    loads: List<CargoLoadEntity>,
    realTimeMatches: List<FreightMatch>,
    maxProximityKm: Float,
    autoNotifyNearbyDrivers: Boolean,
    aiSimulationNotice: String,
    isCloudAiEnabled: Boolean,
    routeOptState: AiTaskState<RouteOptimizationResult>,
    autonomousPlanState: AiTaskState<AutonomousDispatchPlan>,
    onSetMaxProximityKm: (Float) -> Unit,
    onToggleAutoNotifyDrivers: (Boolean) -> Unit,
    onNotifyNearbyDriversNow: () -> Unit,
    onOptimizeRoute: (TruckEntity) -> Unit,
    onApplyOptimization: (TruckEntity, RouteOptimizationResult) -> Unit,
    onRunAutonomousScan: () -> Unit,
    onAssignLoadToTruck: (TruckEntity, CargoLoadEntity) -> Unit,
    onPublishNewLoad: (
        title: String,
        clientCompany: String,
        originCity: String,
        destinationCity: String,
        distanceKm: Int,
        weightTons: Double,
        freightValueBrl: Double,
        cargoType: String
    ) -> Unit
) {
    val emptyTrucks = trucks.filter { it.status == TruckStatus.AVAILABLE_EMPTY.name }
    val openLoads = loads.filter { it.status == CargoStatus.OPEN.name }
    var selectedTruckId by remember(trucks) {
        mutableStateOf((emptyTrucks.firstOrNull() ?: trucks.firstOrNull())?.id)
    }
    val selectedTruck = trucks.firstOrNull { it.id == selectedTruckId } ?: trucks.firstOrNull()
    var showNewLoadDialog by remember { mutableStateOf(false) }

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

        // 0. Real-Time Matchmaking Radar (Proximity + Free Space)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, EmeraldRoute.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(20.dp)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null, tint = EmeraldRoute)
                            Column {
                                Text(
                                    text = "Matchmaking em Tempo Real",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Proximidade GPS + espaço livre na carroceria",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            text = "${realTimeMatches.size} matches",
                            color = if (realTimeMatches.isNotEmpty()) EmeraldRoute else AmberCargo
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Raio de proximidade: ${maxProximityKm.toInt()} km",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanAi
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Auto-notificar", style = MaterialTheme.typography.labelSmall)
                            Switch(
                                checked = autoNotifyNearbyDrivers,
                                onCheckedChange = onToggleAutoNotifyDrivers,
                                modifier = Modifier.testTag("auto_notify_drivers_switch")
                            )
                        }
                    }

                    Slider(
                        value = maxProximityKm,
                        onValueChange = onSetMaxProximityKm,
                        valueRange = 50f..600f,
                        steps = 10,
                        modifier = Modifier.testTag("proximity_radius_slider")
                    )

                    if (realTimeMatches.isEmpty()) {
                        Text(
                            text = "Nenhum veículo com espaço livre compatível dentro de ${maxProximityKm.toInt()} km. Aumente o raio ou publique uma nova carga.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        realTimeMatches.take(4).forEach { match ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    1.dp,
                                    if (match.isEmptyTruck) AmberCargo.copy(alpha = 0.55f) else CyanAi.copy(alpha = 0.45f)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${match.truck.plate} (${match.truck.driverName}) ↔ ${match.load.title}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusPill(
                                            text = "Score ${match.matchScore}%",
                                            color = EmeraldRoute
                                        )
                                    }
                                    Text(
                                        text = "${match.reasonSummary} • Frete: ${formatBrl(match.load.freightValueBrl)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    LinearProgressIndicator(
                                        progress = {
                                            ((match.truck.capacityTons - match.remainingAfterLoadTons) / match.truck.capacityTons.coerceAtLeast(1.0))
                                                .toFloat()
                                                .coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = EmeraldRoute
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Coleta: ${match.load.originCity} (${match.distanceToPickupKm} km) • Sobra: ${"%.1f".format(match.remainingAfterLoadTons)}t",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        FilledTonalButton(
                                            onClick = { onAssignLoadToTruck(match.truck, match.load) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("realtime_match_assign_${match.truck.plate}_${match.load.id}")
                                        ) {
                                            Text("Alocar")
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onNotifyNearbyDriversNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("notify_nearby_drivers_button")
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Notificar Motoristas Próximos Agora")
                        }
                    }
                }
            }
        }

        // 1. Autonomous Empty-Truck Resolver Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AmberCargo.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(20.dp)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Combate a Caminhões Sem Carga",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${emptyTrucks.size} veículo(s) ocioso(s) • ${openLoads.size} carga(s) aberta(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (emptyTrucks.isEmpty()) "0 Ociosos" else "${emptyTrucks.size} Vazios",
                            color = if (emptyTrucks.isEmpty()) EmeraldRoute else AmberCargo
                        )
                    }

                    Button(
                        onClick = onRunAutonomousScan,
                        enabled = autonomousPlanState !is AiTaskState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_autonomous_scan_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (autonomousPlanState is AiTaskState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Analisando Frota...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Despacho Autônomo IA (Zerar Retorno Vazio)")
                        }
                    }

                    when (autonomousPlanState) {
                        is AiTaskState.Success -> {
                            val plan = autonomousPlanState.data
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = plan.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (plan.matches.isNotEmpty()) {
                                        Text(
                                            text = "Potencial imediato: ${formatBrl(plan.totalPotentialRevenueBrl)} • Economia diesel: ${formatBrl(plan.totalDieselSavedBrl)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldRoute
                                        )
                                        plan.matches.forEach { match ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, EmeraldRoute.copy(alpha = 0.4f)),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "${match.truck.plate} → ${match.load.title}",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        StatusPill(text = "Match ${match.compatibilityScore}%", color = EmeraldRoute)
                                                    }
                                                    Text(
                                                        text = match.reason,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    FilledTonalButton(
                                                        onClick = { onAssignLoadToTruck(match.truck, match.load) },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .minimumInteractiveComponentSize()
                                                            .testTag("auto_assign_${match.truck.plate}")
                                                    ) {
                                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Confirmar Alocação (+${formatBrl(match.load.freightValueBrl)})")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        is AiTaskState.Error -> {
                            Text(
                                text = autonomousPlanState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 2. AI Fuel & Route Optimizer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Otimizador de Rotas & Diesel IA",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Selecione um veículo para calcular velocidade de cruzeiro, menor aclive e economia de diesel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        trucks.forEach { truck ->
                            FilterChip(
                                selected = selectedTruck?.id == truck.id,
                                onClick = { selectedTruckId = truck.id },
                                label = { Text("${truck.plate} (${truck.currentCity.substringBefore(" -")})") },
                                modifier = Modifier.testTag("opt_select_${truck.plate}")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { selectedTruck?.let(onOptimizeRoute) },
                        enabled = selectedTruck != null && routeOptState !is AiTaskState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("optimize_fuel_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (routeOptState is AiTaskState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Calculando Rota Ótima...")
                        } else {
                            Icon(Icons.Filled.Route, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Otimizar Rota e Combustível")
                        }
                    }

                    when (routeOptState) {
                        is AiTaskState.Success -> {
                            val opt = routeOptState.data
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = opt.recommendedCorridor,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Filled.LocalGasStation, contentDescription = null, tint = EmeraldRoute, modifier = Modifier.size(16.dp))
                                            Text("-${opt.estimatedFuelSavedLiters} L (${formatBrl(opt.estimatedCostSavedBrl)})", style = MaterialTheme.typography.labelMedium, color = EmeraldRoute)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Filled.Speed, contentDescription = null, tint = CyanAi, modifier = Modifier.size(16.dp))
                                            Text("${opt.cruisingSpeedKmh} km/h", style = MaterialTheme.typography.labelMedium, color = CyanAi)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Filled.Eco, contentDescription = null, tint = EmeraldRoute, modifier = Modifier.size(16.dp))
                                            Text("-${opt.co2ReducedKg} kg CO₂", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Text(
                                        text = "Parada sugerida: ${opt.strategicFuelStop}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = opt.actionSummary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    val matchingTruck = trucks.firstOrNull { it.plate == opt.truckPlate } ?: selectedTruck
                                    if (matchingTruck != null) {
                                        Button(
                                            onClick = { onApplyOptimization(matchingTruck, opt) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("apply_ai_optimization_button")
                                        ) {
                                            Text("Aplicar Otimização em ${matchingTruck.plate}")
                                        }
                                    }
                                }
                            }
                        }
                        is AiTaskState.Error -> {
                            Text(
                                text = routeOptState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 3. Available Cargo Marketplace Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Marketplace de Cargas (${loads.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                FilledTonalButton(
                    onClick = { showNewLoadDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_cargo_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Publicar Carga")
                }
            }
        }

        items(loads, key = { it.id }) { load ->
            val status = CargoStatus.entries.firstOrNull { it.name == load.status } ?: CargoStatus.OPEN
            val statusColor = when (status) {
                CargoStatus.OPEN -> AmberCargo
                CargoStatus.MATCHED -> CyanAi
                CargoStatus.IN_PROGRESS -> EmeraldRoute
                CargoStatus.DELIVERED -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)),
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
                            Text(text = load.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${load.clientCompany} • ${load.cargoType}",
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
                        Text(
                            text = "${load.originCity} → ${load.destinationCity}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "${formatKm(load.distanceKm)} • ${load.weightTons}t",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatBrl(load.freightValueBrl),
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldRoute,
                            fontWeight = FontWeight.Bold
                        )
                        if (status == CargoStatus.OPEN && emptyTrucks.isNotEmpty()) {
                            val targetTruck = emptyTrucks.first()
                            FilledTonalButton(
                                onClick = { onAssignLoadToTruck(targetTruck, load) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("assign_load_${load.id}")
                            ) {
                                Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enviar ${targetTruck.plate}")
                            }
                        } else if (!load.assignedTruckPlate.isNullOrBlank()) {
                            Text(
                                text = "Veículo: ${load.assignedTruckPlate}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanAi
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewLoadDialog) {
        NewCargoDialog(
            onDismiss = { showNewLoadDialog = false },
            onSave = { title, company, origin, dest, dist, weight, value, type ->
                onPublishNewLoad(title, company, origin, dest, dist, weight, value, type)
                showNewLoadDialog = false
            }
        )
    }
}

@Composable
private fun NewCargoDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Int, Double, Double, String) -> Unit
) {
    var title by remember { mutableStateOf("Carga Industrial Retorno") }
    var company by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("Curitiba - PR") }
    var dest by remember { mutableStateOf("São Paulo - SP") }
    var distance by remember { mutableStateOf("408") }
    var weight by remember { mutableStateOf("24.0") }
    var value by remember { mutableStateOf("7600") }
    var cargoType by remember { mutableStateOf("Paletes Secos") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publicar Nova Carga") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título do frete") }, singleLine = true)
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Empresa contratante") }, singleLine = true)
                OutlinedTextField(value = origin, onValueChange = { origin = it }, label = { Text("Origem") }, singleLine = true)
                OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Destino") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = distance,
                        onValueChange = { distance = it },
                        label = { Text("Km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Valor R$") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title.ifBlank { "Frete Direto" },
                        company.ifBlank { "Embarcador Parceiro" },
                        origin.ifBlank { "São Paulo - SP" },
                        dest.ifBlank { "Curitiba - PR" },
                        distance.toIntOrNull() ?: 400,
                        weight.toDoubleOrNull() ?: 22.0,
                        value.toDoubleOrNull() ?: 7200.0,
                        cargoType
                    )
                }
            ) {
                Text("Publicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
