package com.example.data.repository

import com.example.data.model.AccountRole
import com.example.data.model.CargoLoadEntity
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.LeadTargetType
import com.example.data.model.SalesLeadEntity
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class RouteOptimizationResult(
    val truckPlate: String,
    val recommendedCorridor: String,
    val cruisingSpeedKmh: Int,
    val estimatedFuelSavedLiters: Double,
    val estimatedCostSavedBrl: Double,
    val co2ReducedKg: Double,
    val strategicFuelStop: String,
    val actionSummary: String,
    val isSimulated: Boolean = true
)

data class SalesPitchResult(
    val companyName: String,
    val targetType: String,
    val subjectLine: String,
    val pitchBody: String,
    val estimatedConversionPct: Int,
    val recommendedFollowUpHours: Int,
    val isSimulated: Boolean = true
)

data class ProspectedLeadDraft(
    val targetType: LeadTargetType,
    val companyName: String,
    val sector: String,
    val contactName: String,
    val fleetOrTruckInfo: String,
    val corridor: String,
    val estimatedMonthlyBrl: Double,
    val aiPriorityScore: Int,
    val pitchSummary: String
)

data class NegotiationAiAdvice(
    val suggestedFreightBrl: Double,
    val suggestedTollBrl: Double,
    val suggestedUnloadingFeeBrl: Double,
    val suggestedDetentionHourlyBrl: Double,
    val suggestedPickupWindow: String,
    val fairnessSummary: String,
    val isSimulated: Boolean = true
)

data class AutonomousScanMatch(
    val truck: TruckEntity,
    val load: CargoLoadEntity,
    val compatibilityScore: Int,
    val emptyKmEliminated: Int,
    val netGainBrl: Double,
    val reason: String
)

data class AutonomousDispatchPlan(
    val matches: List<AutonomousScanMatch>,
    val totalPotentialRevenueBrl: Double,
    val totalDieselSavedBrl: Double,
    val summary: String,
    val isSimulated: Boolean = true
)

interface AiRepository {
    val isCloudAiEnabled: Boolean
    val noticeMessage: String

    suspend fun optimizeRouteForTruck(
        truck: TruckEntity,
        assignedLoad: CargoLoadEntity?
    ): Result<RouteOptimizationResult>

    suspend fun generateSalesProspectPitch(
        lead: SalesLeadEntity,
        emptyTrucksCount: Int
    ): Result<SalesPitchResult>

    suspend fun autoProspectMixedLeads(
        corridor: String,
        existingNames: List<String>
    ): Result<List<ProspectedLeadDraft>>

    suspend fun evaluateNegotiationOffer(
        negotiation: FreightNegotiationEntity,
        counterpartyRole: AccountRole
    ): Result<NegotiationAiAdvice>

    suspend fun runAutonomousFleetScan(
        trucks: List<TruckEntity>,
        openLoads: List<CargoLoadEntity>
    ): Result<AutonomousDispatchPlan>
}

class PlaceholderAiRepository : AiRepository {

    override val isCloudAiEnabled: Boolean = false

    override val noticeMessage: String =
        "Modo Simulação Local: respostas de exemplo geradas localmente. Ative o Firebase para conectar ao Gemini via Firebase AI Logic."

    override suspend fun optimizeRouteForTruck(
        truck: TruckEntity,
        assignedLoad: CargoLoadEntity?
    ): Result<RouteOptimizationResult> {
        delay(400)
        val distance = assignedLoad?.distanceKm ?: 480
        val baseLiters = distance / truck.fuelEfficiencyKmL.coerceAtLeast(1.8)
        val savingsRatio = if (truck.status == TruckStatus.AVAILABLE_EMPTY.name) 0.19 else 0.14
        val savedLiters = ((baseLiters * savingsRatio) * 10.0).roundToInt() / 10.0
        val dieselPriceBrl = 6.18
        val savedBrl = ((savedLiters * dieselPriceBrl) * 100.0).roundToInt() / 100.0
        val co2Kg = ((savedLiters * 2.68) * 10.0).roundToInt() / 10.0
        val origin = assignedLoad?.originCity ?: truck.currentCity
        val dest = assignedLoad?.destinationCity ?: truck.destinationCity

        return Result.success(
            RouteOptimizationResult(
                truckPlate = truck.plate,
                recommendedCorridor = "[Simulação IA] $origin → $dest via corredor expresso de menor aclive",
                cruisingSpeedKmh = 78,
                estimatedFuelSavedLiters = savedLiters,
                estimatedCostSavedBrl = savedBrl,
                co2ReducedKg = co2Kg,
                strategicFuelStop = "Posto Rede Diesel Sul — km 214 (R$ 5,94/L)",
                actionSummary = "[Amostra IA] Manter cruzeiro a 78 km/h em faixa verde de torque e acoplar carga de retorno para zerar trecho vazio.",
                isSimulated = true
            )
        )
    }

    override suspend fun generateSalesProspectPitch(
        lead: SalesLeadEntity,
        emptyTrucksCount: Int
    ): Result<SalesPitchResult> {
        delay(400)
        val truckCountText = emptyTrucksCount.coerceAtLeast(1)
        val isDriver = lead.targetType == LeadTargetType.DRIVER.name
        val subject = if (isDriver) {
            "[Simulação IA] Cargas de retorno imediatas no corredor ${lead.corridor} + Plano Pro"
        } else {
            "[Simulação IA] Capacidade imediata no corredor ${lead.corridor} (${truckCountText} carretas)"
        }
        val body = if (isDriver) {
            """
            Olá ${lead.contactName},
            Vimos que você roda com ${lead.fleetOrTruckInfo} no corredor ${lead.corridor}. No RotaCarga você negocia diretamente com empresas carga, horários de coleta/descarga, pedágio e diária parada, com cargas de retorno próximas para nunca voltar vazio.
            """.trimIndent()
        } else {
            """
            Olá ${lead.contactName} (${lead.companyName}),
            Temos $truckCountText caminhões posicionados no corredor ${lead.corridor} com disponibilidade imediata de retorno, reduzindo custos de frete com rastreamento e negociação direta transparente.
            """.trimIndent()
        }
        return Result.success(
            SalesPitchResult(
                companyName = lead.companyName,
                targetType = lead.targetType,
                subjectLine = subject,
                pitchBody = body,
                estimatedConversionPct = (lead.aiPriorityScore * 0.85).roundToInt().coerceIn(42, 94),
                recommendedFollowUpHours = 4,
                isSimulated = true
            )
        )
    }

    override suspend fun autoProspectMixedLeads(
        corridor: String,
        existingNames: List<String>
    ): Result<List<ProspectedLeadDraft>> {
        delay(400)
        return Result.success(
            listOf(
                ProspectedLeadDraft(
                    targetType = LeadTargetType.COMPANY,
                    companyName = "Metalúrgica Serra Sul S.A.",
                    sector = "Indústria & Autopeças",
                    contactName = "Marcos Vinícius",
                    fleetOrTruckInfo = "Demanda ~16 carretas/mês",
                    corridor = corridor,
                    estimatedMonthlyBrl = 42000.0,
                    aiPriorityScore = 92,
                    pitchSummary = "[Simulação IA] Empresa com alto volume de retorno no eixo $corridor."
                ),
                ProspectedLeadDraft(
                    targetType = LeadTargetType.DRIVER,
                    companyName = "Autônomo Rodoviário • Rogério Dias",
                    sector = "Transporte Pesado",
                    contactName = "Rogério Dias",
                    fleetOrTruckInfo = "Scania R 450 • Carreta 32t",
                    corridor = corridor,
                    estimatedMonthlyBrl = 19500.0,
                    aiPriorityScore = 90,
                    pitchSummary = "[Simulação IA] Motorista qualificado com retorno vazio frequente no trecho $corridor."
                )
            )
        )
    }

    override suspend fun evaluateNegotiationOffer(
        negotiation: FreightNegotiationEntity,
        counterpartyRole: AccountRole
    ): Result<NegotiationAiAdvice> {
        delay(350)
        val fairFreight = ((negotiation.distanceKm * 18.5).coerceAtLeast(negotiation.proposedFreightBrl * 1.04))
            .roundToInt().toDouble()
        return Result.success(
            NegotiationAiAdvice(
                suggestedFreightBrl = fairFreight,
                suggestedTollBrl = negotiation.tollValueBrl.coerceAtLeast(negotiation.distanceKm * 0.95),
                suggestedUnloadingFeeBrl = negotiation.unloadingFeeBrl.coerceAtLeast(320.0),
                suggestedDetentionHourlyBrl = negotiation.detentionHourlyRateBrl.coerceAtLeast(90.0),
                suggestedPickupWindow = negotiation.pickupWindow,
                fairnessSummary = "[Simulação IA] Equilíbrio sugerido considerando distância (${negotiation.distanceKm} km), peso (${negotiation.weightTons}t), pedágio e taxa de descarga.",
                isSimulated = true
            )
        )
    }

    override suspend fun runAutonomousFleetScan(
        trucks: List<TruckEntity>,
        openLoads: List<CargoLoadEntity>
    ): Result<AutonomousDispatchPlan> {
        delay(450)
        val emptyTrucks = trucks.filter { it.status == TruckStatus.AVAILABLE_EMPTY.name }
        val candidateTrucks = emptyTrucks.ifEmpty { trucks.take(2) }
        val matches = mutableListOf<AutonomousScanMatch>()

        candidateTrucks.forEachIndexed { idx, truck ->
            val load = openLoads.getOrNull(idx) ?: return@forEachIndexed
            val sameCity = load.originCity.contains(truck.currentCity.substringBefore(" -"), ignoreCase = true)
            val score = if (sameCity) 96 else (82 + (idx % 10)).coerceAtMost(95)
            val emptyKmSaved = if (sameCity) load.distanceKm else (load.distanceKm * 0.78).roundToInt()
            val dieselSaved = (emptyKmSaved / truck.fuelEfficiencyKmL.coerceAtLeast(2.0)) * 0.16 * 6.18
            matches.add(
                AutonomousScanMatch(
                    truck = truck,
                    load = load,
                    compatibilityScore = score,
                    emptyKmEliminated = emptyKmSaved,
                    netGainBrl = load.freightValueBrl + dieselSaved,
                    reason = "[Simulação IA] ${truck.model} em ${truck.currentCity} compatível (${truck.capacityTons}t) para frete ${load.originCity} → ${load.destinationCity}."
                )
            )
        }

        val totalRevenue = matches.sumOf { it.load.freightValueBrl }
        val totalDieselSaved = matches.sumOf { (it.emptyKmEliminated / 2.8) * 0.16 * 6.18 }

        return Result.success(
            AutonomousDispatchPlan(
                matches = matches,
                totalPotentialRevenueBrl = totalRevenue,
                totalDieselSavedBrl = ((totalDieselSaved) * 100.0).roundToInt() / 100.0,
                summary = if (matches.isEmpty()) {
                    "[Simulação IA] Todos os veículos já estão carregados ou não há cargas abertas no momento."
                } else {
                    "[Simulação IA] ${matches.size} alocação(ões) autônoma(s) recomendada(s) para eliminar caminhões vazios."
                },
                isSimulated = true
            )
        )
    }
}
