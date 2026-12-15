package com.tivnox.control.net

import java.io.File
import java.util.UUID

/** Installation id and the paired device id. The device token is not stored here. */
class DeviceIdentity(private val directory: File) {
    val installationId: String
    var deviceId: String = ""
        private set
    var stationName: String = ""
        private set

    init {
        val installation = directory.resolve("installation.txt")
        installationId = if (installation.exists() && installation.readText().isNotBlank()) {
            installation.readText().trim()
        } else {
            UUID.randomUUID().toString().also { installation.writeText(it) }
        }
        val device = directory.resolve("device.txt")
        if (device.exists()) {
            val lines = device.readLines()
            deviceId = lines.getOrElse(0) { "" }
            stationName = lines.getOrElse(1) { "" }
        }
    }

    fun paired(id: String, name: String) {
        deviceId = id
        stationName = name
        directory.resolve("device.txt").writeText("$id\n$name")
    }

    fun clear() {
        deviceId = ""
        stationName = ""
        directory.resolve("device.txt").delete()
    }
}
