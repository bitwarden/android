package com.bitwarden.core.data.serializer

import com.bitwarden.core.data.util.decodeFromJsonElementForResult
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import timber.log.Timber

/**
 * A [KSerializer] for parsing lists of items and allows for the individual items in the array
 * to fail when deserialize without returning an error. If any number of items fail to be parsed,
 * they are removed from the list.
 *
 * Items are read from the decoder one at a time, so only a single item's [JsonElement] tree is
 * held in memory at once. This keeps memory usage low when parsing very large lists.
 */
class SafeListSerializer<T>(
    private val innerSerializer: KSerializer<T>,
) : KSerializer<List<T>> {
    private val listSerializer: KSerializer<List<T>> = ListSerializer(innerSerializer)
    override val descriptor: SerialDescriptor = listSerializer.descriptor

    override fun serialize(
        encoder: Encoder,
        value: List<T>,
    ): Unit = listSerializer.serialize(encoder, value)

    override fun deserialize(
        decoder: Decoder,
    ): List<T> {
        val json = (decoder as JsonDecoder).json
        return decoder.decodeStructure(descriptor) {
            buildList {
                while (true) {
                    val index = decodeElementIndex(descriptor)
                    if (index == CompositeDecoder.DECODE_DONE) break
                    val element = decodeSerializableElement(
                        descriptor = descriptor,
                        index = index,
                        deserializer = JsonElement.serializer(),
                    )
                    json
                        .decodeFromJsonElementForResult(
                            deserializer = innerSerializer,
                            element = element,
                        )
                        // Skip null items, matching the previous mapNotNull behavior.
                        .onSuccess { item -> if (item != null) add(item) }
                        .onFailure { Timber.w(it, "Failed to deserialize element in list") }
                }
            }
        }
    }
}
