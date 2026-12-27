package dev.ribod.storestudio.video.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder

/** A named part of the screen of a clip: always the same, or one that moves with its element. */
@Serializable(with = ZoneSerializer::class)
public data class Zone(val keys: List<ZoneKey>) {
    public constructor(rect: Rect) : this(listOf(ZoneKey(0.0, rect)))

    /** Where it is at a [second] of the clip, or the last place it had. */
    public fun at(second: Double): Rect {
        val next = keys.binarySearch { if (it.second <= second + 1e-6) -1 else 1 }
        return keys[(-next - 2).coerceAtLeast(0)].rect
    }
}

/** The zone is at [rect] from [second] until the next key. */
public data class ZoneKey(val second: Double, val rect: Rect)

/** `[x, y, width, height]`, or a list of `[second, x, y, width, height]`. */
internal object ZoneSerializer : KSerializer<Zone> {
    private val keys = ListSerializer(ListSerializer(Double.serializer()))
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Zone")

    override fun deserialize(decoder: Decoder): Zone {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        if ((element as? JsonArray)?.firstOrNull() !is JsonArray) {
            return Zone(json.json.decodeFromJsonElement(RectSerializer, element))
        }
        return Zone(
            json.json.decodeFromJsonElement(keys, element).map {
                if (it.size != 5) {
                    throw SerializationException("a moving zone is [second, x, y, width, height]")
                }
                ZoneKey(it[0], Rect(it[1], it[2], it[3], it[4]))
            }.sortedBy { it.second },
        )
    }

    override fun serialize(encoder: Encoder, value: Zone) {
        val still = value.keys.singleOrNull()?.takeIf { it.second == 0.0 }
        if (still != null) return encoder.encodeSerializableValue(RectSerializer, still.rect)
        encoder.encodeSerializableValue(
            keys,
            value.keys.map {
                listOf(it.second, it.rect.x, it.rect.y, it.rect.width, it.rect.height)
            },
        )
    }
}
