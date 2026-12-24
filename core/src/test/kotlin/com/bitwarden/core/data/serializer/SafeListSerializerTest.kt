package com.bitwarden.core.data.serializer

import com.bitwarden.core.di.CoreModule
import io.mockk.mockk
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SafeListSerializerTest {
    private val json = CoreModule.providesJson(buildInfoManager = mockk(relaxed = true))

    @Test
    fun `deserializes JSON successfully with invalid items`() {
        assertEquals(
            TestClass(data = listOf(TestClass.InnerTestClass(string = "test"))),
            json.decodeFromString<TestClass>(
                """
                {
                  "data": [
                    { "string": "test" },
                    { "string": null }
                  ]
                }
                """,
            ),
        )
    }

    @Test
    fun `deserializes JSON successfully with null list`() {
        assertEquals(
            TestClass(data = null),
            json.decodeFromString<TestClass>(
                """
                {
                  "data": null
                }
                """,
            ),
        )
    }

    @Test
    fun `deserializes JSON successfully with empty list`() {
        assertEquals(
            TestClass(data = emptyList()),
            json.decodeFromString<TestClass>(
                """
                {
                  "data": []
                }
                """,
            ),
        )
    }

    @Test
    fun `deserializes JSON successfully with all invalid items`() {
        assertEquals(
            TestClass(data = emptyList()),
            json.decodeFromString<TestClass>(
                """
                {
                  "data": [
                    { "string": null },
                    { "other": "value" },
                    "notAnObject"
                  ]
                }
                """,
            ),
        )
    }

    @Test
    fun `deserializes JSON successfully preserving order of valid items`() {
        assertEquals(
            TestClass(
                data = listOf(
                    TestClass.InnerTestClass(string = "first"),
                    TestClass.InnerTestClass(string = "second"),
                    TestClass.InnerTestClass(string = "third"),
                ),
            ),
            json.decodeFromString<TestClass>(
                """
                {
                  "data": [
                    { "string": "first" },
                    { "string": null },
                    { "string": "second" },
                    { "string": "third" }
                  ]
                }
                """,
            ),
        )
    }

    @Test
    fun `deserializes JsonElement successfully with invalid items`() {
        assertEquals(
            TestClass(data = listOf(TestClass.InnerTestClass(string = "test"))),
            json.decodeFromJsonElement(
                deserializer = TestClass.serializer(),
                element = buildJsonObject {
                    putJsonArray(key = "data") {
                        addJsonObject { put(key = "string", value = "test") }
                        addJsonObject { put(key = "other", value = "value") }
                    }
                },
            ),
        )
    }

    @Test
    fun `deserializes JSON successfully dropping null items`() {
        assertEquals(
            NullableItemsTestClass(data = listOf("a", "b")),
            json.decodeFromString<NullableItemsTestClass>(
                """
                {
                  "data": ["a", null, "b"]
                }
                """,
            ),
        )
    }

    @Test
    fun `deserialize decodes items one at a time before reading the rest of the list`() {
        val recordingSerializer = RecordingStringSerializer()

        // The second item is malformed, so parsing the list fails partway through.
        assertThrows<SerializationException> {
            json.decodeFromString(
                deserializer = SafeListSerializer(recordingSerializer),
                string = """["first", }""",
            )
        }

        // The first item was decoded before the malformed second item was reached, which
        // would not happen if the whole list were parsed into a tree up front.
        assertEquals(listOf("first"), recordingSerializer.decodedValues)
    }

    @Test
    fun `serialized JSON successfully`() {
        assertEquals(
            buildJsonObject {
                putJsonArray(key = "data") {
                    addJsonObject {
                        put(key = "string", value = "test")
                    }
                }
            },
            json.encodeToJsonElement(
                serializer = TestClass.serializer(),
                value = TestClass(data = listOf(TestClass.InnerTestClass(string = "test"))),
            ),
        )
    }
}

@Serializable
private data class TestClass(
    @Serializable(with = SafeListSerializer::class)
    @SerialName("data")
    val data: List<InnerTestClass>?,
) {
    @Serializable
    data class InnerTestClass(
        @SerialName("string")
        val string: String,
    )
}

@Serializable
private data class NullableItemsTestClass(
    @Serializable(with = SafeListSerializer::class)
    @SerialName("data")
    val data: List<String?>?,
)

/**
 * A [KSerializer] for [String] values that records every value it decodes.
 */
private class RecordingStringSerializer : KSerializer<String> {
    val decodedValues: MutableList<String> = mutableListOf()

    override val descriptor: SerialDescriptor = String.serializer().descriptor

    override fun serialize(encoder: Encoder, value: String): Unit = encoder.encodeString(value)

    override fun deserialize(decoder: Decoder): String =
        decoder.decodeString().also { decodedValues.add(it) }
}
