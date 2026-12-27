package com.gnuplatz.ui.playground

import com.gnuplatz.engine.EngineErrorKind

/** Short, learner-facing label for an engine failure category. */
fun EngineErrorKind.label(): String = when (this) {
    EngineErrorKind.INVALID_INPUT -> "Check input"
    EngineErrorKind.SANDBOX -> "Sandbox blocked"
    EngineErrorKind.SCRIPT -> "Script error"
    EngineErrorKind.DATA -> "Data error"
    EngineErrorKind.TIMEOUT -> "Time limit"
    EngineErrorKind.OUTPUT_TOO_LARGE -> "Output limit"
    EngineErrorKind.MEMORY -> "Memory limit"
    EngineErrorKind.LOG_LIMIT -> "Console limit"
    EngineErrorKind.UNAVAILABLE -> "Engine unavailable"
    EngineErrorKind.INTERNAL -> "Engine error"
}
