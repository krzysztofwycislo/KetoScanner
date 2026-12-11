package app.carbpeek.server.product.importer

internal class ImportBusyException : IllegalStateException("Another import is running")
