package com.imageshare.app.diagnostics

import dev.tracebox.api.*

internal class RecordingLogger : TraceboxLogger {
    data class Measurement(val template: String, val outcomes: MutableList<String> = mutableListOf())
    val measurements = mutableListOf<Measurement>()
    val errors = mutableListOf<Throwable>()
    val messages = mutableListOf<String>()

    override fun isEnabled(level: LogLevel, category: LogCategory) = true
    override fun log(level: LogLevel, template: LogTemplate, vararg arguments: LogArgument) {
        var message = template.value
        arguments.forEach { message = message.replaceFirst("{}", PrivacyConfiguration.defaults().render(it).text) }
        messages += message
    }
    override fun error(throwable: Throwable, template: LogTemplate, vararg arguments: LogArgument) {
        errors += throwable
        log(LogLevel.ERROR, template, *arguments)
    }
    override fun performanceStart(template: LogTemplate, vararg arguments: LogArgument): PerformanceMeasurement {
        log(LogLevel.DEBUG, template, *arguments)
        val record = Measurement(template.value).also { measurements += it }
        return object : PerformanceMeasurement {
            override fun success() { record.outcomes += "success" }
            override fun failure() { record.outcomes += "failure" }
            override fun cancelled() { record.outcomes += "cancelled" }
        }
    }
    override fun performanceEvent(template: LogTemplate, vararg arguments: LogArgument) {
        log(LogLevel.DEBUG, template, *arguments)
    }
}
