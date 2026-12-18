package com.tivnox.control.protocol

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class Envelope(
    val v: Int,
    val type: String,
    val id: String,
    val ts: String,
    val payload: JsonObject,
)

@Serializable
data class Deadlines(
    val sessionId: String,
    val startAt: String,
    val paidEndAt: String,
    val lockAt: String,
    val countdownSeconds: Int = 3,
    val finalWarningSeconds: Int = 60,
)

enum class DeviceState {
    LOCKED,
    RELEASED,
    STARTING,
    RUNNING,
    GRACE,
    EXPIRED,
}

enum class ApplyResult {
    APPLIED,
    REJECTED,
}
