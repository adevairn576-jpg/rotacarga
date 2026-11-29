package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AccountRole
import com.example.data.model.CargoLoadEntity
import com.example.data.model.CargoStatus
import com.example.data.model.FreightNegotiationEntity
import com.example.data.model.LeadTargetType
import com.example.data.model.PlatformSubscriptionEntity
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TruckEntity
import com.example.data.model.TruckStatus
import com.example.data.model.isCreatorEmail
import com.example.data.repository.PlaceholderAiRepository
import com.example.domain.MatchmakingEngine
import com.example.security.SecurityUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("RotaCarga", appName)
    }

    @Test
    fun `password hashing and TOTP 2FA verification succeed`() {
        val salt = SecurityUtils.generateSaltHex()
        val hash = SecurityUtils.hashPassword("Frota@2026", salt)
        assertTrue(SecurityUtils.verifyPassword("Frota@2026", salt, hash))
        assertFalse(SecurityUtils.verifyPassword("WrongPass", salt, hash))

        val secret = "RCARGADRIVER2FA9"
        val backup = "RC-1234-5678"
        val now = 1_760_000_000_000L
        val code = SecurityUtils.generateTotpCode(secret, now)
        assertEquals(6, code.length)
        assertTrue(SecurityUtils.verifyTwoFactorCode(code, secret, backup, now))
        assertTrue(SecurityUtils.verifyTwoFactorCode(backup, secret, backup, now))
        assertFalse(SecurityUtils.verifyTwoFactorCode("999999", secret, backup, now))
    }

    @Test
    fun `placeholder AI repository returns clearly labeled simulated route optimization`() = runTest {
        val aiRepo = PlaceholderAiRepository()
        assertFalse(aiRepo.isCloudAiEnabled)
        val truck = TruckEntity(
            plate = "RCG-4A21",
            model = "Volvo FH 540",
            driverName = "Carlos",
            currentCity = "Curitiba - PR",
            destinationCity = "São Paulo - SP",
            lat = -25.42,
            lng = -49.27,
            speedKmh = 0,
            fuelLevelPct = 80,
            fuelEfficiencyKmL = 2.8,
            capacityTons = 30.0,
            usedCapacityTons = 0.0,
            odometerKm = 120000,
            status = TruckStatus.AVAILABLE_EMPTY.name
        )
        val result = aiRepo.optimizeRouteForTruck(truck, null).getOrThrow()
        assertTrue(result.isSimulated)
        assertTrue(result.estimatedFuelSavedLiters > 0.0)
        assertTrue(result.recommendedCorridor.contains("Simulação"))
    }

    @Test
    fun `matchmaking engine matches nearby trucks with free cargo space and excludes distant or full trucks`() {
        val nearbyEmpty = TruckEntity(
            id = "1", plate = "RCG-4A21", model = "Volvo FH", driverName = "Carlos",
            currentCity = "Curitiba - PR", destinationCity = "Aguardando Carga",
            lat = -25.4284, lng = -49.2733, speedKmh = 0, fuelLevelPct = 80,
            fuelEfficiencyKmL = 2.8, capacityTons = 32.0, usedCapacityTons = 0.0,
            odometerKm = 100000, status = TruckStatus.AVAILABLE_EMPTY.name
        )
        val nearbyPartialSpace = TruckEntity(
            id = "2", plate = "BRC-9K14", model = "Scania R", driverName = "Roberto",
            currentCity = "Joinville - SC", destinationCity = "São Paulo - SP",
            lat = -26.3045, lng = -48.8487, speedKmh = 75, fuelLevelPct = 70,
            fuelEfficiencyKmL = 3.0, capacityTons = 28.0, usedCapacityTons = 12.0,
            odometerKm = 150000, status = TruckStatus.IN_TRANSIT.name
        )
        val nearbyInsufficientSpace = TruckEntity(
            id = "3", plate = "FULL-01", model = "DAF", driverName = "André",
            currentCity = "Curitiba - PR", destinationCity = "São Paulo - SP",
            lat = -25.43, lng = -49.28, speedKmh = 60, fuelLevelPct = 60,
            fuelEfficiencyKmL = 2.9, capacityTons = 30.0, usedCapacityTons = 25.0,
            odometerKm = 200000, status = TruckStatus.IN_TRANSIT.name
        )
        val distantEmpty = TruckEntity(
            id = "4", plate = "DIST-99", model = "Actros", driverName = "Marcos",
            currentCity = "Cuiabá - MT", destinationCity = "Aguardando Carga",
            lat = -15.6014, lng = -56.0979, speedKmh = 0, fuelLevelPct = 90,
            fuelEfficiencyKmL = 2.8, capacityTons = 32.0, usedCapacityTons = 0.0,
            odometerKm = 90000, status = TruckStatus.AVAILABLE_EMPTY.name
        )

        val load = CargoLoadEntity(
            id = "10", title = "Carga Curitiba -> SP", clientCompany = "Bosch",
            originCity = "Curitiba - PR", destinationCity = "São Paulo - SP",
            originLat = -25.4284, originLng = -49.2733,
            distanceKm = 408, weightTons = 14.0, freightValueBrl = 7500.0,
            cargoType = "Paletes", aiMatchScore = 95, status = CargoStatus.OPEN.name
        )

        val matches = MatchmakingEngine.findMatchesForLoad(
            load = load,
            trucks = listOf(nearbyEmpty, nearbyPartialSpace, nearbyInsufficientSpace, distantEmpty),
            maxProximityKm = 250.0
        )

        assertEquals(2, matches.size)
        assertEquals("RCG-4A21", matches[0].truck.plate)
        assertTrue(matches[0].isEmptyTruck)
        assertEquals("BRC-9K14", matches[1].truck.plate)
        assertFalse(matches[1].isEmptyTruck)
        assertEquals(2.0, matches[1].remainingAfterLoadTons, 0.01)
    }

    @Test
    fun `creator email check and subscription revenue calculation work accurately`() {
        assertTrue(isCreatorEmail("adevairn576@gmail.com"))
        assertTrue(isCreatorEmail(" Adevairn576@GMAIL.com "))
        assertFalse(isCreatorEmail("motorista@rotacarga.com.br"))
        assertFalse(isCreatorEmail(null))

        val activeSub = PlatformSubscriptionEntity(
            userId = "u1",
            planId = SubscriptionPlan.COMPANY_FLEET.name,
            monthlyPriceBrl = 299.90,
            creatorSharePct = 100.0,
            status = SubscriptionStatus.ACTIVE.name
        )
        val canceledSub = activeSub.copy(status = SubscriptionStatus.CANCELED.name)

        assertEquals(299.90, activeSub.creatorNetRevenueBrl, 0.001)
        assertEquals(0.0, canceledSub.creatorNetRevenueBrl, 0.001)
    }

    @Test
    fun `freight negotiation charges and net payout calculations are accurate`() {
        val negotiation = FreightNegotiationEntity(
            proposedFreightBrl = 8000.0,
            tollIncluded = true,
            tollValueBrl = 450.0,
            unloadingFeeBrl = 350.0,
            insuranceAndTaxPct = 5.0
        )
        // Charges included = 450 + 350 = 800
        // Tax/Insurance = 8000 * 5% = 400
        // Net driver payout = 8000 + 800 - 400 = 8400
        // Total company cost = 8000 + 450 + 350 = 8800
        assertEquals(800.0, negotiation.chargesTotalBrl, 0.01)
        assertEquals(400.0, negotiation.estimatedTaxAndInsuranceBrl, 0.01)
        assertEquals(8400.0, negotiation.netDriverPayoutBrl, 0.01)
        assertEquals(8800.0, negotiation.totalCompanyCostBrl, 0.01)

        val tollExcluded = negotiation.copy(tollIncluded = false)
        assertEquals(350.0, tollExcluded.chargesTotalBrl, 0.01)
        assertEquals(7950.0, tollExcluded.netDriverPayoutBrl, 0.01)
    }

    @Test
    fun `placeholder AI prospects both companies and drivers and mediates freight offers`() = runTest {
        val aiRepo = PlaceholderAiRepository()
        val leads = aiRepo.autoProspectMixedLeads("SP ↔ Curitiba", emptyList()).getOrThrow()
        assertTrue(leads.any { it.targetType == LeadTargetType.COMPANY })
        assertTrue(leads.any { it.targetType == LeadTargetType.DRIVER })

        val neg = FreightNegotiationEntity(
            loadTitle = "Autopeças SP",
            distanceKm = 408,
            weightTons = 22.0,
            pickupWindow = "Amanhã 08:00",
            proposedFreightBrl = 7000.0,
            tollValueBrl = 300.0,
            unloadingFeeBrl = 250.0,
            detentionHourlyRateBrl = 80.0
        )
        val advice = aiRepo.evaluateNegotiationOffer(neg, AccountRole.DRIVER).getOrThrow()
        assertTrue(advice.isSimulated)
        assertTrue(advice.suggestedFreightBrl >= 7000.0)
        assertTrue(advice.suggestedDetentionHourlyBrl >= 80.0)
    }
}
