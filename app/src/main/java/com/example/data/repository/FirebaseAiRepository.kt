package com.example.data.repository

import android.util.Log
import com.example.data.model.AccountRole
import com.example.data.model.CargoLoadEntity
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.LeadTargetType
import com.example.data.model.SalesLeadEntity
import com.example.data.model.TruckEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.roundToInt

private const val TAG = "FirebaseAiRepository"
private const val AI_MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

class FirebaseAiRepository : AiRepository {

    override val isCloudAiEnabled: Boolean = true

    override val noticeMessage: String =
        "Conectado ao Gemini 3.8 Flash via Firebase AI Logic com proteção App Check."

    private val routeOptModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "recommendedCorridor" to Schema.string("Corredor rodoviário recomendado no Brasil"),
                "cruisingSpeedKmh" to Schema.integer("Velocidade de cruzeiro ideal em km/h entre 68 e 85"),
                "estimatedFuelSavedLiters" to Schema.double("Litros de diesel economizados"),
                "estimatedCostSavedBrl" to Schema.double("Valor economizado em reais BRL"),
                "co2ReducedKg" to Schema.double("Quilogramas de CO2 reduzidos"),
                "strategicFuelStop" to Schema.string("Posto ou quilômetro estratégico recomendado"),
                "actionSummary" to Schema.string("Plano prático em português para o motorista")
            )
        )
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val salesPitchModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "subjectLine" to Schema.string("Assunto curto e persuasivo para e-mail ou WhatsApp"),
                "pitchBody" to Schema.string("Corpo da proposta comercial em português do Brasil"),
                "estimatedConversionPct" to Schema.integer("Probabilidade estimada de conversão de 1 a 99"),
                "recommendedFollowUpHours" to Schema.integer("Prazo recomendado para follow-up em horas")
            )
        )
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val autoProspectModel by lazy {
        val leadSchema = Schema.obj(
            properties = mapOf(
                "targetType" to Schema.string("Exatamente COMPANY ou DRIVER"),
                "companyName" to Schema.string("Nome da empresa embarcadora ou nome profissional do caminhoneiro"),
                "sector" to Schema.string("Setor industrial/logístico ou categoria do transporte"),
                "contactName" to Schema.string("Nome do contato decisor ou do motorista"),
                "fleetOrTruckInfo" to Schema.string("Volume de cargas mensais da empresa ou modelo/capacidade do caminhão"),
                "corridor" to Schema.string("Corredor logístico no Brasil"),
                "estimatedMonthlyBrl" to Schema.double("Potencial mensal em reais BRL (entre 5000 e 90000)"),
                "aiPriorityScore" to Schema.integer("Score de prioridade entre 70 e 99"),
                "pitchSummary" to Schema.string("Resumo do motivo de prospecção em português")
            )
        )
        val containerSchema = Schema.obj(
            properties = mapOf(
                "leads" to Schema.array(
                    items = leadSchema,
                    description = "Lista balanceada com 2 empresas embarcadoras e 2 motoristas caminhoneiros"
                )
            )
        )
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = containerSchema
            }
        )
    }

    private val negotiationAdviceModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "suggestedFreightBrl" to Schema.double("Valor justo de frete base em BRL"),
                "suggestedTollBrl" to Schema.double("Valor justo de vale-pedágio em BRL"),
                "suggestedUnloadingFeeBrl" to Schema.double("Taxa justa de descarga/chapa em BRL"),
                "suggestedDetentionHourlyBrl" to Schema.double("Valor justo por hora parada / estadia em BRL"),
                "suggestedPickupWindow" to Schema.string("Janela sugerida de coleta e horário"),
                "fairnessSummary" to Schema.string("Análise objetiva em português cobrindo frete, horários e encargos")
            )
        )
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val fleetScanModel by lazy {
        val itemSchema = Schema.obj(
            properties = mapOf(
                "truckPlate" to Schema.string("Placa exata do caminhão"),
                "loadId" to Schema.string("ID exato da carga aberta"),
                "compatibilityScore" to Schema.integer("Score de 1 a 99"),
                "emptyKmEliminated" to Schema.integer("Quilômetros vazios evitados"),
                "reason" to Schema.string("Justificativa logística curta em português")
            )
        )
        val planSchema = Schema.obj(
            properties = mapOf(
                "summary" to Schema.string("Resumo executivo do plano autônomo em português"),
                "recommendations" to Schema.array(
                    items = itemSchema,
                    description = "Lista de pares caminhão-carga recomendados"
                )
            )
        )
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
            }
        )
    }

    override suspend fun optimizeRouteForTruck(
        truck: TruckEntity,
        assignedLoad: CargoLoadEntity?
    ): Result<RouteOptimizationResult> {
        val origin = assignedLoad?.originCity ?: truck.currentCity
        val dest = assignedLoad?.destinationCity ?: truck.destinationCity
        val distanceKm = assignedLoad?.distanceKm ?: 480
        val prompt = """
            Você é um engenheiro de operações logísticas rodoviárias no Brasil.
            Otimize a rota e o consumo de diesel para este caminhão:
            - Placa: ${truck.plate} | Modelo: ${truck.model}
            - Local atual: ${truck.currentCity} | Destino atual: ${truck.destinationCity}
            - Origem/Destino da viagem: $origin -> $dest ($distanceKm km)
            - Consumo médio atual: ${truck.fuelEfficiencyKmL} km/L | Diesel no tanque: ${truck.fuelLevelPct}%
            - Capacidade: ${truck.capacityTons}t | Espaço livre: ${truck.freeSpaceTons}t | Status: ${truck.status}
            Considere preço médio do diesel S10 R$ 6,18/L e 2,68 kg CO2 por litro economizado.
            Retorne apenas JSON válido conforme o schema.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                routeOptModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("O modelo retornou resposta vazia.")
            val json = JSONObject(jsonText)
            Result.success(
                RouteOptimizationResult(
                    truckPlate = truck.plate,
                    recommendedCorridor = json.getString("recommendedCorridor"),
                    cruisingSpeedKmh = json.optInt("cruisingSpeedKmh", 78).coerceIn(60, 90),
                    estimatedFuelSavedLiters = ((json.optDouble("estimatedFuelSavedLiters", 18.0)) * 10.0).roundToInt() / 10.0,
                    estimatedCostSavedBrl = ((json.optDouble("estimatedCostSavedBrl", 110.0)) * 100.0).roundToInt() / 100.0,
                    co2ReducedKg = ((json.optDouble("co2ReducedKg", 48.0)) * 10.0).roundToInt() / 10.0,
                    strategicFuelStop = json.getString("strategicFuelStop"),
                    actionSummary = json.getString("actionSummary"),
                    isSimulated = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Route optimization timed out", e)
            Result.failure(Exception("Tempo limite excedido ao consultar o Gemini (60s). Tente novamente.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Route optimization failed", e)
            Result.failure(e)
        }
    }

    override suspend fun generateSalesProspectPitch(
        lead: SalesLeadEntity,
        emptyTrucksCount: Int
    ): Result<SalesPitchResult> {
        val isDriver = lead.targetType == LeadTargetType.DRIVER.name
        val prompt = if (isDriver) {
            """
                Você é o gerente de expansão da plataforma RotaCarga no Brasil, prospectando motoristas caminhoneiros para assinarem o Plano Motorista Pro e negociarem cargas diretas sem voltar vazios.
                Crie uma abordagem personalizada em português para:
                - Motorista: ${lead.contactName} (${lead.companyName})
                - Equipamento: ${lead.fleetOrTruckInfo} | Categoria: ${lead.sector}
                - Corredor principal: ${lead.corridor}
                - Potencial mensal estimado em fretes: R$ ${lead.estimatedMonthlyBrl.toInt()}
                Destaque: alertas de cargas próximas com espaço livre, negociação direta de horários/valores/pedágio/estadia com empresas e assinatura mensal transparente sem taxas abusivas.
                Retorne apenas JSON válido conforme o schema.
            """.trimIndent()
        } else {
            """
                Você é o gerente comercial autônomo da plataforma RotaCarga no Brasil, prospectando empresas embarcadoras para fecharem fretes e assinarem o Plano Empresa Frota.
                Crie uma proposta comercial persuasiva em português para:
                - Empresa: ${lead.companyName} (Setor: ${lead.sector})
                - Contato: ${lead.contactName} | Demanda: ${lead.fleetOrTruckInfo}
                - Corredor logístico: ${lead.corridor}
                - Potencial mensal estimado: R$ ${lead.estimatedMonthlyBrl.toInt()}
                - Caminhões disponíveis imediatamente na rede: ${emptyTrucksCount.coerceAtLeast(1)}
                Destaque eliminação de frete vazio, rastreamento em tempo real, negociação direta de horários/valores/encargos com motoristas verificados e assinatura previsível.
                Retorne apenas JSON válido conforme o schema.
            """.trimIndent()
        }

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                salesPitchModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("O modelo retornou resposta vazia.")
            val json = JSONObject(jsonText)
            Result.success(
                SalesPitchResult(
                    companyName = lead.companyName,
                    targetType = lead.targetType,
                    subjectLine = json.getString("subjectLine"),
                    pitchBody = json.getString("pitchBody"),
                    estimatedConversionPct = json.optInt("estimatedConversionPct", 84).coerceIn(1, 99),
                    recommendedFollowUpHours = json.optInt("recommendedFollowUpHours", 4).coerceIn(1, 72),
                    isSimulated = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Sales pitch generation timed out", e)
            Result.failure(Exception("Tempo limite excedido ao gerar proposta com Gemini.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Sales pitch generation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun autoProspectMixedLeads(
        corridor: String,
        existingNames: List<String>
    ): Result<List<ProspectedLeadDraft>> {
        val prompt = """
            Você é o motor de prospecção autônoma da plataforma RotaCarga no Brasil.
            Gere 4 novos leads reais plausíveis para prospecção comercial no corredor "$corridor":
            - 2 leads com targetType = "COMPANY" (empresas embarcadoras de indústria, agronegócio ou varejo que precisam de fretes e assinatura Empresa Frota).
            - 2 leads com targetType = "DRIVER" (motoristas autônomos ou agregados com caminhão próprio interessados em cargas de retorno e assinatura Motorista Pro).
            Não repita nenhum destes nomes já cadastrados: ${existingNames.joinToString(", ")}.
            Retorne apenas JSON válido conforme o schema.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                autoProspectModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("O modelo retornou resposta vazia.")
            val json = JSONObject(jsonText)
            val arr = json.optJSONArray("leads")
            val drafts = mutableListOf<ProspectedLeadDraft>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val rawType = item.optString("targetType", "COMPANY").uppercase()
                    val targetType = if (rawType == "DRIVER") LeadTargetType.DRIVER else LeadTargetType.COMPANY
                    drafts.add(
                        ProspectedLeadDraft(
                            targetType = targetType,
                            companyName = item.optString("companyName").ifBlank { "Cliente RotaCarga" }.take(120),
                            sector = item.optString("sector").ifBlank { if (targetType == LeadTargetType.DRIVER) "Transporte Rodoviário" else "Logística" }.take(80),
                            contactName = item.optString("contactName").ifBlank { "Contato Principal" }.take(80),
                            fleetOrTruckInfo = item.optString("fleetOrTruckInfo").ifBlank { if (targetType == LeadTargetType.DRIVER) "Carreta 30t" else "10 fretes/mês" }.take(140),
                            corridor = item.optString("corridor").ifBlank { corridor }.take(120),
                            estimatedMonthlyBrl = item.optDouble("estimatedMonthlyBrl", 24000.0).coerceIn(1000.0, 500000.0),
                            aiPriorityScore = item.optInt("aiPriorityScore", 88).coerceIn(50, 99),
                            pitchSummary = item.optString("pitchSummary").ifBlank { "Lead qualificado automaticamente pelo Gemini." }.take(450)
                        )
                    )
                }
            }
            Result.success(drafts)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Auto prospection timed out", e)
            Result.failure(Exception("Tempo limite excedido ao prospectar clientes com Gemini.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Auto prospection failed", e)
            Result.failure(e)
        }
    }

    override suspend fun evaluateNegotiationOffer(
        negotiation: FreightNegotiationEntity,
        counterpartyRole: AccountRole
    ): Result<NegotiationAiAdvice> {
        val roleLabel = if (counterpartyRole == AccountRole.DRIVER) "Motorista / Caminhoneiro" else "Empresa Embarcadora"
        val prompt = """
            Você é um mediador especialista em fretes rodoviários no Brasil (tabela ANTT, pedágio, estadia e encargos).
            Avalie esta negociação sob a ótica de "$roleLabel" preparando uma contraproposta equilibrada:
            - Carga: ${negotiation.loadTitle} (${negotiation.cargoType}, ${negotiation.weightTons}t)
            - Rota: ${negotiation.originCity} -> ${negotiation.destinationCity} (${negotiation.distanceKm} km)
            - Janela de coleta atual: ${negotiation.pickupWindow} | Prazo entrega: ${negotiation.deliveryDeadline} | Tolerância: ${negotiation.loadingToleranceHours}h
            - Frete base atual: R$ ${negotiation.proposedFreightBrl} | Adiantamento: ${negotiation.advancePaymentPct}% (${negotiation.paymentTerms})
            - Encargos atuais: Vale-pedágio incluso=${negotiation.tollIncluded} (R$ ${negotiation.tollValueBrl}), Descarga/chapa R$ ${negotiation.unloadingFeeBrl}, Estadia/hora R$ ${negotiation.detentionHourlyRateBrl}, Seguro/encargos ${negotiation.insuranceAndTaxPct}%
            Sugira valores justos e viáveis para fechar acordo rápido entre empresa e motorista.
            Retorne apenas JSON válido conforme o schema.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                negotiationAdviceModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("O modelo retornou resposta vazia.")
            val json = JSONObject(jsonText)
            Result.success(
                NegotiationAiAdvice(
                    suggestedFreightBrl = json.optDouble("suggestedFreightBrl", negotiation.proposedFreightBrl)
                        .coerceIn(100.0, 5_000_000.0),
                    suggestedTollBrl = json.optDouble("suggestedTollBrl", negotiation.tollValueBrl)
                        .coerceIn(0.0, 50_000.0),
                    suggestedUnloadingFeeBrl = json.optDouble("suggestedUnloadingFeeBrl", negotiation.unloadingFeeBrl)
                        .coerceIn(0.0, 50_000.0),
                    suggestedDetentionHourlyBrl = json.optDouble("suggestedDetentionHourlyBrl", negotiation.detentionHourlyRateBrl)
                        .coerceIn(0.0, 5_000.0),
                    suggestedPickupWindow = json.optString("suggestedPickupWindow", negotiation.pickupWindow)
                        .ifBlank { negotiation.pickupWindow }.take(80),
                    fairnessSummary = json.optString("fairnessSummary", "Proposta equilibrada com foco em acordo rápido.")
                        .take(360),
                    isSimulated = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Negotiation evaluation timed out", e)
            Result.failure(Exception("Tempo limite excedido ao avaliar negociação com Gemini.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Negotiation evaluation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun runAutonomousFleetScan(
        trucks: List<TruckEntity>,
        openLoads: List<CargoLoadEntity>
    ): Result<AutonomousDispatchPlan> {
        if (trucks.isEmpty() || openLoads.isEmpty()) {
            return Result.success(
                AutonomousDispatchPlan(
                    matches = emptyList(),
                    totalPotentialRevenueBrl = 0.0,
                    totalDieselSavedBrl = 0.0,
                    summary = "Não há caminhões elegíveis ou cargas abertas para alocação neste momento.",
                    isSimulated = false
                )
            )
        }

        val trucksSummary = trucks.joinToString("\n") { t ->
            "- Placa=${t.plate}, Status=${t.status}, Cidade=${t.currentCity}, Destino=${t.destinationCity}, Livre=${"%.1f".format(t.freeSpaceTons)}t/${t.capacityTons}t, Km/L=${t.fuelEfficiencyKmL}"
        }
        val loadsSummary = openLoads.joinToString("\n") { l ->
            "- ID=${l.id}, Titulo=${l.title}, Origem=${l.originCity}, Destino=${l.destinationCity}, Peso=${l.weightTons}t, Km=${l.distanceKm}, Frete=R$${l.freightValueBrl.toInt()}"
        }

        val prompt = """
            Você é o sistema operacional autônomo de despacho da RotaCarga.
            Faça o melhor pareamento entre os caminhões com espaço livre/vazios e as cargas abertas para zerar viagens sem carga e maximizar receita e economia de diesel.
            Regras obrigatórias: use apenas placas e IDs exatos listados abaixo, respeitando Livre >= Peso da carga.
            Caminhões:
            $trucksSummary

            Cargas abertas:
            $loadsSummary

            Retorne apenas JSON válido conforme o schema.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                fleetScanModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("O modelo retornou resposta vazia.")
            val json = JSONObject(jsonText)
            val recs = json.optJSONArray("recommendations")
            val truckByPlate = trucks.associateBy { it.plate }
            val loadById = openLoads.associateBy { it.id }

            val matches = mutableListOf<AutonomousScanMatch>()
            val usedLoads = mutableSetOf<String>()
            if (recs != null) {
                for (i in 0 until recs.length()) {
                    val item = recs.optJSONObject(i) ?: continue
                    val plate = item.optString("truckPlate")
                    val loadId = item.optString("loadId")
                    val truck = truckByPlate[plate] ?: continue
                    val load = loadById[loadId] ?: continue
                    if (!usedLoads.add(load.id)) continue
                    if (truck.freeSpaceTons + 0.01 < load.weightTons) continue

                    val emptyKm = item.optInt("emptyKmEliminated", load.distanceKm).coerceAtLeast(50)
                    val dieselSavedBrl = (emptyKm / truck.fuelEfficiencyKmL.coerceAtLeast(2.0)) * 0.16 * 6.18
                    matches.add(
                        AutonomousScanMatch(
                            truck = truck,
                            load = load,
                            compatibilityScore = item.optInt("compatibilityScore", 90).coerceIn(1, 99),
                            emptyKmEliminated = emptyKm,
                            netGainBrl = load.freightValueBrl + dieselSavedBrl,
                            reason = item.optString("reason", "Match otimizado pelo Gemini 3.8 Flash.")
                        )
                    )
                }
            }

            val totalRevenue = matches.sumOf { it.load.freightValueBrl }
            val totalDieselSaved = matches.sumOf { (it.emptyKmEliminated / it.truck.fuelEfficiencyKmL.coerceAtLeast(2.0)) * 0.16 * 6.18 }

            Result.success(
                AutonomousDispatchPlan(
                    matches = matches,
                    totalPotentialRevenueBrl = totalRevenue,
                    totalDieselSavedBrl = ((totalDieselSaved) * 100.0).roundToInt() / 100.0,
                    summary = json.optString("summary", "Plano autônomo gerado pelo Gemini."),
                    isSimulated = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Autonomous scan timed out", e)
            Result.failure(Exception("Tempo limite excedido ao executar varredura com Gemini.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Autonomous scan failed", e)
            Result.failure(e)
        }
    }
}
