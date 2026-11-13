package com.quantamspark.hearway.core.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FourPillarConfidenceTest {

    @Test
    fun testUnverifiedBaselineScore() {
        // Base unverified pin with 0 confirmations
        val result = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 0,
            isDevOrOsmVerified = false,
            imuJoltPings = 1,
            ghostBrakingPings = 0
        )

        // Baseline: osmBase=15 + imuScore=25 + brake=0 + crowd=0 = 40%
        assertEquals(40, result.totalConfidencePercent)
        assertFalse("Score of 40% must not be community verified (< 70%)", result.isVerified)
    }

    @Test
    fun testCommunityConsensusWithConfirmations() {
        // With 3 community driver confirmations and 2 IMU pings
        val result = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 3,
            isDevOrOsmVerified = false,
            imuJoltPings = 2,
            ghostBrakingPings = 1
        )

        // osmBase=15 + imuScore=50 + brakeScore=20 + crowdScore=45 = 130 -> coerced to 99
        assertTrue("Confidence must exceed 70% threshold", result.totalConfidencePercent >= 70)
        assertTrue("3+ driver confirmations must achieve community consensus", result.isVerified)
    }

    @Test
    fun testDevVerificationScoreBoost() {
        // Developer/OSM verified pin gets a +15% boost (30 vs 15)
        val unverified = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 1,
            isDevOrOsmVerified = false,
            imuJoltPings = 1,
            ghostBrakingPings = 0
        )

        val verified = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
            confirmationsCount = 1,
            isDevOrOsmVerified = true,
            imuJoltPings = 1,
            ghostBrakingPings = 0
        )

        assertEquals(15, verified.totalConfidencePercent - unverified.totalConfidencePercent)
        assertTrue("Max confidence score must not exceed 99%", verified.totalConfidencePercent <= 99)
    }
}
