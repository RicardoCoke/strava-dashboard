package app.stravadashboard.testsupport

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

/** Everything logged while [block] runs, messages and exception messages joined by newlines. */
fun captureLogs(block: () -> Unit): String {
    val appender = ListAppender<ILoggingEvent>().apply { start() }
    val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    root.addAppender(appender)
    try {
        block()
    } finally {
        root.detachAppender(appender)
    }
    return appender.list.joinToString("\n") { it.formattedMessage + (it.throwableProxy?.message ?: "") }
}
