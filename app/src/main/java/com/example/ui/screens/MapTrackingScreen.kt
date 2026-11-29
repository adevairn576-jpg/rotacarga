package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.ui.components.FleetKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBrl
import com.example.ui.components.formatKm
import com.example.ui.theme.AmberCargo
import com.example.ui.theme.CyanAi
import com.example.ui.theme.EmeraldRoute
import com.example.ui.theme.SlateMutedDark
import kotlin.math.hypot
import kotlin.math.sin

private data class CorridorHub(
    val name: String,
    val lat: Double,
    val lng: Double
)

private val brazilHubs = listOf(
    CorridorHub("Cuiabá", -15.60, -56.09),
    CorridorHub("Goiânia", -16.68, -49.26),
    CorridorHub("Belo Horizonte", -19.91, -43.93),
    CorridorHub("Ribeirão Preto", -21.17, -47.81),
    CorridorHub("Campinas", -22.90, -47.06),
    CorridorHub("Rio de Janeiro", -22.90, -43.17),
    CorridorHub("São Paulo", -23.55, -46.63),
    CorridorHub("Curitiba", -25.42, -49.27),
    CorridorHub("Joinville", -26.30, -48.84),
    CorridorHub("Porto Alegre", -30.03, -51.21)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTrackingScreen(
    trucks: List<TruckEntity>,
    openLoads: List<CargoLoadEntity>,
    telemetryTick: Long,
    onOptimizeTruckRoute: (TruckEntity) -> Unit,
    onAssignLoadToTruck: (TruckEntity, CargoLoadEntity) -> Unit,
    onCompleteTrip: (TruckEntity) -> Unit,
    onUpdateTruckGps: (TruckEntity, Double, Double) -> Unit,
    onNavigateToCargoAi: () -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf<TruckStatus?>(null) }
    var selectedTruck by remember { mutableStateOf<TruckEntity?>(null) }
    var gpsStatusMessage by remember { mutableStateOf<String?>(null) }

    val filteredTrucks = remember(trucks, selectedFilter) {
        if (selectedFilter == null) trucks else trucks.filter { it.status == selectedFilter?.name }
    }

    val emptyCount = trucks.count { it.status == TruckStatus.AVAILABLE_EMPTY.name }
    val activeCount = trucks.count { it.status == TruckStatus.IN_TRANSIT.name }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            val loc = readLastKnownLocation(context)
            val target = selectedTruck ?: trucks.firstOrNull()
            if (loc != null && target != null) {
                onUpdateTruckGps(target, loc.first, loc.second)
                gpsStatusMessage = "GPS real capturado (${"%.3f".format(loc.first)}, ${"%.3f".format(loc.second)})"
            } else {
                gpsStatusMessage = "Permissão concedida! Aguardando fixação de satélite do dispositivo."
            }
        } else {
            gpsStatusMessage = "Permissão de localização negada. Exibindo telemetria da frota."
        }
    }

    var mapZoom by remember { mutableFloatStateOf(1f) }
    var mapOffset by remember { mutableStateOf(Offset.Zero) }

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
                    label = "SEM CARGA",
                    value = "$emptyCount caminhões",
                    subtitle = if (emptyCount > 0) "Prontos p/ retorno IA" else "100% produtivos",
                    accentColor = if (emptyCount > 0) AmberCargo else EmeraldRoute,
                    icon = Icons.Filled.Warning,
                    modifier = Modifier.weight(1f)
                )
                FleetKpiCard(
                    label = "EM ROTA ATIVA",
                    value = "$activeCount em trânsito",
                    subtitle = "${trucks.size} veículos monitorados",
                    accentColor = CyanAi,
                    icon = Icons.Filled.LocalShipping,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("Todos (${trucks.size})") },
                    modifier = Modifier.testTag("filter_all_trucks")
                )
                FilterChip(
                    selected = selectedFilter == TruckStatus.AVAILABLE_EMPTY,
                    onClick = { selectedFilter = TruckStatus.AVAILABLE_EMPTY },
                    label = { Text("Sem Carga ($emptyCount)") },
                    modifier = Modifier.testTag("filter_empty_trucks")
                )
                FilterChip(
                    selected = selectedFilter == TruckStatus.IN_TRANSIT,
                    onClick = { selectedFilter = TruckStatus.IN_TRANSIT },
                    label = { Text("Em Trânsito ($activeCount)") },
                    modifier = Modifier.testTag("filter_transit_trucks")
                )
                FilterChip(
                    selected = selectedFilter == TruckStatus.LOADING,
                    onClick = { selectedFilter = TruckStatus.LOADING },
                    label = { Text("Carregando") },
                    modifier = Modifier.testTag("filter_loading_trucks")
                )
            }
        }

        // Interactive Tactical Map Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1322)),
                border = BorderStroke(1.dp, CyanAi.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mapa Interativo da Frota (Tempo Real)",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "Arraste, faça pinça para zoom ou toque em um caminhão",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMutedDark
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val hasCoarse = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCoarse) {
                                        val loc = readLastKnownLocation(context)
                                        val target = selectedTruck ?: trucks.firstOrNull()
                                        if (loc != null && target != null) {
                                            onUpdateTruckGps(target, loc.first, loc.second)
                                            gpsStatusMessage = "GPS real atualizado para ${target.plate}"
                                        } else {
                                            gpsStatusMessage = "Sensor GPS ativo; aguardando sinal de posição."
                                        }
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("gps_checkin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MyLocation,
                                    contentDescription = "Capturar GPS real do aparelho",
                                    tint = CyanAi
                                )
                            }
                            IconButton(
                                onClick = {
                                    mapZoom = 1f
                                    mapOffset = Offset.Zero
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_map_zoom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ZoomOutMap,
                                    contentDescription = "Resetar zoom do mapa",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    FleetVectorMapCanvas(
                        trucks = filteredTrucks,
                        telemetryTick = telemetryTick,
                        zoom = mapZoom,
                        offset = mapOffset,
                        onTransform = { zoomDelta, panDelta ->
                            mapZoom = (mapZoom * zoomDelta).coerceIn(0.85f, 3.0f)
                            mapOffset = Offset(
                                x = (mapOffset.x + panDelta.x).coerceIn(-380f, 380f),
                                y = (mapOffset.y + panDelta.y).coerceIn(-320f, 320f)
                            )
                        },
                        onTruckSelected = { truck -> selectedTruck = truck },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                            .testTag("interactive_fleet_map")
                    )

                    if (!gpsStatusMessage.isNullOrBlank()) {
                        Text(
                            text = gpsStatusMessage!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldRoute,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    // Legend row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LegendDot(color = AmberCargo, label = "Sem Carga")
                        LegendDot(color = EmeraldRoute, label = "Em Trânsito (IA)")
                        LegendDot(color = CyanAi, label = "Carregando")
                    }
                }
            }
        }

        // Live Fleet Vehicle Cards
        item {
            Text(
                text = "Veículos Monitorados (${filteredTrucks.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(filteredTrucks, key = { it.id }) { truck ->
            val statusEnum = TruckStatus.entries.firstOrNull { it.name == truck.status } ?: TruckStatus.AVAILABLE_EMPTY
            val statusColor = when (statusEnum) {
                TruckStatus.AVAILABLE_EMPTY -> AmberCargo
                TruckStatus.IN_TRANSIT -> EmeraldRoute
                TruckStatus.LOADING -> CyanAi
                TruckStatus.MAINTENANCE -> MaterialTheme.colorScheme.error
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedTruck = truck }
                    .testTag("truck_card_${truck.plate}"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(18.dp)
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
                        Column {
                            Text(
                                text = "${truck.plate} • ${truck.model}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Motorista: ${truck.driverName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(text = statusEnum.labelPt, color = statusColor)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${truck.currentCity} → ${truck.destinationCity}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${truck.speedKmh} km/h • Diesel ${truck.fuelLevelPct}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = "Espaço livre na carroceria: ${"%.1f".format(truck.freeSpaceTons)} t de ${"%.0f".format(truck.capacityTons)} t (${truck.occupancyPct}% ocupado)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (truck.freeSpaceTons >= 10.0) EmeraldRoute else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Bottom Sheet for Selected Truck Telemetry & Quick Dispatch
    val activeTruck = selectedTruck
    if (activeTruck != null) {
        ModalBottomSheet(onDismissRequest = { selectedTruck = null }) {
            val statusEnum = TruckStatus.entries.firstOrNull { it.name == activeTruck.status } ?: TruckStatus.AVAILABLE_EMPTY
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = activeTruck.plate,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${activeTruck.model} • ${activeTruck.driverName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = statusEnum.labelPt,
                        color = if (statusEnum == TruckStatus.AVAILABLE_EMPTY) AmberCargo else EmeraldRoute
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FleetKpiCard(
                        label = "VELOCIDADE",
                        value = "${activeTruck.speedKmh} km/h",
                        subtitle = "${activeTruck.fuelEfficiencyKmL} km/L",
                        accentColor = CyanAi,
                        icon = Icons.Filled.Speed,
                        modifier = Modifier.weight(1f)
                    )
                    FleetKpiCard(
                        label = "COMBUSTÍVEL",
                        value = "${activeTruck.fuelLevelPct}%",
                        subtitle = formatKm(activeTruck.odometerKm),
                        accentColor = EmeraldRoute,
                        icon = Icons.Filled.LocalGasStation,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Localização: ${activeTruck.currentCity} (${"%.4f".format(activeTruck.lat)}, ${"%.4f".format(activeTruck.lng)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (statusEnum == TruckStatus.AVAILABLE_EMPTY && openLoads.isNotEmpty()) {
                    val bestLoad = openLoads.first()
                    Surface(
                        color = AmberCargo.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberCargo.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Carga Recomendada para Eliminar Retorno Vazio",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberCargo
                            )
                            Text(
                                text = "${bestLoad.title} (${bestLoad.originCity} → ${bestLoad.destinationCity})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${formatBrl(bestLoad.freightValueBrl)} • ${formatKm(bestLoad.distanceKm)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldRoute
                            )
                            Button(
                                onClick = {
                                    onAssignLoadToTruck(activeTruck, bestLoad)
                                    selectedTruck = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheet_assign_load_button")
                            ) {
                                Text("Alocar Carga Agora")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            onOptimizeTruckRoute(activeTruck)
                            selectedTruck = null
                            onNavigateToCargoAi()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("sheet_optimize_route_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Otimizar IA", maxLines = 1)
                    }
                    if (statusEnum != TruckStatus.AVAILABLE_EMPTY) {
                        OutlinedButton(
                            onClick = {
                                onCompleteTrip(activeTruck)
                                selectedTruck = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("sheet_complete_trip_button"),
                            colors = ButtonDefaults.outlinedButtonColors()
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Concluir Rota", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FleetVectorMapCanvas(
    trucks: List<TruckEntity>,
    telemetryTick: Long,
    zoom: Float,
    offset: Offset,
    onTransform: (zoomDelta: Float, panDelta: Offset) -> Unit,
    onTruckSelected: (TruckEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 10f,
        targetValue = 26f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    // Lat/Lng bounds covering primary Brazilian corridors (-14..-31 lat, -57..-42 lng)
    fun projectPoint(lat: Double, lng: Double, width: Float, height: Float): Offset {
        val normX = ((lng - (-57.5)) / ((-41.5) - (-57.5))).toFloat().coerceIn(0.06f, 0.94f)
        val normY = ((lat - (-14.5)) / ((-31.0) - (-14.5))).toFloat().coerceIn(0.08f, 0.92f)
        val baseX = normX * width
        val baseY = normY * height
        val centerX = width / 2f
        val centerY = height / 2f
        return Offset(
            x = centerX + (baseX - centerX) * zoom + offset.x,
            y = centerY + (baseY - centerY) * zoom + offset.y
        )
    }

    var latestSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF070E1B))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    onTransform(zoomChange, pan)
                }
            }
            .pointerInput(trucks, zoom, offset) {
                detectTapGestures { tapOffset ->
                    if (latestSize.width <= 0f) return@detectTapGestures
                    val hit = trucks.minByOrNull { truck ->
                        val p = projectPoint(truck.lat, truck.lng, latestSize.width, latestSize.height)
                        hypot((p.x - tapOffset.x).toDouble(), (p.y - tapOffset.y).toDouble())
                    }
                    if (hit != null) {
                        val p = projectPoint(hit.lat, hit.lng, latestSize.width, latestSize.height)
                        val dist = hypot((p.x - tapOffset.x).toDouble(), (p.y - tapOffset.y).toDouble())
                        if (dist <= 65.0) {
                            onTruckSelected(hit)
                        }
                    }
                }
            }
    ) {
        latestSize = size
        val gridColor = Color(0xFF16243B)
        val step = 42.dp.toPx()
        var gx = 0f
        while (gx < size.width) {
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
            gx += step
        }
        var gy = 0f
        while (gy < size.height) {
            drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            gy += step
        }

        // Draw Highway Corridors connecting hubs
        val corridorPairs = listOf(
            "Cuiabá" to "Goiânia",
            "Goiânia" to "Ribeirão Preto",
            "Belo Horizonte" to "Campinas",
            "Belo Horizonte" to "Rio de Janeiro",
            "Ribeirão Preto" to "Campinas",
            "Campinas" to "São Paulo",
            "São Paulo" to "Rio de Janeiro",
            "São Paulo" to "Curitiba",
            "Curitiba" to "Joinville",
            "Joinville" to "Porto Alegre"
        )
        val hubMap = brazilHubs.associateBy { it.name }
        val highwayPath = Path()
        corridorPairs.forEach { (fromName, toName) ->
            val a = hubMap[fromName]
            val b = hubMap[toName]
            if (a != null && b != null) {
                val p1 = projectPoint(a.lat, a.lng, size.width, size.height)
                val p2 = projectPoint(b.lat, b.lng, size.width, size.height)
                highwayPath.moveTo(p1.x, p1.y)
                highwayPath.lineTo(p2.x, p2.y)
            }
        }
        drawPath(
            path = highwayPath,
            color = CyanAi.copy(alpha = 0.28f),
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), phase = (telemetryTick * 6f) % 24f)
            )
        )

        // Draw city hub dots and labels
        brazilHubs.forEach { hub ->
            val pt = projectPoint(hub.lat, hub.lng, size.width, size.height)
            drawCircle(color = Color(0xFF475569), radius = 3.5.dp.toPx(), center = pt)
            val measured = textMeasurer.measure(
                text = hub.name,
                style = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(pt.x + 6.dp.toPx(), pt.y - 6.dp.toPx())
            )
        }

        // Draw live trucks with subtle simulated movement for IN_TRANSIT vehicles
        trucks.forEachIndexed { idx, truck ->
            val isMoving = truck.status == TruckStatus.IN_TRANSIT.name
            val latDelta = if (isMoving) sin((telemetryTick + idx) * 0.7) * 0.18 else 0.0
            val lngDelta = if (isMoving) sin((telemetryTick + idx) * 0.5) * 0.18 else 0.0
            val pt = projectPoint(truck.lat + latDelta, truck.lng + lngDelta, size.width, size.height)

            val pinColor = when (truck.status) {
                TruckStatus.AVAILABLE_EMPTY.name -> AmberCargo
                TruckStatus.IN_TRANSIT.name -> EmeraldRoute
                TruckStatus.LOADING.name -> CyanAi
                else -> Color(0xFFEF4444)
            }

            if (truck.status == TruckStatus.AVAILABLE_EMPTY.name || isMoving) {
                drawCircle(
                    color = pinColor.copy(alpha = pulseAlpha),
                    radius = pulseRadius.dp.toPx(),
                    center = pt
                )
            }
            drawCircle(color = Color(0xFF0B1220), radius = 10.dp.toPx(), center = pt)
            drawCircle(color = pinColor, radius = 7.dp.toPx(), center = pt)

            val label = textMeasurer.measure(
                text = truck.plate,
                style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            )
            drawText(
                textLayoutResult = label,
                topLeft = Offset(pt.x - label.size.width / 2f, pt.y + 11.dp.toPx())
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateMutedDark)
    }
}

@SuppressLint("MissingPermission")
private fun readLastKnownLocation(context: Context): Pair<Double, Double>? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null

    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    for (provider in providers) {
        val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        if (loc != null) {
            return loc.latitude to loc.longitude
        }
    }
    return null
}
