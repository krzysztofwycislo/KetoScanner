package app.carbpeek.server.product.importer

internal data class ImportCounts(
    val linesRead: Long = 0,
    val malformed: Long = 0,
    val notFood: Long = 0,
    val invalidBarcode: Long = 0,
    val outsideMarket: Long = 0,
    val duplicates: Long = 0,
    val selected: Long = 0,
    val selectedWithMacros: Long = 0,
    val saved: Long = 0,
    val removed: Long = 0,
) {
    operator fun plus(other: ImportCounts): ImportCounts =
        ImportCounts(
            linesRead = linesRead + other.linesRead,
            malformed = malformed + other.malformed,
            notFood = notFood + other.notFood,
            invalidBarcode = invalidBarcode + other.invalidBarcode,
            outsideMarket = outsideMarket + other.outsideMarket,
            duplicates = duplicates + other.duplicates,
            selected = selected + other.selected,
            selectedWithMacros = selectedWithMacros + other.selectedWithMacros,
            saved = saved + other.saved,
            removed = removed + other.removed,
        )
}
