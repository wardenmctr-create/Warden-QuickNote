package com.warden.quicknotes.domain

/**
 * Geri alma / ileri alma geçmişi. Kısa aralıklarla yazılan karakterler tek adımda birleştirilir.
 * Tür parametresi, Android'e bağımlı olmadan test edilebilmek için geneldir.
 */
class TextHistory<T>(
    private val maxSize: Int = 200,
    private val coalesceMillis: Long = 700,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    private var lastPushAt = 0L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** [previous], değişiklikten önceki durumdur. */
    fun record(previous: T, force: Boolean = false) {
        val now = clock()
        if (force || undoStack.isEmpty() || now - lastPushAt > coalesceMillis) {
            undoStack.addLast(previous)
            if (undoStack.size > maxSize) undoStack.removeFirst()
        }
        lastPushAt = now
        redoStack.clear()
    }

    fun undo(current: T): T? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        lastPushAt = 0
        return prev
    }

    fun redo(current: T): T? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        lastPushAt = 0
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastPushAt = 0
    }
}
