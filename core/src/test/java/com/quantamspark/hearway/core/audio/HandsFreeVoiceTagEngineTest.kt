package com.quantamspark.hearway.core.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class HandsFreeVoiceTagEngineTest {

    @Test
    fun testEnglishPotholeAndSpeedBreakerParsing() {
        val potholeCmd = HandsFreeVoiceTagEngine.parseSpokenTranscript("Severe pothole in left lane near Kharar")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, potholeCmd.actionType)
        assertEquals("SEVERE_POTHOLE", potholeCmd.hazardType)
        assertEquals("Left Lane", potholeCmd.lanePosition)

        val breakerCmd = HandsFreeVoiceTagEngine.parseSpokenTranscript("Unmarked speed breaker ahead in right lane")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, breakerCmd.actionType)
        assertEquals("UNMARKED_SPEED_BREAKER", breakerCmd.hazardType)
        assertEquals("Right Lane", breakerCmd.lanePosition)
    }

    @Test
    fun testHindiHinglishParsing() {
        // "khadda" in middle lane ("beech")
        val hindiKhaddaCmd = HandsFreeVoiceTagEngine.parseSpokenTranscript("Aage bahut bada khadda hai beech me")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, hindiKhaddaCmd.actionType)
        assertEquals("SEVERE_POTHOLE", hindiKhaddaCmd.hazardType)
        assertEquals("Middle Lane", hindiKhaddaCmd.lanePosition)

        // "paani" in left lane ("baaye")
        val hindiWaterCmd = HandsFreeVoiceTagEngine.parseSpokenTranscript("Paani bhara hai baaye lane me")
        assertEquals(VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD, hindiWaterCmd.actionType)
        assertEquals("Left Lane", hindiWaterCmd.lanePosition)
    }

    @Test
    fun testConfirmationAndDismissalIntentParsing() {
        // Confirmation phrases
        val confirm1 = HandsFreeVoiceTagEngine.parseSpokenTranscript("Confirm")
        assertEquals(VoiceCommandActionType.CONFIRM_EXISTING_HAZARD, confirm1.actionType)

        val confirm2 = HandsFreeVoiceTagEngine.parseSpokenTranscript("Haan hazard still there")
        assertEquals(VoiceCommandActionType.CONFIRM_EXISTING_HAZARD, confirm2.actionType)

        // Dismissal phrase
        val dismiss = HandsFreeVoiceTagEngine.parseSpokenTranscript("Dismiss alert not there")
        assertEquals(VoiceCommandActionType.DISMISS_ALERT, dismiss.actionType)
    }
}
