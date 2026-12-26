package com.gnuplatz.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gnuplatz.engine.AndroidGnuplotEngine
import com.gnuplatz.engine.GnuplotRequest
import com.gnuplatz.engine.PlotResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val SAMPLE_SCRIPT = """
    # Real gnuplot 6.0.5 running on this device.
    # Pinch to zoom and drag to pan the preview.
    set title "Damped oscillation"
    set xlabel "x"
    set ylabel "y"
    set grid
    set key top right
    plot sin(x) * exp(-0.2 * x) with lines lw 2 title "damped sine", \
         cos(x) * exp(-0.2 * x) with lines lw 2 dt 2 title "damped cosine"
""".trimIndent()

data class EngineUiState(
    val script: String = SAMPLE_SCRIPT,
    val running: Boolean = false,
    val result: PlotResult? = null,
)

class EngineDemoViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = AndroidGnuplotEngine(application)
    private val _state = MutableStateFlow(EngineUiState())
    val state: StateFlow<EngineUiState> = _state.asStateFlow()

    fun onScriptChange(value: String) {
        _state.update { it.copy(script = value) }
    }

    fun resetSample() {
        _state.update { it.copy(script = SAMPLE_SCRIPT) }
    }

    fun run() {
        val current = _state.value
        if (current.running) return
        _state.update { it.copy(running = true) }
        viewModelScope.launch {
            val result = engine.run(GnuplotRequest(script = current.script))
            _state.update { it.copy(running = false, result = result) }
        }
    }
}
