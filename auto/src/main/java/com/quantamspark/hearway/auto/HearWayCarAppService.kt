package com.quantamspark.hearway.auto

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.quantamspark.hearway.core.location.HearWayLocationForegroundService

class HearWayCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        }
    }

    override fun onCreateSession(): Session {
        return object : Session() {
            override fun onCreateScreen(intent: Intent): Screen {
                // Ensure the hardware GPS Foreground Sentinel is running when connected to a car
                try {
                    HearWayLocationForegroundService.startService(carContext)
                } catch (_: Exception) {
                    // Fallback if location permissions are not yet granted on phone
                }
                return HearWayCarScreen(carContext)
            }
        }
    }
}
