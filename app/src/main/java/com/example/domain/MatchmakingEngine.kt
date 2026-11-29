package com.example.domain

import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class FreightMatch(
    val truck: TruckEntity,
    val load: CargoLoadEntity,
    val distanceToPickupKm: Int,
    val freeSpaceTons: Double,
    val remainingAfterLoadTons: Double,
    val matchScore: Int,
    val isEmptyTruck: Boolean,
    val reasonSummary: String
)

object GeoHubs {
    private val cityCoordinates = mapOf(
        "curitiba" to (-25.4284 to -49.2733),
        "são paulo" to (-23.5505 to -46.6333),
        "sao paulo" to (-23.5505 to -46.6333),
        "são bernardo" to (-23.6914 to -46.5646),
        "santos" to (-23.9608 to -46.3336),
        "campinas" to (-22.9099 to -47.0626),
        "ribeirão preto" to (-21.1775 to -47.8103),
        "ribeirao preto" to (-21.1775 to -47.8103),
        "rio de janeiro" to (-22.9068 to -43.1729),
        "belo horizonte" to (-19.9167 to -43.9345),
        "uberlândia" to (-18.9186 to -48.2772),
        "uberlandia" to (-18.9186 to -48.2772),
        "goiânia" to (-16.6869 to -49.2648),
        "goiania" to (-16.6869 to -49.2648),
        "cuiabá" to (-15.6014 to -56.0979),
        "cuiaba" to (-15.6014 to -56.0979),
        "joinville" to (-26.3045 to -48.8487),
        "florianópolis" to (-27.5954 to -48.5480),
        "porto alegre" to (-30.0346 to -51.2177),
        "londrina" to (-23.3045 to -51.1696),
        "salvador" to (-12.9714 to -38.5014)
    )

    fun resolveCoordinates(cityLabel: String): Pair<Double, Double> {
        val normalized = cityLabel.lowercase()
        val match = cityCoordinates.entries.firstOrNull { (key, _) -> normalized.contains(key) }
        return match?.value ?: (-23.5505 to -46.6333)
    }

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }
}

object MatchmakingEngine {

    /**
     * Real-time matchmaking algorithm evaluating proximity (Haversine km),
     * free cargo space in the truck bed (capacityTons - usedCapacityTons),
     * empty-truck priority, load fill efficiency, and corridor alignment.
     */
    fun findMatchesForLoad(
        load: CargoLoadEntity,
        trucks: List<TruckEntity>,
        maxProximityKm: Double = 320.0
    ): List<FreightMatch> {
        if (load.status != CargoStatus.OPEN.name) return emptyList()

        return trucks.mapNotNull { truck ->
            evaluatePair(truck, load, maxProximityKm)
        }.sortedWith(
            compareByDescending<FreightMatch> { it.matchScore }
                .thenBy { it.distanceToPickupKm }
        )
    }

    fun findAllRealTimeMatches(
        trucks: List<TruckEntity>,
        loads: List<CargoLoadEntity>,
        maxProximityKm: Double = 320.0
    ): List<FreightMatch> {
        val openLoads = loads.filter { it.status == CargoStatus.OPEN.name }
        val allPairs = mutableListOf<FreightMatch>()
        for (load in openLoads) {
            for (truck in trucks) {
                evaluatePair(truck, load, maxProximityKm)?.let { allPairs.add(it) }
            }
        }
        return allPairs.sortedWith(
            compareByDescending<FreightMatch> { it.matchScore }
                .thenBy { it.distanceToPickupKm }
        )
    }

    private fun evaluatePair(
        truck: TruckEntity,
        load: CargoLoadEntity,
        maxProximityKm: Double
    ): FreightMatch? {
        if (truck.status == TruckStatus.MAINTENANCE.name) return null

        val freeSpace = truck.freeSpaceTons
        if (freeSpace + 0.01 < load.weightTons) return null

        val distanceKm = GeoHubs.haversineKm(
            truck.lat,
            truck.lng,
            load.originLat,
            load.originLng
        )
        if (distanceKm > maxProximityKm) return null

        // 1. Proximity score (up to 40 pts)
        val proximityRatio = (1.0 - (distanceKm / maxProximityKm)).coerceIn(0.0, 1.0)
        val proximityPts = proximityRatio * 40.0

        // 2. Empty-truck priority (30 pts if completely empty, scaled if partially free)
        val isEmpty = truck.status == TruckStatus.AVAILABLE_EMPTY.name || truck.usedCapacityTons <= 0.1
        val emptyPriorityPts = if (isEmpty) {
            30.0
        } else {
            18.0 * (freeSpace / truck.capacityTons.coerceAtLeast(1.0)).coerceIn(0.2, 1.0)
        }

        // 3. Space utilization efficiency (up to 20 pts)
        val fillRatio = (load.weightTons / freeSpace.coerceAtLeast(0.1)).coerceIn(0.0, 1.0)
        val efficiencyPts = fillRatio * 20.0

        // 4. Corridor alignment bonus (up to 10 pts)
        val destMatches = truck.destinationCity.contains(
            load.destinationCity.substringBefore(" -"),
            ignoreCase = true
        )
        val originMatches = truck.currentCity.contains(
            load.originCity.substringBefore(" -"),
            ignoreCase = true
        )
        val corridorPts = when {
            originMatches && destMatches -> 10.0
            originMatches || destMatches -> 7.0
            else -> 3.0
        }

        val totalScore = (proximityPts + emptyPriorityPts + efficiencyPts + corridorPts)
            .roundToInt()
            .coerceIn(1, 99)

        val distInt = distanceKm.roundToInt()
        val remainingTons = ((freeSpace - load.weightTons).coerceAtLeast(0.0) * 10.0).roundToInt() / 10.0
        val reason = if (isEmpty) {
            "Carroceria vazia a $distInt km da coleta • ${"%.1f".format(freeSpace)}t livres"
        } else {
            "Espaço livre em rota (${"%.1f".format(freeSpace)}t) a $distInt km da coleta"
        }

        return FreightMatch(
            truck = truck,
            load = load,
            distanceToPickupKm = distInt,
            freeSpaceTons = freeSpace,
            remainingAfterLoadTons = remainingTons,
            matchScore = totalScore,
            isEmptyTruck = isEmpty,
            reasonSummary = reason
        )
    }
}
