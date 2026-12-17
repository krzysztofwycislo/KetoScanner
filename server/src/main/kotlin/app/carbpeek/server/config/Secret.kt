package app.carbpeek.server.config

@JvmInline
value class Secret(
    val value: String,
) {
    override fun toString(): String = "***"
}
