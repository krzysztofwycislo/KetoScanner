package app.carbpeek.server

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

internal class LogRecorder : AutoCloseable {
    private val root = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
    private val appender = ListAppender<ILoggingEvent>().apply { start() }

    init {
        root.addAppender(appender)
    }

    fun text(): String =
        appender.list.toList().joinToString(separator = "\n") { event ->
            "${event.formattedMessage} ${event.mdcPropertyMap} ${ThrowableProxyUtil.asString(event.throwableProxy)}"
        }

    override fun close() {
        root.detachAppender(appender)
    }
}
