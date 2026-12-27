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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** `[x, y, width, height]`, as fractions of the screen or the canvas. */
@Serializable(with = RectSerializer::class)
public data class Rect(val x: Double, val y: Double, val width: Double, val height: Double) {
    val centerX: Double get() = x + width / 2
    val centerY: Double get() = y + height / 2

    public companion object {
        public val Full: Rect = Rect(0.0, 0.0, 1.0, 1.0)
    }
}

internal object RectSerializer : KSerializer<Rect> {
    private val list = ListSerializer(Double.serializer())
    override val descriptor: SerialDescriptor = list.descriptor

    override fun deserialize(decoder: Decoder): Rect {
        val v = decoder.decodeSerializableValue(list)
        if (v.size != 4) throw SerializationException("a zone is [x, y, width, height]")
        return Rect(v[0], v[1], v[2], v[3])
    }

    override fun serialize(encoder: Encoder, value: Rect) = encoder.encodeSerializableValue(
        list,
        listOf(value.x, value.y, value.width, value.height),
    )
}

/** The name of a zone of the clip on screen, or the zone itself. */
@Serializable(with = ZoneRefSerializer::class)
public sealed interface ZoneRef {
    public data class Named(val name: String) : ZoneRef

    public data class Fixed(val rect: Rect) : ZoneRef
}

internal object ZoneRefSerializer : KSerializer<ZoneRef> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ZoneRef")

    override fun deserialize(decoder: Decoder): ZoneRef {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        return when {
            element is JsonPrimitive && element.isString -> ZoneRef.Named(element.content)

            element is JsonArray ->
                ZoneRef.Fixed(json.json.decodeFromJsonElement(RectSerializer, element))

            else -> throw SerializationException("a zone is a name or [x, y, width, height]")
        }
    }

    override fun serialize(encoder: Encoder, value: ZoneRef) = when (value) {
        is ZoneRef.Named -> encoder.encodeString(value.name)
        is ZoneRef.Fixed -> encoder.encodeSerializableValue(RectSerializer, value.rect)
    }
}

/** The name of a mark of the clip, or a second of it. */
@Serializable(with = ClipTimeSerializer::class)
public sealed interface ClipTime {
    public data class Mark(val name: String) : ClipTime

    public data class Second(val value: Double) : ClipTime

    public companion object {
        public val Zero: ClipTime = Second(0.0)
    }
}

internal object ClipTimeSerializer : KSerializer<ClipTime> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ClipTime")

    override fun deserialize(decoder: Decoder): ClipTime {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        val number = (element as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        return when {
            number != null -> ClipTime.Second(number)
            element is JsonPrimitive && element.isString -> ClipTime.Mark(element.content)
            else -> throw SerializationException("a clip time is a mark name or a second")
        }
    }

    override fun serialize(encoder: Encoder, value: ClipTime) = when (value) {
        is ClipTime.Mark -> encoder.encodeString(value.name)
        is ClipTime.Second -> encoder.encodeDouble(value.value)
    }
}
