package app.carbpeek.server.db

import org.jooq.exception.DataAccessException
import java.sql.SQLException

internal fun Exception.sqlStateOrNull(): String? =
    when (this) {
        is DataAccessException -> sqlState()
        is SQLException -> sqlState
        else -> null
    }
