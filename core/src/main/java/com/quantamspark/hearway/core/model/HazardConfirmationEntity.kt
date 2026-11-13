package com.quantamspark.hearway.core.model

import androidx.room.Entity
import androidx.room.Index

/**
 * Anti-spoofing table preventing a single user/device from spamming '+1 Confirm'
 * on the same road hazard. Unique on (hazardId, deviceHash).
 */
@Entity(
    tableName = "hazard_confirmations",
    primaryKeys = ["hazardId", "deviceHash"],
    indices = [
        Index(value = ["hazardId", "deviceHash"], unique = true)
    ]
)
data class HazardConfirmationEntity(
    val hazardId: String,
    val deviceHash: String,
    val confirmedAtEpoch: Long = System.currentTimeMillis()
)
