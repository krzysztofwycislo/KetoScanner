package app.carbpeek.shared.contract

object ApiPaths {
    const val API_VERSION = 1
    const val HEALTH = "/health"
    const val V1 = "/v1"
    const val META = "$V1/meta"
    const val PRODUCTS = "$V1/products"
    const val REPORTS = "$V1/reports"

    fun product(barcode: String): String = "$PRODUCTS/$barcode"
}
