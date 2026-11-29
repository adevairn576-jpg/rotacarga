package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.SessionPreferences
import com.example.data.local.SessionState
import com.example.data.model.AccountRole
import com.example.data.model.AlertSeverity
import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.LeadStage
import com.example.data.model.LeadTargetType
import com.example.data.model.NegotiationStatus
import com.example.data.model.NotificationAlertEntity
import com.example.data.model.RouteHistoryEntity
import com.example.data.model.SalesLeadEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.data.model.UserProfileEntity
import com.example.data.model.isCreatorEmail
import com.example.domain.FreightMatch
import com.example.domain.GeoHubs
import com.example.domain.MatchmakingEngine
import com.example.notifications.NotificationHelper
import com.example.security.SecurityUtils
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

class FleetRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    val sessionPreferences: SessionPreferences = SessionPreferences(context.applicationContext)
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    val sessionFlow: Flow<SessionState> = sessionPreferences.sessionFlow

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Usuário deve estar autenticado com Google antes de acessar o Firestore.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun trucksCol(uid: String) = userDoc(uid).collection("trucks")
    private fun loadsCol(uid: String) = userDoc(uid).collection("loads")
    private fun historyCol(uid: String) = userDoc(uid).collection("route_history")
    private fun leadsCol(uid: String) = userDoc(uid).collection("sales_leads")
    private fun alertsCol(uid: String) = userDoc(uid).collection("alerts")

    private fun <T> observeCollection(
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

    fun observeProfile(userId: String): Flow<UserProfileEntity?> = flow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfileEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTrucks(userId: String): Flow<List<TruckEntity>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/trucks",
            query = trucksCol(userId).orderBy("plate", Query.Direction.ASCENDING),
            clazz = TruckEntity::class.java
        )

    fun observeLoads(userId: String): Flow<List<CargoLoadEntity>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/loads",
            query = loadsCol(userId).orderBy("createdAt", Query.Direction.DESCENDING),
            clazz = CargoLoadEntity::class.java
        )

    fun observeRouteHistory(userId: String): Flow<List<RouteHistoryEntity>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/route_history",
            query = historyCol(userId).orderBy("createdAt", Query.Direction.DESCENDING),
            clazz = RouteHistoryEntity::class.java
        )

    fun observeSalesLeads(userId: String): Flow<List<SalesLeadEntity>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/sales_leads",
            query = leadsCol(userId).orderBy("aiPriorityScore", Query.Direction.DESCENDING),
            clazz = SalesLeadEntity::class.java
        )

    fun observeAlerts(userId: String): Flow<List<NotificationAlertEntity>> =
        observeCollection(
            uid = userId,
            path = "users/$userId/alerts",
            query = alertsCol(userId).orderBy("createdAt", Query.Direction.DESCENDING),
            clazz = NotificationAlertEntity::class.java
        )

    suspend fun ensureUserWorkspaceSeeded(
        uid: String,
        displayName: String,
        email: String,
        preferredRole: AccountRole
    ): Result<UserProfileEntity> {
        var docPath = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Usuário autenticado divergente." }
            val profileRef = userDoc(uid)
            docPath = profileRef.path
            val snapshot = profileRef.get().await()

            val safeEmail = email.trim().ifBlank { "usuario@rotacarga.com.br" }.take(160)
            val isCreator = isCreatorEmail(auth.currentUser?.email ?: safeEmail)
            val effectiveRole = when {
                preferredRole == AccountRole.ADMIN && isCreator -> AccountRole.ADMIN
                preferredRole == AccountRole.ADMIN -> AccountRole.COMPANY
                isCreator && !snapshot.exists() -> AccountRole.ADMIN
                else -> preferredRole
            }

            val defaultPlan = when {
                isCreator && effectiveRole == AccountRole.ADMIN -> SubscriptionPlan.CREATOR_OWNER
                effectiveRole == AccountRole.COMPANY -> SubscriptionPlan.COMPANY_FLEET
                else -> SubscriptionPlan.DRIVER_PRO
            }
            val defaultSubStatus = if (isCreator) SubscriptionStatus.ACTIVE else SubscriptionStatus.TRIAL

            val profile = if (snapshot.exists()) {
                snapshot.toObject(UserProfileEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Falha ao ler perfil do usuário.")
            } else {
                val safeName = displayName.trim().ifBlank { "Gestor RotaCarga" }.take(120)
                val vehicleOrCompany = when (effectiveRole) {
                    AccountRole.ADMIN -> "RotaCarga Plataforma (Administrador)"
                    AccountRole.DRIVER -> "Volvo FH 540 • Placa RCG-4A21"
                    AccountRole.COMPANY -> "TransLog Sul Transportes Ltda"
                }
                val docId = when (effectiveRole) {
                    AccountRole.ADMIN -> "ADMIN-CRIADOR-BR"
                    AccountRole.DRIVER -> "ANTT-8841209 / CNH E"
                    AccountRole.COMPANY -> "CNPJ 18.422.901/0001-44"
                }
                val corridor = "São Paulo ↔ Curitiba ↔ Porto Alegre"
                val totpSecret = SecurityUtils.generateTotpSecret()
                val backupCode = SecurityUtils.generateBackupCode()

                val profileMap = mapOf(
                    "userId" to uid,
                    "fullName" to safeName,
                    "email" to safeEmail,
                    "role" to effectiveRole.name,
                    "companyOrVehicleName" to vehicleOrCompany,
                    "documentId" to docId,
                    "preferredCorridor" to corridor,
                    "subscriptionPlanId" to defaultPlan.name,
                    "subscriptionStatus" to defaultSubStatus.name,
                    "twoFactorEnabled" to true,
                    "totpSecret" to totpSecret,
                    "backupCode" to backupCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(profileMap).await()
                UserProfileEntity(
                    id = uid,
                    userId = uid,
                    fullName = safeName,
                    email = safeEmail,
                    role = effectiveRole.name,
                    companyOrVehicleName = vehicleOrCompany,
                    documentId = docId,
                    preferredCorridor = corridor,
                    subscriptionPlanId = defaultPlan.name,
                    subscriptionStatus = defaultSubStatus.name,
                    twoFactorEnabled = true,
                    totpSecret = totpSecret,
                    backupCode = backupCode
                )
            }

            // Ensure subscriber billing record exists in /platform_subscriptions/{uid}
            val subRef = db.collection("platform_subscriptions").document(uid)
            val subSnap = subRef.get().await()
            if (!subSnap.exists()) {
                val plan = SubscriptionPlan.entries.firstOrNull { it.name == profile.subscriptionPlanId } ?: defaultPlan
                val subPayload = mapOf(
                    "userId" to uid,
                    "subscriberName" to profile.fullName.ifBlank { "Assinante RotaCarga" }.take(120),
                    "subscriberEmail" to profile.email.ifBlank { safeEmail }.take(160),
                    "subscriberRole" to profile.role,
                    "planId" to plan.name,
                    "planName" to plan.titlePt,
                    "monthlyPriceBrl" to plan.monthlyPriceBrl,
                    "creatorSharePct" to 100.0,
                    "status" to profile.subscriptionStatus,
                    "billingCycle" to "MONTHLY",
                    "autoRenew" to true,
                    "paymentMethodSummary" to if (plan == SubscriptionPlan.CREATOR_OWNER) "Conta Criador Isenta" else "PIX Recorrente / Cartão",
                    "nextBillingDateLabel" to "28/12/2026",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                subRef.set(subPayload).await()
            }

            val trucksCheck = trucksCol(uid).limit(1).get().await()
            if (trucksCheck.isEmpty) {
                seedInitialFleetData(uid)
            }

            val negotiationsCheck = db.collection("freight_negotiations")
                .whereEqualTo("openMarketplace", true)
                .limit(1)
                .get()
                .await()
            if (negotiationsCheck.isEmpty) {
                seedInitialMarketplaceNegotiations(uid, profile)
            }

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun seedInitialMarketplaceNegotiations(uid: String, profile: UserProfileEntity) {
        val batch = db.batch()

        val neg1Ref = db.collection("freight_negotiations").document()
        batch.set(
            neg1Ref,
            mapOf(
                "creatorUid" to uid,
                "companyUserId" to uid,
                "driverUserId" to "OPEN_MARKET",
                "participantUids" to listOf(uid),
                "openMarketplace" to true,
                "loadTitle" to "Autopeças Paletizadas • Carga Fechada",
                "cargoType" to "Paletes Secos (24t)",
                "originCity" to "Curitiba - PR",
                "destinationCity" to "São Bernardo do Campo - SP",
                "distanceKm" to 408,
                "weightTons" to 24.0,
                "companyName" to "Bosch & Cia Logística",
                "driverName" to "Aguardando motorista",
                "truckPlate" to "RCG-4A21",
                "pickupWindow" to "Amanhã • 06:30 às 08:30",
                "deliveryDeadline" to "Mesmo dia • até 19:00",
                "loadingToleranceHours" to 2,
                "proposedFreightBrl" to 7850.0,
                "advancePaymentPct" to 50,
                "paymentTerms" to "50% na coleta + 50% PIX na descarga",
                "tollIncluded" to true,
                "tollValueBrl" to 420.0,
                "unloadingFeeBrl" to 320.0,
                "detentionHourlyRateBrl" to 95.0,
                "insuranceAndTaxPct" to 4.5,
                "lastProposerUid" to uid,
                "lastProposerRole" to AccountRole.COMPANY.name,
                "roundCount" to 1,
                "status" to NegotiationStatus.OPEN_OFFER.name,
                "agreedByCompany" to true,
                "agreedByDriver" to false,
                "lastNotes" to "Empresa oferece vale-pedágio Tag e diária parada de R$ 95/h após 2h de tolerância.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            neg1Ref.collection("proposals").document(),
            mapOf(
                "proposerUid" to uid,
                "proposerName" to profile.fullName.ifBlank { "Bosch & Cia Logística" },
                "proposerRole" to AccountRole.COMPANY.name,
                "roundNumber" to 1,
                "pickupWindow" to "Amanhã • 06:30 às 08:30",
                "deliveryDeadline" to "Mesmo dia • até 19:00",
                "loadingToleranceHours" to 2,
                "proposedFreightBrl" to 7850.0,
                "advancePaymentPct" to 50,
                "paymentTerms" to "50% na coleta + 50% PIX na descarga",
                "tollIncluded" to true,
                "tollValueBrl" to 420.0,
                "unloadingFeeBrl" to 320.0,
                "detentionHourlyRateBrl" to 95.0,
                "insuranceAndTaxPct" to 4.5,
                "notes" to "Oferta inicial publicada pela empresa para negociação direta de horários, valor e encargos.",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        val neg2Ref = db.collection("freight_negotiations").document()
        batch.set(
            neg2Ref,
            mapOf(
                "creatorUid" to uid,
                "companyUserId" to "OPEN_MARKET",
                "driverUserId" to uid,
                "participantUids" to listOf(uid),
                "openMarketplace" to true,
                "loadTitle" to "Soja Ensacada • Retorno Sem Caminhão Vazio",
                "cargoType" to "Big Bags Agronegócio",
                "originCity" to "Ribeirão Preto - SP",
                "destinationCity" to "Santos - SP",
                "distanceKm" to 395,
                "weightTons" to 28.0,
                "companyName" to "AgroVerde Cooperativa",
                "driverName" to "Juliana Ferreira",
                "truckPlate" to "FRT-2M88",
                "pickupWindow" to "Hoje • 14:00 às 16:00",
                "deliveryDeadline" to "Amanhã • 11:00 (Janela Porto)",
                "loadingToleranceHours" to 3,
                "proposedFreightBrl" to 8600.0,
                "advancePaymentPct" to 60,
                "paymentTerms" to "60% adiantamento + saldo em 24h",
                "tollIncluded" to true,
                "tollValueBrl" to 490.0,
                "unloadingFeeBrl" to 380.0,
                "detentionHourlyRateBrl" to 110.0,
                "insuranceAndTaxPct" to 4.0,
                "lastProposerUid" to uid,
                "lastProposerRole" to AccountRole.DRIVER.name,
                "roundCount" to 1,
                "status" to NegotiationStatus.COUNTER_PROPOSAL.name,
                "agreedByCompany" to false,
                "agreedByDriver" to true,
                "lastNotes" to "Motorista propõe R$ 8.600 + pedágio e taxa de descarga portuária coberta pela empresa.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            neg2Ref.collection("proposals").document(),
            mapOf(
                "proposerUid" to uid,
                "proposerName" to "Juliana Ferreira (FRT-2M88)",
                "proposerRole" to AccountRole.DRIVER.name,
                "roundNumber" to 1,
                "pickupWindow" to "Hoje • 14:00 às 16:00",
                "deliveryDeadline" to "Amanhã • 11:00 (Janela Porto)",
                "loadingToleranceHours" to 3,
                "proposedFreightBrl" to 8600.0,
                "advancePaymentPct" to 60,
                "paymentTerms" to "60% adiantamento + saldo em 24h",
                "tollIncluded" to true,
                "tollValueBrl" to 490.0,
                "unloadingFeeBrl" to 380.0,
                "detentionHourlyRateBrl" to 110.0,
                "insuranceAndTaxPct" to 4.0,
                "notes" to "Proposta com janela portuária confirmada e estadia ajustada para fila do terminal.",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        batch.commit().await()
    }

    private suspend fun seedInitialFleetData(uid: String) {
        val batch = db.batch()

        val initialTrucks = listOf(
            mapOf(
                "userId" to uid,
                "plate" to "RCG-4A21",
                "model" to "Volvo FH 540 6x4",
                "driverName" to "Carlos Eduardo",
                "currentCity" to "Curitiba - PR",
                "destinationCity" to "Aguardando Carga",
                "lat" to -25.4284,
                "lng" to -49.2733,
                "speedKmh" to 0,
                "fuelLevelPct" to 78,
                "fuelEfficiencyKmL" to 2.7,
                "capacityTons" to 32.0,
                "usedCapacityTons" to 0.0,
                "odometerKm" to 184220,
                "status" to TruckStatus.AVAILABLE_EMPTY.name,
                "aiOptimized" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "plate" to "BRC-9K14",
                "model" to "Scania R 450 Highline",
                "driverName" to "Roberto Almeida",
                "currentCity" to "Campinas - SP",
                "destinationCity" to "Belo Horizonte - MG",
                "lat" to -22.9099,
                "lng" to -47.0626,
                "speedKmh" to 79,
                "fuelLevelPct" to 64,
                "fuelEfficiencyKmL" to 3.1,
                "capacityTons" to 28.0,
                "usedCapacityTons" to 14.0,
                "odometerKm" to 219400,
                "status" to TruckStatus.IN_TRANSIT.name,
                "aiOptimized" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "plate" to "FRT-2M88",
                "model" to "Mercedes-Benz Actros 2651",
                "driverName" to "Juliana Ferreira",
                "currentCity" to "Ribeirão Preto - SP",
                "destinationCity" to "Aguardando Carga",
                "lat" to -21.1775,
                "lng" to -47.8103,
                "speedKmh" to 0,
                "fuelLevelPct" to 85,
                "fuelEfficiencyKmL" to 2.8,
                "capacityTons" to 30.0,
                "usedCapacityTons" to 0.0,
                "odometerKm" to 142890,
                "status" to TruckStatus.AVAILABLE_EMPTY.name,
                "aiOptimized" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "plate" to "LOG-7P05",
                "model" to "DAF XF 530 FTS",
                "driverName" to "André Nogueira",
                "currentCity" to "Goiânia - GO",
                "destinationCity" to "Cuiabá - MT",
                "lat" to -16.6869,
                "lng" to -49.2648,
                "speedKmh" to 76,
                "fuelLevelPct" to 52,
                "fuelEfficiencyKmL" to 2.9,
                "capacityTons" to 35.0,
                "usedCapacityTons" to 31.0,
                "odometerKm" to 198310,
                "status" to TruckStatus.IN_TRANSIT.name,
                "aiOptimized" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "plate" to "SUL-5E32",
                "model" to "Iveco S-Way 480",
                "driverName" to "Marcos Vinícius",
                "currentCity" to "Joinville - SC",
                "destinationCity" to "Porto Alegre - RS",
                "lat" to -26.3045,
                "lng" to -48.8487,
                "speedKmh" to 12,
                "fuelLevelPct" to 91,
                "fuelEfficiencyKmL" to 3.0,
                "capacityTons" to 27.0,
                "usedCapacityTons" to 15.0,
                "odometerKm" to 97540,
                "status" to TruckStatus.LOADING.name,
                "aiOptimized" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        initialTrucks.forEach { batch.set(trucksCol(uid).document(), it) }

        val initialLoads = listOf(
            mapOf(
                "userId" to uid,
                "title" to "Retorno Industrial Automotivo",
                "clientCompany" to "Bosch & Cia Logística",
                "originCity" to "Curitiba - PR",
                "destinationCity" to "São Bernardo do Campo - SP",
                "originLat" to -25.4284,
                "originLng" to -49.2733,
                "distanceKm" to 408,
                "weightTons" to 24.5,
                "freightValueBrl" to 7850.0,
                "cargoType" to "Autopeças Paletizadas",
                "aiMatchScore" to 97,
                "status" to CargoStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "title" to "Grãos & Agronegócio Expresso",
                "clientCompany" to "AgroVerde Cooperativa",
                "originCity" to "Ribeirão Preto - SP",
                "destinationCity" to "Santos - SP",
                "originLat" to -21.1775,
                "originLng" to -47.8103,
                "distanceKm" to 395,
                "weightTons" to 29.0,
                "freightValueBrl" to 8420.0,
                "cargoType" to "Soja Ensacada",
                "aiMatchScore" to 94,
                "status" to CargoStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "title" to "Carga Fracionada Espaço Livre",
                "clientCompany" to "Mercado Rápido Brasil",
                "originCity" to "Campinas - SP",
                "destinationCity" to "Belo Horizonte - MG",
                "originLat" to -22.9099,
                "originLng" to -47.0626,
                "distanceKm" to 512,
                "weightTons" to 12.5,
                "freightValueBrl" to 5900.0,
                "cargoType" to "Eletrônicos Paletizados",
                "aiMatchScore" to 92,
                "status" to CargoStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "title" to "Bebidas & Varejo Sul",
                "clientCompany" to "Grupo Cervejeiro Sul",
                "originCity" to "Joinville - SC",
                "destinationCity" to "Porto Alegre - RS",
                "originLat" to -26.3045,
                "originLng" to -48.8487,
                "distanceKm" to 615,
                "weightTons" to 15.0,
                "freightValueBrl" to 10450.0,
                "cargoType" to "Paletes Refrigerados",
                "aiMatchScore" to 92,
                "status" to CargoStatus.IN_PROGRESS.name,
                "assignedTruckPlate" to "SUL-5E32",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        initialLoads.forEach { batch.set(loadsCol(uid).document(), it) }

        val initialHistory = listOf(
            mapOf(
                "userId" to uid,
                "truckPlate" to "BRC-9K14",
                "driverName" to "Roberto Almeida",
                "originCity" to "São Paulo - SP",
                "destinationCity" to "Curitiba - PR",
                "distanceKm" to 412,
                "durationHours" to 6.2,
                "fuelUsedLiters" to 132.0,
                "fuelSavedLiters" to 21.4,
                "fuelCostSavedBrl" to 132.25,
                "revenueBrl" to 7950.0,
                "optimizedByAi" to true,
                "waypointsSummary" to "Régis Bittencourt • Parada Registro km 190",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "truckPlate" to "RCG-4A21",
                "driverName" to "Carlos Eduardo",
                "originCity" to "Porto Alegre - RS",
                "destinationCity" to "Curitiba - PR",
                "distanceKm" to 711,
                "durationHours" to 10.4,
                "fuelUsedLiters" to 248.0,
                "fuelSavedLiters" to 36.8,
                "fuelCostSavedBrl" to 227.42,
                "revenueBrl" to 12300.0,
                "optimizedByAi" to true,
                "waypointsSummary" to "BR-101 / BR-376 • Economia em declive Serra",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "truckPlate" to "FRT-2M88",
                "driverName" to "Juliana Ferreira",
                "originCity" to "Belo Horizonte - MG",
                "destinationCity" to "Ribeirão Preto - SP",
                "distanceKm" to 524,
                "durationHours" to 7.8,
                "fuelUsedLiters" to 178.0,
                "fuelSavedLiters" to 28.5,
                "fuelCostSavedBrl" to 176.13,
                "revenueBrl" to 9680.0,
                "optimizedByAi" to true,
                "waypointsSummary" to "MG-050 / SP-330 • Carga casada sem trecho vazio",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        initialHistory.forEach { batch.set(historyCol(uid).document(), it) }

        val initialLeads = listOf(
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.COMPANY.name,
                "companyName" to "AgroNorte Grãos S.A.",
                "sector" to "Agronegócio",
                "contactName" to "Fernanda Tavares",
                "fleetOrTruckInfo" to "Demanda ~18 carretas/mês",
                "corridor" to "GO ↔ MT ↔ SP",
                "estimatedMonthlyBrl" to 48500.0,
                "aiPriorityScore" to 95,
                "stage" to LeadStage.NEGOTIATION.name,
                "lastPitchSummary" to "Proposta de 12 viagens/mês com assinatura Empresa Frota e retorno garantido.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.DRIVER.name,
                "companyName" to "Autônomo • Marcos Paulo Silva",
                "sector" to "Carga Seca & Paletizada",
                "contactName" to "Marcos Paulo",
                "fleetOrTruckInfo" to "Volvo FH 540 • Carreta 32t (ANTT)",
                "corridor" to "SP ↔ PR ↔ SC",
                "estimatedMonthlyBrl" to 18400.0,
                "aiPriorityScore" to 94,
                "stage" to LeadStage.PITCH_SENT.name,
                "lastPitchSummary" to "Convite Plano Motorista Pro: cargas de retorno sem pedágio descontado.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.COMPANY.name,
                "companyName" to "Atacadão Brasil Logística",
                "sector" to "Varejo & Alimentos",
                "contactName" to "Ricardo Mendes",
                "fleetOrTruckInfo" to "Demanda ~14 viagens/mês",
                "corridor" to "SP ↔ PR ↔ SC",
                "estimatedMonthlyBrl" to 36000.0,
                "aiPriorityScore" to 91,
                "stage" to LeadStage.PITCH_SENT.name,
                "lastPitchSummary" to "Oferta de frota ociosa em Curitiba com negociação direta de horários.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.DRIVER.name,
                "companyName" to "Caminhoneiro • Patrícia Souza",
                "sector" to "Refrigerados & Varejo",
                "contactName" to "Patrícia Souza",
                "fleetOrTruckInfo" to "Scania R 450 Baú Refrigerado 28t",
                "corridor" to "SC ↔ RS ↔ SP",
                "estimatedMonthlyBrl" to 21200.0,
                "aiPriorityScore" to 90,
                "stage" to LeadStage.PROSPECTING.name,
                "lastPitchSummary" to "Motorista qualificada por IA para rotas de retorno no eixo Sul.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.COMPANY.name,
                "companyName" to "Química Paulista Industrial",
                "sector" to "Indústria Química",
                "contactName" to "Luciana Prado",
                "fleetOrTruckInfo" to "Demanda ~22 carretas/mês",
                "corridor" to "SP ↔ RJ ↔ MG",
                "estimatedMonthlyBrl" to 62000.0,
                "aiPriorityScore" to 88,
                "stage" to LeadStage.PROSPECTING.name,
                "lastPitchSummary" to "Lead empresa qualificado automaticamente para assinatura Enterprise.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "targetType" to LeadTargetType.DRIVER.name,
                "companyName" to "Agregado • Eduardo Costa",
                "sector" to "Granel & Sider",
                "contactName" to "Eduardo Costa",
                "fleetOrTruckInfo" to "DAF XF 530 Sider 35t",
                "corridor" to "GO ↔ MT ↔ MG",
                "estimatedMonthlyBrl" to 24800.0,
                "aiPriorityScore" to 86,
                "stage" to LeadStage.CLOSED_WON.name,
                "lastPitchSummary" to "Assinante Motorista Pro ativo com negociação fechada no corredor Centro-Oeste.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        initialLeads.forEach { batch.set(leadsCol(uid).document(), it) }

        val initialAlerts = listOf(
            mapOf(
                "userId" to uid,
                "title" to "2 Caminhões Sem Carga Detectados",
                "message" to "RCG-4A21 (Curitiba) e FRT-2M88 (Ribeirão Preto) estão ociosos. Matchmaking em tempo real encontrou fretes de retorno de até R$ 8.420.",
                "severity" to AlertSeverity.URGENT.name,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "title" to "Gemini IA + Firestore Conectados",
                "message" to "Sua frota agora sincroniza em nuvem e otimiza rotas com Gemini 3.8 Flash.",
                "severity" to AlertSeverity.SUCCESS.name,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to uid,
                "title" to "Autenticação 2FA Ativa",
                "message" to "Login Google protegido por verificação em duas etapas TOTP.",
                "severity" to AlertSeverity.SECURITY.name,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        initialAlerts.forEach { batch.set(alertsCol(uid).document(), it) }

        batch.commit().await()
    }

    // --- 2FA & Profile ---

    suspend fun verifyTwoFactor(user: UserProfileEntity, code: String): Boolean {
        val valid = SecurityUtils.verifyTwoFactorCode(
            code = code,
            secret = user.totpSecret,
            backupCode = user.backupCode
        )
        if (valid) {
            sessionPreferences.setTwoFactorVerifiedForUid(user.userId)
            recordAndPushAlert(
                title = "Login 2FA Validado",
                message = "Acesso verificado em duas etapas para ${user.fullName}.",
                severity = AlertSeverity.SECURITY
            )
        }
        return valid
    }

    suspend fun updateProfile(updated: UserProfileEntity): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val isCreator = isCreatorEmail(auth.currentUser?.email ?: updated.email)
            val safeRole = if (updated.role == AccountRole.ADMIN.name && !isCreator) {
                AccountRole.COMPANY.name
            } else {
                updated.role
            }
            val safePlanId = if (updated.subscriptionPlanId == SubscriptionPlan.CREATOR_OWNER.name && !isCreator) {
                SubscriptionPlan.FREE_TRIAL.name
            } else {
                updated.subscriptionPlanId.ifBlank { SubscriptionPlan.FREE_TRIAL.name }
            }
            val payload = mutableMapOf<String, Any>(
                "fullName" to updated.fullName.trim().ifBlank { "Gestor RotaCarga" }.take(120),
                "role" to safeRole,
                "companyOrVehicleName" to updated.companyOrVehicleName.trim().ifBlank { "Frota RotaCarga" }.take(140),
                "documentId" to updated.documentId.trim().ifBlank { "ANTT / CNPJ" }.take(80),
                "preferredCorridor" to updated.preferredCorridor.trim().ifBlank { "Brasil • Nacional" }.take(140),
                "subscriptionPlanId" to safePlanId,
                "subscriptionStatus" to updated.subscriptionStatus.ifBlank { SubscriptionStatus.TRIAL.name },
                "twoFactorEnabled" to updated.twoFactorEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updated.avatarUri.isNullOrBlank()) {
                payload["avatarUri"] = updated.avatarUri.take(500)
            }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Fleet, Cargo & Matchmaking Actions ---

    suspend fun assignCargoToTruck(truck: TruckEntity, load: CargoLoadEntity): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trucks/${truck.id}"
        return try {
            val uid = requireUserId()
            require(truck.id.isNotBlank() && load.id.isNotBlank()) { "IDs de caminhão e carga inválidos." }
            val newUsedTons = (truck.usedCapacityTons + load.weightTons).coerceAtMost(truck.capacityTons)
            val newOccupancy = if (truck.capacityTons <= 0.0) 0 else ((newUsedTons / truck.capacityTons) * 100.0).toInt().coerceIn(0, 100)

            val truckRef = trucksCol(uid).document(truck.id)
            docPath = truckRef.path
            val loadRef = loadsCol(uid).document(load.id)

            val batch = db.batch()
            batch.update(
                truckRef,
                mapOf(
                    "status" to TruckStatus.IN_TRANSIT.name,
                    "destinationCity" to load.destinationCity.take(80),
                    "speedKmh" to if (truck.speedKmh > 0) truck.speedKmh else 76,
                    "usedCapacityTons" to newUsedTons,
                    "aiOptimized" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                loadRef,
                mapOf(
                    "status" to CargoStatus.IN_PROGRESS.name,
                    "assignedTruckPlate" to truck.plate.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            recordAndPushAlert(
                title = "Match Confirmado • ${truck.plate}",
                message = "Carga de ${load.weightTons}t alocada (${load.originCity} → ${load.destinationCity}). Ocupação atual: $newOccupancy%.",
                severity = AlertSeverity.SUCCESS
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun applyAiOptimization(truck: TruckEntity, result: RouteOptimizationResult): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trucks/${truck.id}"
        return try {
            val uid = requireUserId()
            require(truck.id.isNotBlank()) { "Truck ID inválido." }
            val truckRef = trucksCol(uid).document(truck.id)
            docPath = truckRef.path
            val improvedEff = (((truck.fuelEfficiencyKmL * 1.12).coerceAtMost(12.0)) * 10.0).roundToInt() / 10.0
            truckRef.update(
                mapOf(
                    "aiOptimized" to true,
                    "speedKmh" to if (truck.status == TruckStatus.IN_TRANSIT.name) result.cruisingSpeedKmh.coerceIn(0, 200) else truck.speedKmh,
                    "fuelEfficiencyKmL" to improvedEff,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordAndPushAlert(
                title = "Rota Otimizada • ${truck.plate}",
                message = "Economia estimada de ${result.estimatedFuelSavedLiters} L (R$ ${result.estimatedCostSavedBrl}) aplicada ao veículo.",
                severity = AlertSeverity.OPPORTUNITY
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeTruckTrip(truck: TruckEntity, assignedLoad: CargoLoadEntity?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trucks/${truck.id}"
        return try {
            val uid = requireUserId()
            require(truck.id.isNotBlank()) { "Truck ID inválido." }
            val distance = (assignedLoad?.distanceKm ?: 380).coerceIn(1, 15000)
            val fuelUsed = ((distance / truck.fuelEfficiencyKmL.coerceAtLeast(2.0)) * 10.0).roundToInt() / 10.0
            val savedLiters = if (truck.aiOptimized) ((fuelUsed * 0.15) * 10.0).roundToInt() / 10.0 else 0.0
            val savedBrl = ((savedLiters * 6.18) * 100.0).roundToInt() / 100.0
            val revenue = assignedLoad?.freightValueBrl ?: 5800.0
            val newCity = if (truck.destinationCity == "Aguardando Carga") truck.currentCity else truck.destinationCity
            val destCoords = GeoHubs.resolveCoordinates(newCity)

            val historyRef = historyCol(uid).document()
            val truckRef = trucksCol(uid).document(truck.id)
            docPath = truckRef.path

            val batch = db.batch()
            batch.set(
                historyRef,
                mapOf(
                    "userId" to uid,
                    "truckPlate" to truck.plate,
                    "driverName" to truck.driverName,
                    "originCity" to truck.currentCity,
                    "destinationCity" to if (truck.destinationCity == "Aguardando Carga") "São Paulo - SP" else truck.destinationCity,
                    "distanceKm" to distance,
                    "durationHours" to ((distance / 68.0).coerceAtLeast(0.5) * 10.0).roundToInt() / 10.0,
                    "fuelUsedLiters" to fuelUsed,
                    "fuelSavedLiters" to savedLiters,
                    "fuelCostSavedBrl" to savedBrl,
                    "revenueBrl" to revenue,
                    "optimizedByAi" to truck.aiOptimized,
                    "waypointsSummary" to if (truck.aiOptimized) "Rota otimizada com IA • Sem trecho ocioso" else "Rota padrão concluída",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (assignedLoad != null && assignedLoad.id.isNotBlank() && assignedLoad.status != CargoStatus.DELIVERED.name) {
                batch.update(
                    loadsCol(uid).document(assignedLoad.id),
                    mapOf(
                        "status" to CargoStatus.DELIVERED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                truckRef,
                mapOf(
                    "currentCity" to newCity.take(80),
                    "destinationCity" to "Aguardando Carga",
                    "lat" to destCoords.first,
                    "lng" to destCoords.second,
                    "status" to TruckStatus.AVAILABLE_EMPTY.name,
                    "usedCapacityTons" to 0.0,
                    "speedKmh" to 0,
                    "odometerKm" to (truck.odometerKm + distance).coerceAtMost(5_000_000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            recordAndPushAlert(
                title = "Entrega Concluída • ${truck.plate}",
                message = "Viagem registrada no histórico (+R$ ${revenue.toInt()}). Carroceria vazia disponível para novo match.",
                severity = AlertSeverity.URGENT
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTruckGpsPosition(truck: TruckEntity, lat: Double, lng: Double): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trucks/${truck.id}"
        return try {
            val uid = requireUserId()
            require(truck.id.isNotBlank()) { "Truck ID inválido." }
            val ref = trucksCol(uid).document(truck.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "lat" to lat.coerceIn(-90.0, 90.0),
                    "lng" to lng.coerceIn(-180.0, 180.0),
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

    suspend fun addCargoLoad(
        title: String,
        clientCompany: String,
        originCity: String,
        destinationCity: String,
        distanceKm: Int,
        weightTons: Double,
        freightValueBrl: Double,
        cargoType: String,
        maxProximityKm: Double = 320.0,
        notifyNearbyDrivers: Boolean = true
    ): Result<List<FreightMatch>> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/loads"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifBlank { "Frete Direto" }.take(120)
            val safeCompany = clientCompany.trim().ifBlank { "Embarcador Parceiro" }.take(120)
            val safeOrigin = originCity.trim().ifBlank { "São Paulo - SP" }.take(80)
            val safeDest = destinationCity.trim().ifBlank { "Curitiba - PR" }.take(80)
            val safeDist = distanceKm.coerceIn(1, 15000)
            val safeWeight = weightTons.coerceIn(0.5, 120.0)
            val safeValue = freightValueBrl.coerceIn(100.0, 5_000_000.0)
            val safeType = cargoType.trim().ifBlank { "Paletes Secos" }.take(80)
            val (originLat, originLng) = GeoHubs.resolveCoordinates(safeOrigin)

            val loadRef = loadsCol(uid).document()
            docPath = loadRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "clientCompany" to safeCompany,
                "originCity" to safeOrigin,
                "destinationCity" to safeDest,
                "originLat" to originLat,
                "originLng" to originLng,
                "distanceKm" to safeDist,
                "weightTons" to safeWeight,
                "freightValueBrl" to safeValue,
                "cargoType" to safeType,
                "aiMatchScore" to 93,
                "status" to CargoStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            loadRef.set(payload).await()

            val persistedLoad = CargoLoadEntity(
                id = loadRef.id,
                userId = uid,
                title = safeTitle,
                clientCompany = safeCompany,
                originCity = safeOrigin,
                destinationCity = safeDest,
                originLat = originLat,
                originLng = originLng,
                distanceKm = safeDist,
                weightTons = safeWeight,
                freightValueBrl = safeValue,
                cargoType = safeType,
                aiMatchScore = 93,
                status = CargoStatus.OPEN.name
            )

            val allTrucks = trucksCol(uid).get().await()
                .toObjects(TruckEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val matches = MatchmakingEngine.findMatchesForLoad(
                load = persistedLoad,
                trucks = allTrucks,
                maxProximityKm = maxProximityKm
            )

            if (notifyNearbyDrivers && matches.isNotEmpty()) {
                notifyMatchedDrivers(matches)
            } else {
                recordAndPushAlert(
                    title = "Nova Oferta de Carga",
                    message = "$safeOrigin → $safeDest (${safeWeight}t • R$ ${safeValue.toInt()}) publicada para matchmaking.",
                    severity = AlertSeverity.OPPORTUNITY
                )
            }
            Result.success(matches)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun notifyMatchedDrivers(matches: List<FreightMatch>): Result<Unit> {
        if (matches.isEmpty()) return Result.success(Unit)
        return try {
            matches.take(3).forEach { match ->
                recordAndPushAlert(
                    title = "Frete Próximo (${match.distanceToPickupKm} km) • ${match.truck.driverName}",
                    message = "${match.truck.plate} tem ${"%.1f".format(match.freeSpaceTons)}t livres! Oferta '${match.load.title}' (${match.load.originCity} → ${match.load.destinationCity}) paga R$ ${match.load.freightValueBrl.toInt()} • Match ${match.matchScore}%.",
                    severity = if (match.isEmptyTruck) AlertSeverity.URGENT else AlertSeverity.OPPORTUNITY
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun advanceSalesLead(lead: SalesLeadEntity, pitchSummary: String? = null): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales_leads/${lead.id}"
        return try {
            val uid = requireUserId()
            require(lead.id.isNotBlank()) { "Lead ID inválido." }
            val current = LeadStage.entries.firstOrNull { it.name == lead.stage } ?: LeadStage.PROSPECTING
            val next = when (current) {
                LeadStage.PROSPECTING -> LeadStage.PITCH_SENT
                LeadStage.PITCH_SENT -> LeadStage.NEGOTIATION
                LeadStage.NEGOTIATION -> LeadStage.CLOSED_WON
                LeadStage.CLOSED_WON -> LeadStage.CLOSED_WON
            }
            val leadRef = leadsCol(uid).document(lead.id)
            docPath = leadRef.path
            leadRef.update(
                mapOf(
                    "stage" to next.name,
                    "lastPitchSummary" to (pitchSummary ?: lead.lastPitchSummary).take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (next == LeadStage.CLOSED_WON) {
                recordAndPushAlert(
                    title = "Contrato Fechado • ${lead.companyName}",
                    message = "Receita mensal recorrente estimada em R$ ${lead.estimatedMonthlyBrl.toInt()} no corredor ${lead.corridor}.",
                    severity = AlertSeverity.SUCCESS
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addSalesLead(
        targetType: LeadTargetType = LeadTargetType.COMPANY,
        companyName: String,
        sector: String,
        contactName: String,
        fleetOrTruckInfo: String,
        corridor: String,
        estimatedMonthlyBrl: Double,
        aiPriorityScore: Int = 89,
        pitchSummary: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales_leads"
        return try {
            val uid = requireUserId()
            val ref = leadsCol(uid).document()
            docPath = ref.path
            val defaultName = if (targetType == LeadTargetType.DRIVER) "Motorista Parceiro" else "Indústria Nova Rota"
            val defaultInfo = if (targetType == LeadTargetType.DRIVER) "Carreta 30t • ANTT" else "Demanda ~10 fretes/mês"
            ref.set(
                mapOf(
                    "userId" to uid,
                    "targetType" to targetType.name,
                    "companyName" to companyName.trim().ifBlank { defaultName }.take(120),
                    "sector" to sector.trim().ifBlank { "Logística" }.take(80),
                    "contactName" to contactName.trim().ifBlank { "Contato Comercial" }.take(80),
                    "fleetOrTruckInfo" to fleetOrTruckInfo.trim().ifBlank { defaultInfo }.take(140),
                    "corridor" to corridor.trim().ifBlank { "Brasil" }.take(120),
                    "estimatedMonthlyBrl" to estimatedMonthlyBrl.coerceIn(0.0, 10_000_000.0),
                    "aiPriorityScore" to aiPriorityScore.coerceIn(0, 100),
                    "stage" to LeadStage.PROSPECTING.name,
                    "lastPitchSummary" to (pitchSummary ?: "Prospect ${targetType.badgePt.lowercase()} adicionado para prospecção automática.").take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllAlertsRead(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alerts"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/alerts"
            val unread = alertsCol(uid).whereEqualTo("read", false).get().await()
            if (!unread.isEmpty) {
                val batch = db.batch()
                unread.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "read" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAndPushAlert(
        title: String,
        message: String,
        severity: AlertSeverity
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alerts"
        return try {
            val uid = requireUserId()
            val ref = alertsCol(uid).document()
            docPath = ref.path
            val safeTitle = title.trim().take(140).ifBlank { "Alerta RotaCarga" }
            val safeMessage = message.trim().take(600).ifBlank { "Atualização de frota." }
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "message" to safeMessage,
                    "severity" to severity.name,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            NotificationHelper.sendPushNotification(context, safeTitle, safeMessage)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
