package dev.ribod.storestudio.video.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject

/** One value for everybody, or one value per locale (`{ "es-419": …, "en-US": … }`). */
@Serializable(with = LocalizedSerializer::class)
public data class Localized<T>(val shared: T? = null, val byLocale: Map<String, T> = emptyMap()) {
    /**
     * The value for [locale]. Without one it takes, in order: the plain language, another region
     * of the same language, the first of [fallbacks], and whatever there is.
     */
    public fun resolve(locale: String, fallbacks: List<String> = emptyList()): T {
        shared?.let { return it }
        byLocale[locale]?.let { return it }
        val language = locale.substringBefore('-')
        byLocale[language]?.let { return it }
        byLocale.entries.firstOrNull { it.key.substringBefore('-') == language }
            ?.let { return it.value }
        fallbacks.firstNotNullOfOrNull { byLocale[it] }?.let { return it }
        return byLocale.values.first()
    }

    public fun isMissing(locale: String): Boolean = shared == null && locale !in byLocale
}

internal class LocalizedSerializer<T>(private val value: KSerializer<T>) :
    KSerializer<Localized<T>> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("Localized", value.descriptor)

    override fun deserialize(decoder: Decoder): Localized<T> {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        if (element !is JsonObject) {
            return Localized(shared = json.json.decodeFromJsonElement(value, element))
        }
        if (element.isEmpty()) throw SerializationException("needs a value for some locale")
        return Localized(
            byLocale = element.mapValues { json.json.decodeFromJsonElement(value, it.value) },
        )
    }

    override fun serialize(encoder: Encoder, value: Localized<T>) {
        val json = encoder as JsonEncoder
        val shared = value.shared
        json.encodeJsonElement(
            if (shared != null) {
                json.json.encodeToJsonElement(this.value, shared)
            } else {
                JsonObject(
                    value.byLocale.mapValues {
                        json.json.encodeToJsonElement(this.value, it.value)
                    },
                )
            },
        )
    }
}
