package com.tivnox.control.session

import com.tivnox.control.protocol.Deadlines
import com.tivnox.control.protocol.DeviceState
import java.io.File
import java.time.Instant

/** Plain-text snapshot of deadlines. Not a token store. */
class FileStateStore(private val file: File) {
    fun load(): Snapshot? {
        if (!file.exists()) {
            return null
        }
        val lines = file.readLines()
        if (lines.size < 7) {
            return null
        }
        val deadlines = if (lines[1].isBlank()) {
            null
        } else {
            Deadlines(lines[1], lines[2], lines[3], lines[4])
        }
        val applied = if (lines[6].isBlank()) emptySet() else lines[6].split(",").toSet()
        return Snapshot(
            DeviceState.valueOf(lines[0]),
            deadlines,
            lines[5].ifBlank { null }?.let(Instant::parse),
            applied,
        )
    }

    fun save(snapshot: Snapshot) {
        val deadlines = snapshot.deadlines
        file.writeText(
            listOf(
                snapshot.state.name,
                deadlines?.sessionId.orEmpty(),
                deadlines?.startAt.orEmpty(),
                deadlines?.paidEndAt.orEmpty(),
                deadlines?.lockAt.orEmpty(),
                snapshot.lastServerTime?.toString().orEmpty(),
                snapshot.appliedCommandIds.joinToString(","),
            ).joinToString("\n"),
        )
    }
}
