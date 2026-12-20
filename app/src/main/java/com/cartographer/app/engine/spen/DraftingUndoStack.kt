package com.cartographer.app.engine.spen

/**
 * Pure generic command-based Undo/Redo stack used by the drafting canvas
 * (supports toolbar Undo/Redo, 2-finger tap Undo, and 3-finger tap Redo).
 */
sealed interface DraftingCommand<T> {
    data class AddItems<T>(val items: List<T>) : DraftingCommand<T>
    data class RemoveItems<T>(val indexedItems: List<Pair<Int, T>>) : DraftingCommand<T>
    data class ReplaceAll<T>(val previous: List<T>, val next: List<T>) : DraftingCommand<T>
}

class DraftingUndoStack<T>(
    private val maxHistory: Int = 100
) {
    private val undoDeque = ArrayDeque<DraftingCommand<T>>()
    private val redoDeque = ArrayDeque<DraftingCommand<T>>()

    val canUndo: Boolean get() = undoDeque.isNotEmpty()
    val canRedo: Boolean get() = redoDeque.isNotEmpty()
    val undoCount: Int get() = undoDeque.size
    val redoCount: Int get() = redoDeque.size

    fun record(command: DraftingCommand<T>) {
        undoDeque.addLast(command)
        while (undoDeque.size > maxHistory) {
            undoDeque.removeFirst()
        }
        redoDeque.clear()
    }

    fun undo(current: List<T>): List<T>? {
        val cmd = undoDeque.removeLastOrNull() ?: return null
        redoDeque.addLast(cmd)
        val mutable = current.toMutableList()
        when (cmd) {
            is DraftingCommand.AddItems -> {
                val idsToDrop = cmd.items.toSet()
                mutable.removeAll { it in idsToDrop }
            }
            is DraftingCommand.RemoveItems -> {
                for ((index, item) in cmd.indexedItems.sortedBy { it.first }) {
                    mutable.add(index.coerceIn(0, mutable.size), item)
                }
            }
            is DraftingCommand.ReplaceAll -> {
                return cmd.previous
            }
        }
        return mutable
    }

    fun redo(current: List<T>): List<T>? {
        val cmd = redoDeque.removeLastOrNull() ?: return null
        undoDeque.addLast(cmd)
        val mutable = current.toMutableList()
        when (cmd) {
            is DraftingCommand.AddItems -> {
                mutable.addAll(cmd.items)
            }
            is DraftingCommand.RemoveItems -> {
                val idsToDrop = cmd.indexedItems.map { it.second }.toSet()
                mutable.removeAll { it in idsToDrop }
            }
            is DraftingCommand.ReplaceAll -> {
                return cmd.next
            }
        }
        return mutable
    }

    fun clear() {
        undoDeque.clear()
        redoDeque.clear()
    }
}
