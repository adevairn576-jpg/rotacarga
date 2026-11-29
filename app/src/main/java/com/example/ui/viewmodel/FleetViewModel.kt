package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionState
import com.example.data.model.AccountRole
import com.example.data.model.AlertSeverity
import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.LeadTargetType
import com.example.data.model.NegotiationProposalEntity
import com.example.data.model.NotificationAlertEntity
import com.example.data.model.PlatformSubscriptionEntity
import com.example.data.model.RouteHistoryEntity
import com.example.data.model.SalesLeadEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.data.model.UserProfileEntity
import com.example.data.model.isCreatorEmail
import com.example.data.repository.AiRepository
import com.example.data.repository.AutonomousDispatchPlan
import com.example.data.repository.FleetRepository
import com.example.data.repository.NegotiationAiAdvice
import com.example.data.repository.RouteOptimizationResult
import com.example.data.repository.SalesPitchResult
import com.example.data.repository.SubscriptionNegotiationRepository
import com.example.domain.FreightMatch
import com.example.domain.MatchmakingEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val FLEET_VM_TAG = "FleetViewModel"

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class FleetViewModel(
    private val userId: String,
    userEmail: String,
    private val repository: FleetRepository,
    private val subNegRepository: SubscriptionNegotiationRepository,
    private val aiRepository: AiRepository
) : ViewModel() {

    val isCloudAiEnabled: Boolean = aiRepository.isCloudAiEnabled
    val aiSimulationNotice: String = aiRepository.noticeMessage
    val isCreatorAdminAccount: Boolean = isCreatorEmail(userEmail)

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private fun <T> Flow<T>.safeStateIn(initial: T, label: String): StateFlow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(FLEET_VM_TAG, "Error observing $label", rootError)
            _streamError.value = rootError.localizedMessage ?: "Erro ao sincronizar $label."
            emit(initial)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initial)

    val profile: StateFlow<UserProfileEntity?> = repository.observeProfile(userId)
        .safeStateIn(null, "perfil")

    val session: StateFlow<SessionState> = repository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SessionState())

    val trucks: StateFlow<List<TruckEntity>> = repository.observeTrucks(userId)
        .safeStateIn(emptyList(), "frota")

    val loads: StateFlow<List<CargoLoadEntity>> = repository.observeLoads(userId)
        .safeStateIn(emptyList(), "cargas")

    val routeHistory: StateFlow<List<RouteHistoryEntity>> = repository.observeRouteHistory(userId)
        .safeStateIn(emptyList(), "histórico")

    val salesLeads: StateFlow<List<SalesLeadEntity>> = repository.observeSalesLeads(userId)
        .safeStateIn(emptyList(), "leads")

    val alerts: StateFlow<List<NotificationAlertEntity>> = repository.observeAlerts(userId)
        .safeStateIn(emptyList(), "alertas")

    val platformSubscriptions: StateFlow<List<PlatformSubscriptionEntity>> =
        subNegRepository.observeSubscriptions(userId, userEmail)
            .safeStateIn(emptyList(), "assinaturas")

    val negotiations: StateFlow<List<FreightNegotiationEntity>> =
        subNegRepository.observeNegotiations(userId)
            .safeStateIn(emptyList(), "negociações")

    private val _selectedNegotiationId = MutableStateFlow<String?>(null)
    val selectedNegotiationProposals: StateFlow<List<NegotiationProposalEntity>> =
        _selectedNegotiationId.flatMapLatest { negId ->
            if (negId.isNullOrBlank()) flowOf(emptyList())
            else subNegRepository.observeProposals(userId, negId)
        }.safeStateIn(emptyList(), "propostas")

    private val _routeOptState = MutableStateFlow<AiTaskState<RouteOptimizationResult>>(AiTaskState.Idle)
    val routeOptState: StateFlow<AiTaskState<RouteOptimizationResult>> = _routeOptState.asStateFlow()

    private val _autonomousPlanState = MutableStateFlow<AiTaskState<AutonomousDispatchPlan>>(AiTaskState.Idle)
    val autonomousPlanState: StateFlow<AiTaskState<AutonomousDispatchPlan>> = _autonomousPlanState.asStateFlow()

    private val _salesPitchState = MutableStateFlow<AiTaskState<SalesPitchResult>>(AiTaskState.Idle)
    val salesPitchState: StateFlow<AiTaskState<SalesPitchResult>> = _salesPitchState.asStateFlow()

    private val _isAutoProspecting = MutableStateFlow(false)
    val isAutoProspecting: StateFlow<Boolean> = _isAutoProspecting.asStateFlow()

    private val _negotiationAiAdviceState = MutableStateFlow<AiTaskState<NegotiationAiAdvice>>(AiTaskState.Idle)
    val negotiationAiAdviceState: StateFlow<AiTaskState<NegotiationAiAdvice>> = _negotiationAiAdviceState.asStateFlow()

    private val _telemetryTick = MutableStateFlow(0L)
    val telemetryTick: StateFlow<Long> = _telemetryTick.asStateFlow()

    private val _maxProximityKm = MutableStateFlow(300f)
    val maxProximityKm: StateFlow<Float> = _maxProximityKm.asStateFlow()

    private val _autoNotifyNearbyDrivers = MutableStateFlow(true)
    val autoNotifyNearbyDrivers: StateFlow<Boolean> = _autoNotifyNearbyDrivers.asStateFlow()

    val realTimeMatches: StateFlow<List<FreightMatch>> = combine(
        trucks,
        loads,
        _maxProximityKm
    ) { truckList, loadList, radiusKm ->
        MatchmakingEngine.findAllRealTimeMatches(
            trucks = truckList,
            loads = loadList,
            maxProximityKm = radiusKm.toDouble()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(2200L)
                _telemetryTick.value += 1L
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun optimizeRouteForTruck(truck: TruckEntity) {
        viewModelScope.launch {
            _routeOptState.value = AiTaskState.Loading
            try {
                val matchingLoad = loads.value.firstOrNull {
                    it.assignedTruckPlate == truck.plate && it.status != CargoStatus.DELIVERED.name
                } ?: loads.value.firstOrNull { it.status == CargoStatus.OPEN.name }

                val res = aiRepository.optimizeRouteForTruck(truck, matchingLoad)
                res.onSuccess { opt ->
                    _routeOptState.value = AiTaskState.Success(opt)
                }.onFailure { err ->
                    _routeOptState.value = AiTaskState.Error(err.localizedMessage ?: "Erro na otimização.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _routeOptState.value = AiTaskState.Error(e.localizedMessage ?: "Erro inesperado.")
            }
        }
    }

    fun applyOptimizationToTruck(truck: TruckEntity, result: RouteOptimizationResult) {
        viewModelScope.launch {
            repository.applyAiOptimization(truck, result)
                .onSuccess {
                    _snackbarMessage.value = "Rota IA aplicada para ${truck.plate} (-${result.estimatedFuelSavedLiters} L diesel)"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Falha ao salvar otimização."
                }
        }
    }

    fun runAutonomousScan() {
        viewModelScope.launch {
            _autonomousPlanState.value = AiTaskState.Loading
            try {
                val openLoads = loads.value.filter { it.status == CargoStatus.OPEN.name }
                val res = aiRepository.runAutonomousFleetScan(trucks.value, openLoads)
                res.onSuccess { plan ->
                    _autonomousPlanState.value = AiTaskState.Success(plan)
                }.onFailure { err ->
                    _autonomousPlanState.value = AiTaskState.Error(err.localizedMessage ?: "Erro na varredura autônoma.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _autonomousPlanState.value = AiTaskState.Error(e.localizedMessage ?: "Erro inesperado.")
            }
        }
    }

    fun assignCargoToTruck(truck: TruckEntity, load: CargoLoadEntity) {
        viewModelScope.launch {
            repository.assignCargoToTruck(truck, load)
                .onSuccess {
                    _snackbarMessage.value = "Carga alocada ao caminhão ${truck.plate}!"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Não foi possível alocar carga."
                }
        }
    }

    fun completeTrip(truck: TruckEntity) {
        viewModelScope.launch {
            val activeLoad = loads.value.firstOrNull {
                it.assignedTruckPlate == truck.plate && it.status == CargoStatus.IN_PROGRESS.name
            }
            repository.completeTruckTrip(truck, activeLoad)
                .onSuccess {
                    _snackbarMessage.value = "Viagem de ${truck.plate} concluída e salva no histórico."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao concluir viagem."
                }
        }
    }

    fun updateTruckGps(truck: TruckEntity, lat: Double, lng: Double) {
        viewModelScope.launch {
            repository.updateTruckGpsPosition(truck, lat, lng)
                .onSuccess {
                    _snackbarMessage.value = "Posição GPS de ${truck.plate} atualizada via sensor do aparelho."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao atualizar GPS."
                }
        }
    }

    fun setMaxProximityKm(radiusKm: Float) {
        _maxProximityKm.value = radiusKm.coerceIn(50f, 600f)
    }

    fun setAutoNotifyNearbyDrivers(enabled: Boolean) {
        _autoNotifyNearbyDrivers.value = enabled
    }

    fun notifyNearbyDriversNow() {
        viewModelScope.launch {
            val currentMatches = realTimeMatches.value
            if (currentMatches.isEmpty()) {
                _snackbarMessage.value = "Nenhum motorista com espaço livre dentro de ${_maxProximityKm.value.toInt()} km."
            } else {
                repository.notifyMatchedDrivers(currentMatches)
                    .onSuccess {
                        val distinctDrivers = currentMatches.map { it.truck.plate }.distinct().size
                        _snackbarMessage.value = "$distinctDrivers motorista(s) próximo(s) notificado(s) sobre oportunidades!"
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = err.localizedMessage ?: "Erro ao notificar motoristas."
                    }
            }
        }
    }

    fun publishNewCargoLoad(
        title: String,
        clientCompany: String,
        originCity: String,
        destinationCity: String,
        distanceKm: Int,
        weightTons: Double,
        freightValueBrl: Double,
        cargoType: String
    ) {
        viewModelScope.launch {
            repository.addCargoLoad(
                title = title,
                clientCompany = clientCompany,
                originCity = originCity,
                destinationCity = destinationCity,
                distanceKm = distanceKm,
                weightTons = weightTons,
                freightValueBrl = freightValueBrl,
                cargoType = cargoType,
                maxProximityKm = _maxProximityKm.value.toDouble(),
                notifyNearbyDrivers = _autoNotifyNearbyDrivers.value
            ).onSuccess { matches ->
                _snackbarMessage.value = if (matches.isNotEmpty() && _autoNotifyNearbyDrivers.value) {
                    "Oferta publicada! ${matches.size} motorista(s) próximo(s) com espaço livre notificado(s)."
                } else {
                    "Nova oferta de carga publicada no radar em tempo real."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao publicar oferta de carga."
            }
        }
    }

    fun generateSalesPitch(lead: SalesLeadEntity) {
        viewModelScope.launch {
            _salesPitchState.value = AiTaskState.Loading
            try {
                val emptyCount = trucks.value.count { it.status == TruckStatus.AVAILABLE_EMPTY.name }
                val res = aiRepository.generateSalesProspectPitch(lead, emptyCount)
                res.onSuccess { pitch ->
                    _salesPitchState.value = AiTaskState.Success(pitch)
                }.onFailure { err ->
                    _salesPitchState.value = AiTaskState.Error(err.localizedMessage ?: "Erro ao gerar proposta.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _salesPitchState.value = AiTaskState.Error(e.localizedMessage ?: "Erro inesperado.")
            }
        }
    }

    fun clearSalesPitch() {
        _salesPitchState.value = AiTaskState.Idle
    }

    fun advanceLeadStage(lead: SalesLeadEntity, pitchSummary: String? = null) {
        viewModelScope.launch {
            repository.advanceSalesLead(lead, pitchSummary)
                .onSuccess {
                    _snackbarMessage.value = "Pipeline de ${lead.companyName} atualizado."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao atualizar lead."
                }
        }
    }

    fun addSalesLead(
        targetType: LeadTargetType,
        companyName: String,
        sector: String,
        contactName: String,
        fleetOrTruckInfo: String,
        corridor: String,
        estimatedMonthlyBrl: Double
    ) {
        viewModelScope.launch {
            repository.addSalesLead(
                targetType = targetType,
                companyName = companyName,
                sector = sector,
                contactName = contactName,
                fleetOrTruckInfo = fleetOrTruckInfo,
                corridor = corridor,
                estimatedMonthlyBrl = estimatedMonthlyBrl
            ).onSuccess {
                _snackbarMessage.value = "Novo prospect (${targetType.badgePt}) adicionado ao funil."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao adicionar lead."
            }
        }
    }

    fun autoProspectMixedClients() {
        if (_isAutoProspecting.value) return
        viewModelScope.launch {
            _isAutoProspecting.value = true
            try {
                val corridor = profile.value?.preferredCorridor?.ifBlank { "SP ↔ PR ↔ MG" } ?: "SP ↔ PR ↔ MG"
                val existingNames = salesLeads.value.map { it.companyName }
                aiRepository.autoProspectMixedLeads(corridor, existingNames)
                    .onSuccess { drafts ->
                        var added = 0
                        drafts.forEach { d ->
                            repository.addSalesLead(
                                targetType = d.targetType,
                                companyName = d.companyName,
                                sector = d.sector,
                                contactName = d.contactName,
                                fleetOrTruckInfo = d.fleetOrTruckInfo,
                                corridor = d.corridor,
                                estimatedMonthlyBrl = d.estimatedMonthlyBrl,
                                aiPriorityScore = d.aiPriorityScore,
                                pitchSummary = d.pitchSummary
                            ).onSuccess { added++ }
                        }
                        _snackbarMessage.value = if (added > 0) {
                            "$added novos leads prospectados pela IA (Empresas e Motoristas)!"
                        } else {
                            "Nenhum novo lead salvo no momento."
                        }
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = err.localizedMessage ?: "Erro ao prospectar clientes com IA."
                    }
            } finally {
                _isAutoProspecting.value = false
            }
        }
    }

    // --- Subscriptions & Creator Revenue ---

    fun subscribeToPlan(
        plan: SubscriptionPlan,
        billingCycle: String,
        autoRenew: Boolean,
        paymentMethodSummary: String
    ) {
        val current = profile.value ?: return
        viewModelScope.launch {
            subNegRepository.subscribeOrChangePlan(
                profile = current,
                plan = plan,
                billingCycle = billingCycle,
                autoRenew = autoRenew,
                paymentMethodSummary = paymentMethodSummary
            ).onSuccess {
                _snackbarMessage.value = "Assinatura ${plan.titlePt} atualizada com sucesso!"
                repository.recordAndPushAlert(
                    title = "Assinatura ${plan.titlePt}",
                    message = "Plano atualizado (R$ ${"%.2f".format(plan.monthlyPriceBrl)}/mês). Receita sincronizada com o administrador.",
                    severity = AlertSeverity.SUCCESS
                )
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao atualizar assinatura."
            }
        }
    }

    fun adminUpdateSubscriberStatus(subscription: PlatformSubscriptionEntity, status: SubscriptionStatus) {
        viewModelScope.launch {
            subNegRepository.adminUpdateSubscriptionStatus(subscription, status)
                .onSuccess {
                    _snackbarMessage.value = "Assinatura de ${subscription.subscriberName} marcada como ${status.labelPt}."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao gerenciar assinante."
                }
        }
    }

    // --- Bilateral Freight Negotiations (Company <-> Driver) ---

    fun selectNegotiation(negotiationId: String?) {
        _selectedNegotiationId.value = negotiationId
        _negotiationAiAdviceState.value = AiTaskState.Idle
    }

    fun createNegotiation(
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
    ) {
        val current = profile.value ?: return
        viewModelScope.launch {
            subNegRepository.createNegotiation(
                profile = current,
                loadTitle = loadTitle,
                cargoType = cargoType,
                originCity = originCity,
                destinationCity = destinationCity,
                distanceKm = distanceKm,
                weightTons = weightTons,
                truckPlate = truckPlate,
                pickupWindow = pickupWindow,
                deliveryDeadline = deliveryDeadline,
                loadingToleranceHours = loadingToleranceHours,
                proposedFreightBrl = proposedFreightBrl,
                advancePaymentPct = advancePaymentPct,
                paymentTerms = paymentTerms,
                tollIncluded = tollIncluded,
                tollValueBrl = tollValueBrl,
                unloadingFeeBrl = unloadingFeeBrl,
                detentionHourlyRateBrl = detentionHourlyRateBrl,
                insuranceAndTaxPct = insuranceAndTaxPct,
                notes = notes
            ).onSuccess {
                _snackbarMessage.value = "Negociação publicada para empresas e motoristas!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao criar negociação."
            }
        }
    }

    fun submitCounterProposal(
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
    ) {
        val current = profile.value ?: return
        viewModelScope.launch {
            subNegRepository.submitCounterProposal(
                negotiation = negotiation,
                profile = current,
                actingAsRole = actingAsRole,
                pickupWindow = pickupWindow,
                deliveryDeadline = deliveryDeadline,
                loadingToleranceHours = loadingToleranceHours,
                proposedFreightBrl = proposedFreightBrl,
                advancePaymentPct = advancePaymentPct,
                paymentTerms = paymentTerms,
                tollIncluded = tollIncluded,
                tollValueBrl = tollValueBrl,
                unloadingFeeBrl = unloadingFeeBrl,
                detentionHourlyRateBrl = detentionHourlyRateBrl,
                insuranceAndTaxPct = insuranceAndTaxPct,
                notes = notes
            ).onSuccess {
                _snackbarMessage.value = "Contraproposta (${actingAsRole.labelPt}) enviada na negociação!"
                repository.recordAndPushAlert(
                    title = "Contraproposta • ${negotiation.loadTitle}",
                    message = "Frete R$ ${proposedFreightBrl.toInt()} | Coleta $pickupWindow | Pedágio R$ ${tollValueBrl.toInt()}.",
                    severity = AlertSeverity.OPPORTUNITY
                )
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao enviar contraproposta."
            }
        }
    }

    fun acceptNegotiation(negotiation: FreightNegotiationEntity, actingAsRole: AccountRole) {
        val current = profile.value ?: return
        viewModelScope.launch {
            subNegRepository.acceptNegotiation(negotiation, current, actingAsRole)
                .onSuccess {
                    _snackbarMessage.value = "Acordo fechado! Carga, horários, valores e encargos confirmados."
                    repository.recordAndPushAlert(
                        title = "Acordo Fechado • ${negotiation.originCity} → ${negotiation.destinationCity}",
                        message = "Frete R$ ${negotiation.proposedFreightBrl.toInt()} + encargos aceitos entre empresa e motorista.",
                        severity = AlertSeverity.SUCCESS
                    )
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao fechar acordo."
                }
        }
    }

    fun rejectNegotiation(negotiation: FreightNegotiationEntity, actingAsRole: AccountRole) {
        viewModelScope.launch {
            subNegRepository.rejectNegotiation(negotiation, actingAsRole)
                .onSuccess {
                    _snackbarMessage.value = "Negociação encerrada."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Erro ao encerrar negociação."
                }
        }
    }

    fun evaluateNegotiationWithAi(negotiation: FreightNegotiationEntity, actingAsRole: AccountRole) {
        viewModelScope.launch {
            _negotiationAiAdviceState.value = AiTaskState.Loading
            aiRepository.evaluateNegotiationOffer(negotiation, actingAsRole)
                .onSuccess { advice ->
                    _negotiationAiAdviceState.value = AiTaskState.Success(advice)
                }
                .onFailure { err ->
                    _negotiationAiAdviceState.value = AiTaskState.Error(
                        err.localizedMessage ?: "Erro ao consultar mediador IA."
                    )
                }
        }
    }

    fun updateProfileDetails(
        fullName: String,
        role: AccountRole,
        companyOrVehicle: String,
        documentId: String,
        preferredCorridor: String,
        twoFactorEnabled: Boolean,
        avatarUri: String?
    ) {
        val current = profile.value ?: return
        viewModelScope.launch {
            repository.updateProfile(
                current.copy(
                    fullName = fullName.trim().ifBlank { current.fullName },
                    role = role.name,
                    companyOrVehicleName = companyOrVehicle.trim().ifBlank { current.companyOrVehicleName },
                    documentId = documentId.trim().ifBlank { current.documentId },
                    preferredCorridor = preferredCorridor.trim().ifBlank { current.preferredCorridor },
                    twoFactorEnabled = twoFactorEnabled,
                    avatarUri = avatarUri
                )
            ).onSuccess {
                _snackbarMessage.value = "Perfil e preferências de segurança salvos na nuvem."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Erro ao salvar perfil."
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { repository.sessionPreferences.setDarkMode(enabled) }
    }

    fun setPushNotifications(enabled: Boolean) {
        viewModelScope.launch { repository.sessionPreferences.setPushNotifications(enabled) }
    }

    fun setAutonomousMode(enabled: Boolean) {
        viewModelScope.launch { repository.sessionPreferences.setAutonomousMode(enabled) }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch { repository.markAllAlertsRead() }
    }

    fun sendTestPushAlert() {
        viewModelScope.launch {
            repository.recordAndPushAlert(
                title = "Alerta RotaCarga • Frota Ativa",
                message = "Notificações push em tempo real ativadas para cargas, negociações, assinaturas e prospecção.",
                severity = AlertSeverity.OPPORTUNITY
            ).onSuccess {
                _snackbarMessage.value = "Notificação push de teste disparada."
            }
        }
    }
}
