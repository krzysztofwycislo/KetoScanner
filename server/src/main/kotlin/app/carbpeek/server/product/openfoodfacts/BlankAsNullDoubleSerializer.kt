package app.carbpeek.server.product.openfoodfacts

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

internal object BlankAsNullDoubleSerializer : KSerializer<Double?> {
    override val descriptor: SerialDescriptor = Double.serializer().nullable.descriptor

    override fun deserialize(decoder: Decoder): Double? {
        val jsonDecoder = decoder as? JsonDecoder ?: throw SerializationException("Expected JSON input")
        return jsonDecoder.decodeJsonElement().toDoubleOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(
        encoder: Encoder,
        value: Double?,
    ) {
        if (value == null) {
            encoder.encodeNull()
        } else {
            encoder.encodeDouble(value)
        }
    }
}

private fun JsonElement.toDoubleOrNull(): Double? =
    when {
        this is JsonNull -> null
        this is JsonPrimitive && isString && content.isBlank() -> null
        this is JsonPrimitive -> content.toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw notANumber()
        else -> throw notANumber()
    }

private fun notANumber(): SerializationException = SerializationException("Expected a number or an empty text")
