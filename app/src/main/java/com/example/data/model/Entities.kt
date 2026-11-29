package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val CREATOR_ADMIN_EMAIL = "adevairn576@gmail.com"

fun isCreatorEmail(email: String?): Boolean =
    email?.trim()?.equals(CREATOR_ADMIN_EMAIL, ignoreCase = true) == true

enum class AccountRole(val labelPt: String, val subtitlePt: String) {
    DRIVER("Motorista / Caminhoneiro", "Autônomo ou Agregado"),
    COMPANY("Empresa / Transportadora", "Gestor de Frota e Vendas"),
    ADMIN("Criador / Administrador", "Receita de Assinaturas & Gestão")
}

enum class SubscriptionPlan(
    val titlePt: String,
    val targetAudiencePt: String,
    val monthlyPriceBrl: Double,
    val featuresPt: String
) {
    FREE_TRIAL(
        titlePt = "Teste Gratuito 7 Dias",
        targetAudiencePt = "Motoristas e Empresas",
        monthlyPriceBrl = 0.0,
        featuresPt = "Acesso inicial ao radar de cargas, mapa GPS e negociação direta."
    ),
    DRIVER_PRO(
        titlePt = "Motorista Pro",
        targetAudiencePt = "Caminhoneiros Autônomos",
        monthlyPriceBrl = 79.90,
        featuresPt = "Matchmaking prioritário, otimizador diesel IA e negociação direta sem comissão por frete."
    ),
    COMPANY_FLEET(
        titlePt = "Empresa Frota",
        targetAudiencePt = "Transportadoras até 15 caminhões",
        monthlyPriceBrl = 299.90,
        featuresPt = "Prospecção autônoma (Empresas + Motoristas), despacho IA e mesa ilimitada de negociação."
    ),
    ENTERPRISE_FLEET(
        titlePt = "Frota Enterprise",
        targetAudiencePt = "Operadores Logísticos (+15 veículos)",
        monthlyPriceBrl = 699.90,
        featuresPt = "Frota ilimitada, relatórios executivos, alertas push prioritários e suporte dedicado."
    ),
    CREATOR_OWNER(
        titlePt = "Criador & Administrador",
        targetAudiencePt = "Proprietário da Plataforma",
        monthlyPriceBrl = 0.0,
        featuresPt = "Acesso integral, painel de receita recorrente (MRR) e gestão de assinantes."
    )
}

enum class SubscriptionStatus(val labelPt: String) {
    TRIAL("Em Teste"),
    ACTIVE("Ativa"),
    PAST_DUE("Pagamento Pendente"),
    CANCELED("Cancelada")
}

enum class TruckStatus(val labelPt: String) {
    AVAILABLE_EMPTY("Sem Carga (Ocioso)"),
    IN_TRANSIT("Em Trânsito"),
    LOADING("Carregando"),
    MAINTENANCE("Manutenção")
}

enum class CargoStatus(val labelPt: String) {
    OPEN("Disponível"),
    MATCHED("Match IA"),
    IN_PROGRESS("Em Rota"),
    DELIVERED("Entregue")
}

enum class LeadTargetType(val labelPt: String, val badgePt: String) {
    COMPANY("Empresa Embarcadora", "Empresa"),
    DRIVER("Motorista / Caminhoneiro", "Motorista")
}

enum class LeadStage(val labelPt: String) {
    PROSPECTING("Prospecção"),
    PITCH_SENT("Proposta Enviada"),
    NEGOTIATION("Negociação"),
    CLOSED_WON("Contrato Fechado")
}

enum class NegotiationStatus(val labelPt: String) {
    OPEN_OFFER("Oferta Aberta"),
    COUNTER_PROPOSAL("Em Contraproposta"),
    AGREED("Acordo Fechado"),
    REJECTED("Recusada")
}

enum class AlertSeverity(val labelPt: String) {
    URGENT("Ação Imediata"),
    OPPORTUNITY("Oportunidade IA"),
    SUCCESS("Concluído"),
    SECURITY("Segurança 2FA")
}

@Keep
@IgnoreExtraProperties
data class UserProfileEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = AccountRole.DRIVER.name,
    val companyOrVehicleName: String = "",
    val documentId: String = "",
    val preferredCorridor: String = "",
    val subscriptionPlanId: String = SubscriptionPlan.FREE_TRIAL.name,
    val subscriptionStatus: String = SubscriptionStatus.TRIAL.name,
    val twoFactorEnabled: Boolean = true,
    val totpSecret: String = "",
    val backupCode: String = "",
    val avatarUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSubscriptionEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subscriberName: String = "",
    val subscriberEmail: String = "",
    val subscriberRole: String = AccountRole.DRIVER.name,
    val planId: String = SubscriptionPlan.DRIVER_PRO.name,
    val planName: String = SubscriptionPlan.DRIVER_PRO.titlePt,
    val monthlyPriceBrl: Double = 79.90,
    val creatorSharePct: Double = 100.0,
    val status: String = SubscriptionStatus.ACTIVE.name,
    val billingCycle: String = "MONTHLY",
    val autoRenew: Boolean = true,
    val paymentMethodSummary: String = "PIX Recorrente / Cartão",
    val nextBillingDateLabel: String = "28/12/2026",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val creatorNetRevenueBrl: Double
        get() = if (status == SubscriptionStatus.ACTIVE.name) {
            monthlyPriceBrl * (creatorSharePct / 100.0)
        } else {
            0.0
        }
}

@Keep
@IgnoreExtraProperties
data class TruckEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val plate: String = "",
    val model: String = "",
    val driverName: String = "",
    val currentCity: String = "",
    val destinationCity: String = "",
    val lat: Double = -23.5505,
    val lng: Double = -46.6333,
    val speedKmh: Int = 0,
    val fuelLevelPct: Int = 80,
    val fuelEfficiencyKmL: Double = 2.8,
    val capacityTons: Double = 30.0,
    val usedCapacityTons: Double = 0.0,
    val odometerKm: Int = 0,
    val status: String = TruckStatus.AVAILABLE_EMPTY.name,
    val aiOptimized: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val freeSpaceTons: Double
        get() = (capacityTons - usedCapacityTons).coerceAtLeast(0.0)

    @get:Exclude
    val occupancyPct: Int
        get() = if (capacityTons <= 0.0) 0 else ((usedCapacityTons / capacityTons) * 100.0).toInt().coerceIn(0, 100)
}

@Keep
@IgnoreExtraProperties
data class CargoLoadEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val clientCompany: String = "",
    val originCity: String = "",
    val destinationCity: String = "",
    val originLat: Double = -23.5505,
    val originLng: Double = -46.6333,
    val distanceKm: Int = 0,
    val weightTons: Double = 0.0,
    val freightValueBrl: Double = 0.0,
    val cargoType: String = "",
    val aiMatchScore: Int = 90,
    val status: String = CargoStatus.OPEN.name,
    val assignedTruckPlate: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RouteHistoryEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val truckPlate: String = "",
    val driverName: String = "",
    val originCity: String = "",
    val destinationCity: String = "",
    val distanceKm: Int = 0,
    val durationHours: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val fuelSavedLiters: Double = 0.0,
    val fuelCostSavedBrl: Double = 0.0,
    val revenueBrl: Double = 0.0,
    val optimizedByAi: Boolean = false,
    val waypointsSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val completedAtMillis: Long
        get() = (updatedAt ?: createdAt ?: Timestamp.now()).toDate().time
}

@Keep
@IgnoreExtraProperties
data class SalesLeadEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetType: String = LeadTargetType.COMPANY.name,
    val companyName: String = "",
    val sector: String = "",
    val contactName: String = "",
    val fleetOrTruckInfo: String = "",
    val corridor: String = "",
    val estimatedMonthlyBrl: Double = 0.0,
    val aiPriorityScore: Int = 85,
    val stage: String = LeadStage.PROSPECTING.name,
    val lastPitchSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FreightNegotiationEntity(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val companyUserId: String = "",
    val driverUserId: String = "",
    val participantUids: List<String> = emptyList(),
    val openMarketplace: Boolean = true,
    val loadTitle: String = "",
    val cargoType: String = "",
    val originCity: String = "",
    val destinationCity: String = "",
    val distanceKm: Int = 0,
    val weightTons: Double = 0.0,
    val companyName: String = "",
    val driverName: String = "",
    val truckPlate: String = "",
    val pickupWindow: String = "",
    val deliveryDeadline: String = "",
    val loadingToleranceHours: Int = 2,
    val proposedFreightBrl: Double = 0.0,
    val advancePaymentPct: Int = 50,
    val paymentTerms: String = "",
    val tollIncluded: Boolean = true,
    val tollValueBrl: Double = 0.0,
    val unloadingFeeBrl: Double = 0.0,
    val detentionHourlyRateBrl: Double = 85.0,
    val insuranceAndTaxPct: Double = 4.5,
    val lastProposerUid: String = "",
    val lastProposerRole: String = AccountRole.COMPANY.name,
    val roundCount: Int = 1,
    val status: String = NegotiationStatus.OPEN_OFFER.name,
    val agreedByCompany: Boolean = false,
    val agreedByDriver: Boolean = false,
    val lastNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val chargesTotalBrl: Double
        get() = (if (tollIncluded) tollValueBrl else 0.0) + unloadingFeeBrl

    @get:Exclude
    val estimatedTaxAndInsuranceBrl: Double
        get() = proposedFreightBrl * (insuranceAndTaxPct / 100.0)

    @get:Exclude
    val netDriverPayoutBrl: Double
        get() = (proposedFreightBrl + chargesTotalBrl - estimatedTaxAndInsuranceBrl).coerceAtLeast(0.0)

    @get:Exclude
    val totalCompanyCostBrl: Double
        get() = proposedFreightBrl + tollValueBrl + unloadingFeeBrl
}

@Keep
@IgnoreExtraProperties
data class NegotiationProposalEntity(
    @DocumentId val id: String = "",
    val proposerUid: String = "",
    val proposerName: String = "",
    val proposerRole: String = AccountRole.COMPANY.name,
    val roundNumber: Int = 1,
    val pickupWindow: String = "",
    val deliveryDeadline: String = "",
    val loadingToleranceHours: Int = 2,
    val proposedFreightBrl: Double = 0.0,
    val advancePaymentPct: Int = 50,
    val paymentTerms: String = "",
    val tollIncluded: Boolean = true,
    val tollValueBrl: Double = 0.0,
    val unloadingFeeBrl: Double = 0.0,
    val detentionHourlyRateBrl: Double = 85.0,
    val insuranceAndTaxPct: Double = 4.5,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationAlertEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val severity: String = AlertSeverity.OPPORTUNITY.name,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val createdAtMillis: Long
        get() = (createdAt ?: updatedAt ?: Timestamp.now()).toDate().time
}
