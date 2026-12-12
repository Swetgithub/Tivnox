package com.tivnox.control

import com.tivnox.control.protocol.Envelope
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProtocolContractTest {
    private val json = Json { ignoreUnknownKeys = false }
    private val root: Path = Path.of("..", "..", "contracts", "device-protocol", "v1")

    @Test
    fun examplesMatchTheEnvelope() {
        val schema = Files.readString(root.resolve("envelope.schema.json"))
        assertTrue(schema.contains("\"additionalProperties\": false"))
        val examples = Files.list(root.resolve("examples")).use { stream ->
            stream.filter { it.toString().endsWith(".json") }.toList()
        }
        assertTrue(examples.isNotEmpty())
        for (example in examples) {
            val envelope = json.decodeFromString(Envelope.serializer(), Files.readString(example))
            assertEquals(1, envelope.v, example.fileName.toString())
            assertTrue(envelope.type.isNotBlank(), example.fileName.toString())
            assertTrue(envelope.id.isNotBlank(), example.fileName.toString())
            assertTrue(envelope.ts.isNotBlank(), example.fileName.toString())
        }
    }
}
