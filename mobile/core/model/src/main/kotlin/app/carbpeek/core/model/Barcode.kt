package app.carbpeek.core.model

import kotlin.jvm.JvmInline

/** Product barcode as scanned or typed. It is not validated. */
@JvmInline
value class Barcode(val value: String)

private const val SHORT_LENGTH = 8
private const val STANDARD_LENGTH = 13

fun Barcode.normalized(): Barcode {
    val digits = value.filter { it in '0'..'9' }.trimStart('0')
    return when {
        digits.isEmpty() -> this
        digits.length <= SHORT_LENGTH -> Barcode(digits.padStart(length = SHORT_LENGTH, padChar = '0'))
        else -> Barcode(digits.padStart(length = STANDARD_LENGTH, padChar = '0'))
    }
}
