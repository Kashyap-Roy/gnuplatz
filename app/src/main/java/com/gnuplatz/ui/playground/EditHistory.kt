package com.gnuplatz.ui.playground

/**
 * Bounded undo/redo stack for the script editor. Consecutive typing edits
 * inside [coalesceWindowMs] collapse into one undo step so Undo walks back
 * through bursts of typing instead of single characters.
 *
 * Pure Kotlin so the behaviour is covered by JVM unit tests.
 */
class EditHistory(
    private val maxEntries: Int = 100,
    private val coalesceWindowMs: Long = 800L,
) {
    data class Snapshot(
        val text: String,
        val selectionStart: Int,
        val selectionEnd: Int,
    )

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var lastRecordedAt = NO_TIME

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun reset() {
        undoStack.clear()
        redoStack.clear()
        lastRecordedAt = NO_TIME
    }

    /**
     * Records [before] as the state Undo should return to. When [mergeWithPrevious]
     * is true and the previous record is recent, the existing snapshot is kept
     * so a burst of typing becomes a single undo step. Non-typing edits (for
     * example inserting a snippet) pass false to create a barrier.
     */
    fun record(before: Snapshot, now: Long, mergeWithPrevious: Boolean = true) {
        val canMerge = mergeWithPrevious &&
            lastRecordedAt != NO_TIME &&
            now >= lastRecordedAt &&
            now - lastRecordedAt <= coalesceWindowMs &&
            undoStack.isNotEmpty()
        if (!canMerge) {
            undoStack.addLast(before)
            while (undoStack.size > maxEntries) undoStack.removeFirst()
        }
        redoStack.clear()
        lastRecordedAt = if (mergeWithPrevious) now else NO_TIME
    }

    /** Returns the snapshot to restore, or null when there is nothing to undo. */
    fun undo(current: Snapshot): Snapshot? {
        val target = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        while (redoStack.size > maxEntries) redoStack.removeFirst()
        lastRecordedAt = NO_TIME
        return target
    }

    /** Returns the snapshot to restore, or null when there is nothing to redo. */
    fun redo(current: Snapshot): Snapshot? {
        val target = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        while (undoStack.size > maxEntries) undoStack.removeFirst()
        lastRecordedAt = NO_TIME
        return target
    }

    private companion object {
        const val NO_TIME = -1L
    }
}
