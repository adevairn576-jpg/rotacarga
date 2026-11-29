package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AccountRole
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.NegotiationProposalEntity
import com.example.data.model.NegotiationStatus
import com.example.data.model.PlatformSubscriptionEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UserProfileEntity
import com.example.data.model.isCreatorEmail
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SubscriptionNegotiationRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val subsCol get() = db.collection("platform_subscriptions")
    private val negsCol get() = db.collection("freight_negotiations")
    private val usersCol get() = db.collection("users")

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Usuário deve estar autenticado para continuar.")
        }
        return uid
    }

    private fun <T> safeQueryFlow(
        uid: String,
        path: String,
        query: Query,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSubscriptions(uid: String, email: String?): Flow<List<PlatformSubscriptionEntity>> {
        val isCreator = isCreatorEmail(email ?: auth.currentUser?.email)
        val query = if (isCreator) {
            subsCol.orderBy("updatedAt", Query.Direction.DESCENDING)
        } else {
            subsCol.whereEqualTo("userId", uid)
        }
        return safeQueryFlow(
            uid = uid,
            path = "platform_subscriptions",
            query = query,
            clazz = PlatformSubscriptionEntity::class.java
        )
    }

    suspend fun subscribeOrChangePlan(
        profile: UserProfileEntity,
        plan: SubscriptionPlan,
        billingCycle: String,
        autoRenew: Boolean,
        paymentMethodSummary: String
    ): Result<Unit> {
        var docPath = "platform_subscriptions/${profile.userId}"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Usuário divergente." }
            val isCreator = isCreatorEmail(auth.currentUser?.email ?: profile.email)
            val safePlan = if (plan == SubscriptionPlan.CREATOR_OWNER && !isCreator) {
                SubscriptionPlan.DRIVER_PRO
            } else {
                plan
            }
            val safeStatus = when {
                safePlan == SubscriptionPlan.FREE_TRIAL -> SubscriptionStatus.TRIAL
                else -> SubscriptionStatus.ACTIVE
            }
            val safeRole = if (profile.role == AccountRole.ADMIN.name && !isCreator) {
                AccountRole.COMPANY.name
            } else {
                profile.role
            }

            val subRef = subsCol.document(uid)
            docPath = subRef.path
            val existingSub = subRef.get().await()

            val batch = db.batch()
            if (existingSub.exists()) {
                batch.update(
                    subRef,
                    mapOf(
                        "subscriberName" to profile.fullName.trim().ifBlank { "Assinante RotaCarga" }.take(120),
                        "subscriberRole" to safeRole,
                        "planId" to safePlan.name,
                        "planName" to safePlan.titlePt,
                        "monthlyPriceBrl" to safePlan.monthlyPriceBrl,
                        "status" to safeStatus.name,
                        "billingCycle" to if (billingCycle == "ANNUAL") "ANNUAL" else "MONTHLY",
                        "autoRenew" to autoRenew,
                        "paymentMethodSummary" to paymentMethodSummary.trim().ifBlank { "PIX Recorrente" }.take(120),
                        "nextBillingDateLabel" to "28/12/2026",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    subRef,
                    mapOf(
                        "userId" to uid,
                        "subscriberName" to profile.fullName.trim().ifBlank { "Assinante RotaCarga" }.take(120),
                        "subscriberEmail" to profile.email.trim().ifBlank { "usuario@rotacarga.com.br" }.take(160),
                        "subscriberRole" to safeRole,
                        "planId" to safePlan.name,
                        "planName" to safePlan.titlePt,
                        "monthlyPriceBrl" to safePlan.monthlyPriceBrl,
                        "creatorSharePct" to 100.0,
                        "status" to safeStatus.name,
                        "billingCycle" to if (billingCycle == "ANNUAL") "ANNUAL" else "MONTHLY",
                        "autoRenew" to autoRenew,
                        "paymentMethodSummary" to paymentMethodSummary.trim().ifBlank { "PIX Recorrente" }.take(120),
                        "nextBillingDateLabel" to "28/12/2026",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.update(
                usersCol.document(uid),
                mapOf(
                    "subscriptionPlanId" to safePlan.name,
                    "subscriptionStatus" to safeStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSubscriptionStatus(
        subscription: PlatformSubscriptionEntity,
        newStatus: SubscriptionStatus
    ): Result<Unit> {
        var docPath = "platform_subscriptions/${subscription.userId}"
        return try {
            requireUserId()
            check(isCreatorEmail(auth.currentUser?.email)) { "Apenas o criador/administrador pode alterar status de outros assinantes." }
            val subId = subscription.id.ifBlank { subscription.userId }
            val subRef = subsCol.document(subId)
            docPath = subRef.path
            val batch = db.batch()
            batch.update(
                subRef,
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                usersCol.document(subscription.userId),
                mapOf(
                    "subscriptionStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeNegotiations(uid: String): Flow<List<FreightNegotiationEntity>> {
        val openFlow = safeQueryFlow(
            uid = uid,
            path = "freight_negotiations",
            query = negsCol.whereEqualTo("openMarketplace", true),
            clazz = FreightNegotiationEntity::class.java
        )
        val mineFlow = safeQueryFlow(
            uid = uid,
            path = "freight_negotiations",
            query = negsCol.whereArrayContains("participantUids", uid),
            clazz = FreightNegotiationEntity::class.java
        )
        return combine(openFlow, mineFlow) { openList, mineList ->
            (mineList + openList)
                .distinctBy { it.id }
                .sortedByDescending { (it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L }
        }
    }

    fun observeProposals(uid: String, negotiationId: String): Flow<List<NegotiationProposalEntity>> {
        if (negotiationId.isBlank()) {
            return flow { emit(emptyList()) }
        }
        return safeQueryFlow(
            uid = uid,
            path = "freight_negotiations/$negotiationId/proposals",
            query = negsCol.document(negotiationId)
                .collection("proposals")
                .orderBy("roundNumber", Query.Direction.DESCENDING),
            clazz = NegotiationProposalEntity::class.java
        )
    }

    suspend fun createNegotiation(
        profile: UserProfileEntity,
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
    ): Result<String> {
        var docPath = "freight_negotiations"
        return try {
            val uid = requireUserId()
            val role = if (profile.role == AccountRole.DRIVER.name) AccountRole.DRIVER else AccountRole.COMPANY
            val ref = negsCol.document()
            docPath = ref.path

            val safeCompanyUid = if (role == AccountRole.COMPANY) uid else "OPEN_MARKET"
            val safeDriverUid = if (role == AccountRole.DRIVER) uid else "OPEN_MARKET"
            val safeCompanyName = if (role == AccountRole.COMPANY) profile.companyOrVehicleName.ifBlank { profile.fullName } else "Embarcador Parceiro"
            val safeDriverName = if (role == AccountRole.DRIVER) profile.fullName else "Aguardando motorista"

            val safePickup = pickupWindow.trim().ifBlank { "Amanhã • 08:00 às 10:00" }.take(80)
            val safeDelivery = deliveryDeadline.trim().ifBlank { "48h após coleta" }.take(80)
            val safeTolerance = loadingToleranceHours.coerceIn(0, 72)
            val safeFreight = proposedFreightBrl.coerceIn(100.0, 5_000_000.0)
            val safeAdvance = advancePaymentPct.coerceIn(0, 100)
            val safeTerms = paymentTerms.trim().ifBlank { "50% coleta + 50% entrega" }.take(100)
            val safeToll = tollValueBrl.coerceIn(0.0, 50_000.0)
            val safeUnloading = unloadingFeeBrl.coerceIn(0.0, 50_000.0)
            val safeDetention = detentionHourlyRateBrl.coerceIn(0.0, 5_000.0)
            val safeTax = insuranceAndTaxPct.coerceIn(0.0, 40.0)
            val safeNotes = notes.trim().ifBlank { "Proposta aberta para negociação direta de horários, valor e encargos." }.take(400)

            val batch = db.batch()
            batch.set(
                ref,
                mapOf(
                    "creatorUid" to uid,
                    "companyUserId" to safeCompanyUid,
                    "driverUserId" to safeDriverUid,
                    "participantUids" to listOf(uid),
                    "openMarketplace" to true,
                    "loadTitle" to loadTitle.trim().ifBlank { "Frete Direto Negociável" }.take(120),
                    "cargoType" to cargoType.trim().ifBlank { "Carga Geral Paletizada" }.take(80),
                    "originCity" to originCity.trim().ifBlank { "Curitiba - PR" }.take(80),
                    "destinationCity" to destinationCity.trim().ifBlank { "São Paulo - SP" }.take(80),
                    "distanceKm" to distanceKm.coerceIn(1, 15000),
                    "weightTons" to weightTons.coerceIn(0.5, 120.0),
                    "companyName" to safeCompanyName.take(120),
                    "driverName" to safeDriverName.take(120),
                    "truckPlate" to truckPlate.trim().ifBlank { "A definir" }.take(24),
                    "pickupWindow" to safePickup,
                    "deliveryDeadline" to safeDelivery,
                    "loadingToleranceHours" to safeTolerance,
                    "proposedFreightBrl" to safeFreight,
                    "advancePaymentPct" to safeAdvance,
                    "paymentTerms" to safeTerms,
                    "tollIncluded" to tollIncluded,
                    "tollValueBrl" to safeToll,
                    "unloadingFeeBrl" to safeUnloading,
                    "detentionHourlyRateBrl" to safeDetention,
                    "insuranceAndTaxPct" to safeTax,
                    "lastProposerUid" to uid,
                    "lastProposerRole" to role.name,
                    "roundCount" to 1,
                    "status" to NegotiationStatus.OPEN_OFFER.name,
                    "agreedByCompany" to (role == AccountRole.COMPANY),
                    "agreedByDriver" to (role == AccountRole.DRIVER),
                    "lastNotes" to safeNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                ref.collection("proposals").document(),
                mapOf(
                    "proposerUid" to uid,
                    "proposerName" to profile.fullName.ifBlank { "Usuário RotaCarga" }.take(120),
                    "proposerRole" to role.name,
                    "roundNumber" to 1,
                    "pickupWindow" to safePickup,
                    "deliveryDeadline" to safeDelivery,
                    "loadingToleranceHours" to safeTolerance,
                    "proposedFreightBrl" to safeFreight,
                    "advancePaymentPct" to safeAdvance,
                    "paymentTerms" to safeTerms,
                    "tollIncluded" to tollIncluded,
                    "tollValueBrl" to safeToll,
                    "unloadingFeeBrl" to safeUnloading,
                    "detentionHourlyRateBrl" to safeDetention,
                    "insuranceAndTaxPct" to safeTax,
                    "notes" to safeNotes,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitCounterProposal(
        negotiation: FreightNegotiationEntity,
        profile: UserProfileEntity,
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
    ): Result<Unit> {
        var docPath = "freight_negotiations/${negotiation.id}"
        return try {
            val uid = requireUserId()
            require(negotiation.id.isNotBlank()) { "ID da negociação inválido." }
            val safeRole = if (actingAsRole == AccountRole.DRIVER) AccountRole.DRIVER else AccountRole.COMPANY
            val ref = negsCol.document(negotiation.id)
            docPath = ref.path

            val nextRound = (negotiation.roundCount + 1).coerceAtMost(100)
            val updatedParticipants = (negotiation.participantUids + uid).distinct().take(4)
            val newCompanyUid = if (safeRole == AccountRole.COMPANY) uid else negotiation.companyUserId
            val newDriverUid = if (safeRole == AccountRole.DRIVER) uid else negotiation.driverUserId
            val newCompanyName = if (safeRole == AccountRole.COMPANY && negotiation.companyName == "Embarcador Parceiro") {
                profile.companyOrVehicleName.ifBlank { profile.fullName }.take(120)
            } else {
                negotiation.companyName
            }
            val newDriverName = if (safeRole == AccountRole.DRIVER && negotiation.driverName == "Aguardando motorista") {
                profile.fullName.ifBlank { "Motorista" }.take(120)
            } else {
                negotiation.driverName
            }

            val safePickup = pickupWindow.trim().ifBlank { negotiation.pickupWindow }.take(80)
            val safeDelivery = deliveryDeadline.trim().ifBlank { negotiation.deliveryDeadline }.take(80)
            val safeTolerance = loadingToleranceHours.coerceIn(0, 72)
            val safeFreight = proposedFreightBrl.coerceIn(100.0, 5_000_000.0)
            val safeAdvance = advancePaymentPct.coerceIn(0, 100)
            val safeTerms = paymentTerms.trim().ifBlank { negotiation.paymentTerms }.take(100)
            val safeToll = tollValueBrl.coerceIn(0.0, 50_000.0)
            val safeUnloading = unloadingFeeBrl.coerceIn(0.0, 50_000.0)
            val safeDetention = detentionHourlyRateBrl.coerceIn(0.0, 5_000.0)
            val safeTax = insuranceAndTaxPct.coerceIn(0.0, 40.0)
            val safeNotes = notes.trim().ifBlank { "Contraproposta ajustando horários, valor e encargos." }.take(400)

            val batch = db.batch()
            batch.update(
                ref,
                mapOf(
                    "companyUserId" to newCompanyUid,
                    "driverUserId" to newDriverUid,
                    "participantUids" to updatedParticipants,
                    "companyName" to newCompanyName,
                    "driverName" to newDriverName,
                    "pickupWindow" to safePickup,
                    "deliveryDeadline" to safeDelivery,
                    "loadingToleranceHours" to safeTolerance,
                    "proposedFreightBrl" to safeFreight,
                    "advancePaymentPct" to safeAdvance,
                    "paymentTerms" to safeTerms,
                    "tollIncluded" to tollIncluded,
                    "tollValueBrl" to safeToll,
                    "unloadingFeeBrl" to safeUnloading,
                    "detentionHourlyRateBrl" to safeDetention,
                    "insuranceAndTaxPct" to safeTax,
                    "lastProposerUid" to uid,
                    "lastProposerRole" to safeRole.name,
                    "roundCount" to nextRound,
                    "status" to NegotiationStatus.COUNTER_PROPOSAL.name,
                    "agreedByCompany" to (safeRole == AccountRole.COMPANY),
                    "agreedByDriver" to (safeRole == AccountRole.DRIVER),
                    "lastNotes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                ref.collection("proposals").document(),
                mapOf(
                    "proposerUid" to uid,
                    "proposerName" to profile.fullName.ifBlank { "Usuário RotaCarga" }.take(120),
                    "proposerRole" to safeRole.name,
                    "roundNumber" to nextRound,
                    "pickupWindow" to safePickup,
                    "deliveryDeadline" to safeDelivery,
                    "loadingToleranceHours" to safeTolerance,
                    "proposedFreightBrl" to safeFreight,
                    "advancePaymentPct" to safeAdvance,
                    "paymentTerms" to safeTerms,
                    "tollIncluded" to tollIncluded,
                    "tollValueBrl" to safeToll,
                    "unloadingFeeBrl" to safeUnloading,
                    "detentionHourlyRateBrl" to safeDetention,
                    "insuranceAndTaxPct" to safeTax,
                    "notes" to safeNotes,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptNegotiation(
        negotiation: FreightNegotiationEntity,
        profile: UserProfileEntity,
        actingAsRole: AccountRole
    ): Result<Unit> {
        var docPath = "freight_negotiations/${negotiation.id}"
        return try {
            val uid = requireUserId()
            require(negotiation.id.isNotBlank()) { "ID da negociação inválido." }
            val safeRole = if (actingAsRole == AccountRole.DRIVER) AccountRole.DRIVER else AccountRole.COMPANY
            val ref = negsCol.document(negotiation.id)
            docPath = ref.path
            val updatedParticipants = (negotiation.participantUids + uid).distinct().take(4)

            ref.update(
                mapOf(
                    "companyUserId" to if (safeRole == AccountRole.COMPANY) uid else negotiation.companyUserId,
                    "driverUserId" to if (safeRole == AccountRole.DRIVER) uid else negotiation.driverUserId,
                    "participantUids" to updatedParticipants,
                    "lastProposerUid" to uid,
                    "lastProposerRole" to safeRole.name,
                    "status" to NegotiationStatus.AGREED.name,
                    "agreedByCompany" to true,
                    "agreedByDriver" to true,
                    "openMarketplace" to false,
                    "lastNotes" to "Acordo fechado entre empresa e motorista por R$ ${negotiation.proposedFreightBrl.toInt()} + encargos combinados.",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectNegotiation(
        negotiation: FreightNegotiationEntity,
        actingAsRole: AccountRole
    ): Result<Unit> {
        var docPath = "freight_negotiations/${negotiation.id}"
        return try {
            val uid = requireUserId()
            require(negotiation.id.isNotBlank()) { "ID da negociação inválido." }
            val safeRole = if (actingAsRole == AccountRole.DRIVER) AccountRole.DRIVER else AccountRole.COMPANY
            val ref = negsCol.document(negotiation.id)
            docPath = ref.path
            val updatedParticipants = (negotiation.participantUids + uid).distinct().take(4)

            ref.update(
                mapOf(
                    "participantUids" to updatedParticipants,
                    "lastProposerUid" to uid,
                    "lastProposerRole" to safeRole.name,
                    "status" to NegotiationStatus.REJECTED.name,
                    "openMarketplace" to false,
                    "lastNotes" to "Negociação encerrada sem acordo.",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
