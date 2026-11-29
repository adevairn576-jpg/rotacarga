package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RouteHistoryEntity
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.ui.components.FleetKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.components.formatDateDay
import com.example.ui.components.formatKm
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute

@Composable
fun ReportsHistoryScreen(
    trucks: List<TruckEntity>,
    history: List<RouteHistoryEntity>
) {
    var searchQuery by remember { mutableStateOf("") }
    var onlyAiOptimized by remember { mutableStateOf(false) }

    val totalRevenue = history.sumOf { it.revenueBrl }
    val totalFuelSavedBrl = history.sumOf { it.fuelCostSavedBrl }
    val totalFuelSavedLiters = history.sumOf { it.fuelSavedLiters }
    val totalKm = history.sumOf { it.distanceKm }

    val loadedTrucks = trucks.count { it.status != TruckStatus.AVAILABLE_EMPTY.name }
    val emptyTrucks = trucks.count { it.status == TruckStatus.AVAILABLE_EMPTY.name }
    val utilizationPct = if (trucks.isEmpty()) 0 else (loadedTrucks * 100 / trucks.size)

    val filteredHistory = remember(history, searchQuery, onlyAiOptimized) {
        history.filter { item ->
            val matchesAi = !onlyAiOptimized || item.optimizedByAi
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.truckPlate.lowercase().contains(q) ||
                item.driverName.lowercase().contains(q) ||
                item.originCity.lowercase().contains(q) ||
                item.destinationCity.lowercase().contains(q)
            matchesAi && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Financial & Fuel KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FleetKpiCard(
                    label = "RECEITA ROTAS",
                    value = formatBrl(totalRevenue),
                    subtitle = "${history.size} viagens • ${formatKm(totalKm)}",
                    accentColor = EmeraldRoute,
                    icon = Icons.Filled.Payments,
                    modifier = Modifier.weight(1f)
                )
                FleetKpiCard(
                    label = "DIESEL ECONOMIZADO",
                    value = formatBrl(totalFuelSavedBrl),
                    subtitle = "${"%.1f".format(totalFuelSavedLiters)} L poupados c/ IA",
                    accentColor = CyanAi,
                    icon = Icons.Filled.LocalGasStation,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Chart 1: Fleet Occupancy Donut + Breakdown
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier.size(108.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 14.dp.toPx()
                            val emptySweep = if (trucks.isEmpty()) 0f else (emptyTrucks.toFloat() / trucks.size) * 360f
                            val loadedSweep = 360f - emptySweep
                            drawArc(
                                color = AmberCargo.copy(alpha = 0.25f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = EmeraldRoute,
                                startAngle = -90f,
                                sweepAngle = loadedSweep,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            if (emptySweep > 0f) {
                                drawArc(
                                    color = AmberCargo,
                                    startAngle = -90f + loadedSweep,
                                    sweepAngle = emptySweep,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$utilizationPct%",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Ocupação",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Relatório de Ociosidade da Frota",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(EmeraldRoute))
                            Text(
                                text = "$loadedTrucks veículo(s) carregado(s) ou em rota",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(AmberCargo))
                            Text(
                                text = "$emptyTrucks veículo(s) sem carga (retorno)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Chart 2: Diesel Savings per Trip Bar Chart
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Economia de Combustível por Viagem (Litros)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val chartItems = history.take(6).reversed()
                    val maxLiters = (chartItems.maxOfOrNull { it.fuelSavedLiters } ?: 10.0).coerceAtLeast(10.0)
                    if (chartItems.isEmpty()) {
                        Text(
                            text = "Conclua viagens para visualizar o comparativo de economia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        ) {
                            val count = chartItems.size
                            val slotWidth = size.width / count
                            val barWidth = (slotWidth * 0.48f).coerceAtMost(38.dp.toPx())
                            chartItems.forEachIndexed { idx, entry ->
                                val ratio = (entry.fuelSavedLiters / maxLiters).toFloat().coerceIn(0.08f, 1f)
                                val barHeight = size.height * 0.85f * ratio
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val y = size.height - barHeight
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            if (entry.optimizedByAi) CyanAi else AmberCargo,
                                            if (entry.optimizedByAi) EmeraldRoute else AmberCargo.copy(alpha = 0.5f)
                                        )
                                    ),
                                    topLeft = Offset(x, y),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            chartItems.forEach { entry ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${"%.0f".format(entry.fuelSavedLiters)}L",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (entry.optimizedByAi) EmeraldRoute else AmberCargo
                                    )
                                    Text(
                                        text = entry.truckPlate.take(3),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Complete Route History Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Histórico Completo de Rotas (${filteredHistory.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar por placa, motorista ou cidade") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !onlyAiOptimized,
                        onClick = { onlyAiOptimized = false },
                        label = { Text("Todas as Rotas") }
                    )
                    FilterChip(
                        selected = onlyAiOptimized,
                        onClick = { onlyAiOptimized = true },
                        label = { Text("Otimizadas IA") },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }

        items(filteredHistory, key = { it.id }) { route ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (route.optimizedByAi) EmeraldRoute.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Route, contentDescription = null, tint = CyanAi, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${route.originCity} → ${route.destinationCity}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (route.optimizedByAi) {
                            StatusPill(text = "IA -${"%.1f".format(route.fuelSavedLiters)}L", color = EmeraldRoute)
                        }
                    }

                    Text(
                        text = "${route.truckPlate} • ${route.driverName} • ${formatDateDay(route.completedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = route.waypointsSummary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${formatKm(route.distanceKm)} • ${route.durationHours}h • ${route.fuelUsedLiters} L usados",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatBrl(route.revenueBrl),
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldRoute
                        )
                    }
                }
            }
        }
    }
}
