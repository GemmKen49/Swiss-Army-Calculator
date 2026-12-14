package com.offline.calculator.calc

import com.offline.calculator.engine.AngleMode
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Node

/** Undo and redo of whole snapshots. */
class UndoStack<T>(private val limit: Int = 100) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** Call with the state from before a change. */
    fun remember(previous: T) {
        past.addLast(previous)
        if (past.size > limit) past.removeFirst()
        future.clear()
    }

    fun undo(current: T): T? {
        val previous = past.removeLastOrNull() ?: return null
        future.addLast(current)
        return previous
    }

    fun redo(current: T): T? {
        val next = future.removeLastOrNull() ?: return null
        past.addLast(current)
        return next
    }
}

/**
 * Everything the keypad, ALPHA keyboard and toolbar do to one set of lines.
 * The calculator and each graph tab have their own; [graph] lines are functions, never evaluated.
 */
class EditorSession(
    private val read: () -> Notebook,
    private val write: (Notebook) -> Unit,
    private val angle: () -> AngleMode,
    private val graph: Boolean = false,
    private val undoStack: UndoStack<Notebook> = UndoStack(),
    private val onRecord: (Record) -> Unit = {},
    /** Equation mode: "=" solves for x. */
    private val solver: Boolean = false,
) {
    val state get() = read()
    val canUndo get() = undoStack.canUndo
    val canRedo get() = undoStack.canRedo

    private fun logic() = NotebookLogic(angle(), solver)

    /** Writes the new state, remembering the old one if any line's content changed. */
    private fun change(next: Notebook) {
        val before = read()
        val edited = before.lines.map { it.editor.nodes to it.tag } != next.lines.map { it.editor.nodes to it.tag }
        if (edited) undoStack.remember(before)
        write(next)
    }

    private fun apply(outcome: Outcome): Prompt? {
        change(outcome.state)
        outcome.record?.let(onRecord)
        return outcome.prompt
    }

    /** Returns a question to show the user, if the key needs one. */
    fun press(key: SciKey): Prompt? {
        val command = if (state.shift) key.shift ?: key.primary else key.primary
        if (graph) {
            when (command) {
                Cmd.Equals -> {
                    newLine()
                    return null
                }
                Cmd.Calc, Cmd.Solve, Cmd.Store, is Cmd.MemoryAdd, Cmd.Eng -> return null
                else -> Unit
            }
        }
        return apply(logic().press(state, key))
    }

    fun run(command: Cmd): Prompt? = apply(logic().run(state, command))

    fun type(char: Char) {
        if (graph && char == '\n') newLine() else apply(logic().type(state, char))
    }

    /** A letter or symbol from the ALPHA keyboard; SHIFT gives a capital. */
    fun letter(char: Char) = type(if (state.shift) char.uppercaseChar() else char)

    fun backspace() = change(logic().delete(state))

    fun toggleShift() = write(state.copy(shift = !state.shift))

    fun toggleAlpha() = write(state.copy(alpha = !state.alpha, shift = false))

    fun left() = write(logic().left(state))

    fun right() = write(logic().right(state))

    fun vertical(up: Boolean) = write(logic().vertical(state, up))

    fun newLine() = change(logic().newLine(state))

    fun setTag(index: Int, tag: String) {
        val line = state.lines.getOrNull(index) ?: return
        change(state.copy(lines = state.lines.toMutableList().also { it[index] = line.copy(tag = tag) }))
    }

    /** A new line with [tag], reusing the current one if nothing has been typed on it. */
    fun addLine(tag: String) {
        if (!state.line.editor.isEmpty) newLine()
        setTag(state.active, tag)
    }

    fun removeLine(index: Int) {
        if (index !in state.lines.indices) return
        val lines = state.lines.toMutableList().also { it.removeAt(index) }
        if (lines.isEmpty()) lines.add(Line())
        change(state.copy(lines = lines, active = state.active.coerceAtMost(lines.lastIndex), fresh = false))
    }

    fun select(line: Int, cursor: Cursor) = write(logic().select(state, line, cursor))

    fun cycleFormat(index: Int) = write(logic().cycleFormat(state, index))

    fun calculateWith(values: Map<Char, Double>) {
        apply(logic().calculateWith(state, values))
    }

    fun store(name: String, value: Double) = write(logic().store(state, name, value))

    fun setExponent(exponent: Int) = write(logic().setExponent(state, exponent))

    fun recall(name: String) {
        apply(logic().recall(state, name))
    }

    fun load(nodes: List<Node>) = change(logic().load(state, nodes))

    fun insert(tokens: List<Node.Token>) {
        var next = state
        tokens.forEach { next = logic().run(next, Cmd.Type(it)).state }
        change(next)
    }

    fun clearLines() = change(logic().clearLines(state))

    fun clearMemories() = write(state.copy(variables = emptyMap(), named = emptyMap(), ans = null))

    fun undo() {
        undoStack.undo(state)?.let { write(it.copy(fresh = false, shift = false, alpha = state.alpha)) }
    }

    fun redo() {
        undoStack.redo(state)?.let { write(it.copy(fresh = false, shift = false, alpha = state.alpha)) }
    }
}
