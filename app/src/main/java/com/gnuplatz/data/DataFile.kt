package com.gnuplatz.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * A text data file attached to a playground script. The engine copies it into
 * the per-run sandbox directory under [name], where gnuplot can read it with
 * relative paths such as `plot 'points.dat' using 1:2`.
 */
data class DataFile(
    val name: String,
    val content: String,
) {
    val byteSize: Int
        get() = content.toByteArray(Charsets.UTF_8).size
}

/** JSON codec used for the Room `dataFilesJson` column and the draft store. */
object DataFilesCodec {
    fun encode(files: List<DataFile>): String {
        val array = JSONArray()
        for (file in files) {
            array.put(
                JSONObject()
                    .put("name", file.name)
                    .put("content", file.content),
            )
        }
        return array.toString()
    }

    fun decode(json: String?): List<DataFile> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val name = item.optString("name")
                    if (name.isBlank()) continue
                    add(DataFile(name = name, content = item.optString("content")))
                }
            }
        }.getOrDefault(emptyList())
    }
}

/** Rules mirrored from `AndroidGnuplotEngine.validateRequest` and `EngineLimits`. */
object DataFileRules {
    const val MAX_TOTAL_BYTES = 2 * 1024 * 1024
    const val MAX_NAME_LENGTH = 64

    private val namePattern = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
    private val reservedNames = setOf("out.svg", "script.gp")

    /**
     * Returns a user-facing error for an invalid name, or null when the name is
     * accepted. [existingNames] should contain the other files in the request
     * (not the file being renamed when editing).
     */
    fun validateName(name: String, existingNames: Set<String> = emptySet()): String? {
        if (!namePattern.matches(name)) {
            return "Use 1–$MAX_NAME_LENGTH characters: letters, digits, '.', '_' or '-', " +
                "starting with a letter or digit."
        }
        if (reservedNames.any { it.equals(name, ignoreCase = true) }) {
            return "\"$name\" is reserved by the engine. Choose another name."
        }
        if (existingNames.any { it.equals(name, ignoreCase = true) }) {
            return "A data file named \"$name\" already exists."
        }
        return null
    }

    /** Validates the total UTF-8 size of all files of a request. */
    fun validateTotalBytes(files: List<DataFile>): String? {
        val total = totalBytes(files)
        if (total <= MAX_TOTAL_BYTES) return null
        return "Data files total ${formatByteCount(total)}; the limit is 2 MiB. " +
            "Remove or shorten a file before adding this one."
    }

    fun totalBytes(files: List<DataFile>): Int =
        files.sumOf { it.byteSize }
}

fun formatByteCount(bytes: Int): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KiB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MiB", bytes / (1024.0 * 1024.0))
    }
}
