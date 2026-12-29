package com.gnuplatz.content

import java.util.Locale

/**
 * Offline "AI Write" helper inspired by the reference app. It never calls a
 * network service: a short prompt is matched against the bundled, engine-tested
 * examples and the closest template is loaded as an ordinary undoable script.
 */
object OfflineAiWriter {
    private val promptRoutes = listOf(
        "damped" to "damped-oscillation",
        "oscillat" to "damped-oscillation",
        "sine" to "sine-cosine",
        "cosine" to "sine-cosine",
        "wave" to "sine-cosine",
        "trig" to "sine-cosine",
        "style" to "quick-styles",
        "line" to "quick-styles",
        "point" to "quick-styles",
        "impulse" to "quick-styles",
        "fill" to "filled-curves",
        "area" to "filled-curves",
        "shade" to "filled-curves",
        "log" to "log-scale",
        "semilog" to "log-scale",
        "exponential" to "log-scale",
        "polar" to "polar-rose",
        "rose" to "polar-rose",
        "lissajous" to "lissajous",
        "parametric" to "lissajous",
        "piecewise" to "piecewise-steps",
        "step" to "piecewise-steps",
        "error" to "data-errorbars",
        "fit" to "data-linear-fit",
        "regression" to "data-linear-fit",
        "scatter" to "data-linear-fit",
        "bar" to "data-bars",
        "histogram" to "data-bars",
        "time" to "data-time-series",
        "date" to "data-time-series",
        "dashboard" to "multiplot-dashboard",
        "multiplot" to "multiplot-dashboard",
        "panel" to "multiplot-dashboard",
        "surface" to "surface-saddle",
        "saddle" to "surface-saddle",
        "3d" to "surface-saddle",
        "contour" to "contour-map",
        "map" to "contour-map",
        "lobe" to "parametric-3d",
    )

    /** A handful of ready prompts shown as chips in the offline writer sheet. */
    val promptSuggestions: List<String> = listOf(
        "Damped wave",
        "Log scale",
        "Scatter fit",
        "3D surface",
        "Contour map",
        "Polar rose",
    )

    fun suggest(prompt: String): GnuplotExample {
        val normalized = prompt.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) {
            return BuiltInExamples.find("damped-oscillation") ?: BuiltInExamples.all.first()
        }
        promptRoutes.firstOrNull { normalized.contains(it.first) }?.let { (_, id) ->
            BuiltInExamples.find(id)?.let { return it }
        }
        val tokens = normalized
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
        if (tokens.isEmpty()) {
            return BuiltInExamples.find("damped-oscillation") ?: BuiltInExamples.all.first()
        }
        var best: GnuplotExample? = null
        var bestScore = -1
        for (example in BuiltInExamples.all) {
            val haystack = (
                example.id + " " + example.title + " " + example.summary + " " +
                    example.category.name + " " + example.script
                ).lowercase(Locale.US).replace('_', ' ')
            var score = 0
            for (token in tokens) {
                if (haystack.contains(token)) score += if (example.title.lowercase(Locale.US).contains(token)) 3 else 1
            }
            if (score > bestScore) {
                bestScore = score
                best = example
            }
        }
        return best ?: BuiltInExamples.find("damped-oscillation") ?: BuiltInExamples.all.first()
    }

    private val STOP_WORDS = setOf("plot", "draw", "make", "with", "the", "for", "and", "graph", "chart", "show")
}
