package com.offline.calculator.mathedit

/** An expression being edited. Every operation returns a new copy. */
data class Editor(val nodes: List<Node> = emptyList(), val cursor: Cursor = Cursor()) {
    val isEmpty get() = nodes.isEmpty()

    fun row(path: List<Step> = cursor.path): List<Node> {
        var row = nodes
        for (step in path) row = (row[step.index] as Node.Box).slots[step.slot]
        return row
    }

    /** The node just left of the cursor. */
    fun before(): Node? = row().getOrNull(cursor.pos - 1)

    fun atEnd() = cursor.path.isEmpty() && cursor.pos == nodes.size

    fun toEnd() = copy(cursor = Cursor(emptyList(), nodes.size))

    private fun replace(path: List<Step>, row: List<Node>): List<Node> {
        fun walk(current: List<Node>, depth: Int): List<Node> {
            if (depth == path.size) return row
            val step = path[depth]
            val box = current[step.index] as Node.Box
            val slots = box.slots.toMutableList()
            slots[step.slot] = walk(slots[step.slot], depth + 1)
            return current.toMutableList().also { it[step.index] = box.copy(slots = slots) }
        }
        return walk(nodes, 0)
    }

    fun insert(vararg added: Node): Editor {
        val row = row().toMutableList()
        row.addAll(cursor.pos, added.toList())
        return Editor(replace(cursor.path, row), cursor.copy(pos = cursor.pos + added.size))
    }

    /** Inserts a structure and puts the cursor in its first empty slot, or after it if none is empty. */
    fun box(kind: BoxKind, preset: List<List<Node>> = List(kind.slots) { emptyList() }): Editor {
        val at = cursor.pos
        val next = insert(Node.Box(kind, preset))
        val empty = preset.indexOfFirst { it.isEmpty() }
        return if (empty < 0) next else next.copy(cursor = Cursor(cursor.path + Step(at, empty), 0))
    }

    /** A fraction that takes the number just typed as its numerator (for the "/" key). */
    fun fractionFromNumber(): Editor {
        val row = row()
        var start = cursor.pos
        while (start > 0) {
            val token = row[start - 1] as? Node.Token
            if (token == null || token.code.length != 1 || (!token.code[0].isDigit() && token.code != ".")) break
            start--
        }
        if (start == cursor.pos) return box(BoxKind.FRACTION)
        val number = row.subList(start, cursor.pos).toList()
        val rest = row.subList(0, start) + row.subList(cursor.pos, row.size)
        return Editor(replace(cursor.path, rest), cursor.copy(pos = start))
            .box(BoxKind.FRACTION, listOf(number, emptyList()))
    }

    fun delete(): Editor {
        val row = row()
        if (cursor.pos > 0) {
            val node = row[cursor.pos - 1]
            if (node is Node.Box && node.slots.any { it.isNotEmpty() }) return left()
            val next = row.toMutableList().also { it.removeAt(cursor.pos - 1) }
            return Editor(replace(cursor.path, next), cursor.copy(pos = cursor.pos - 1))
        }
        val step = cursor.path.lastOrNull() ?: return this
        val parentPath = cursor.path.dropLast(1)
        val parent = row(parentPath).toMutableList()
        val box = parent[step.index] as Node.Box
        if (step.slot > 0 && box.slots.any { it.isNotEmpty() }) return left()
        // Remove the structure but keep whatever was typed inside it.
        parent.removeAt(step.index)
        parent.addAll(step.index, box.slots.flatten())
        return Editor(replace(parentPath, parent), Cursor(parentPath, step.index))
    }

    fun left(): Editor {
        if (cursor.pos > 0) {
            val node = row()[cursor.pos - 1]
            return if (node is Node.Box) {
                val slot = node.slots.lastIndex
                copy(cursor = Cursor(cursor.path + Step(cursor.pos - 1, slot), node.slots[slot].size))
            } else {
                copy(cursor = cursor.copy(pos = cursor.pos - 1))
            }
        }
        val step = cursor.path.lastOrNull() ?: return this
        val parentPath = cursor.path.dropLast(1)
        if (step.slot == 0) return copy(cursor = Cursor(parentPath, step.index))
        val box = row(parentPath)[step.index] as Node.Box
        val slot = step.slot - 1
        return copy(cursor = Cursor(parentPath + Step(step.index, slot), box.slots[slot].size))
    }

    fun right(): Editor {
        val row = row()
        if (cursor.pos < row.size) {
            return if (row[cursor.pos] is Node.Box) {
                copy(cursor = Cursor(cursor.path + Step(cursor.pos, 0), 0))
            } else {
                copy(cursor = cursor.copy(pos = cursor.pos + 1))
            }
        }
        val step = cursor.path.lastOrNull() ?: return this
        val parentPath = cursor.path.dropLast(1)
        val box = row(parentPath)[step.index] as Node.Box
        return if (step.slot < box.slots.lastIndex) {
            copy(cursor = Cursor(parentPath + Step(step.index, step.slot + 1), 0))
        } else {
            copy(cursor = Cursor(parentPath, step.index + 1))
        }
    }

    /** Moves between stacked slots such as numerator and denominator; null if there is nowhere to go. */
    fun vertical(up: Boolean): Editor? {
        for (depth in cursor.path.indices.reversed()) {
            val path = cursor.path.take(depth)
            val step = cursor.path[depth]
            val box = row(path)[step.index] as Node.Box
            val (top, bottom) = when (box.kind) {
                BoxKind.FRACTION -> 0 to 1
                BoxKind.MIXED -> 1 to 2
                BoxKind.INTEGRAL, BoxKind.SUM -> 1 to 0
                BoxKind.LOGBASE -> 1 to 0
                BoxKind.ROOT -> 0 to 1
                else -> continue
            }
            val target = if (up) top else bottom
            if (target != step.slot) {
                return copy(cursor = Cursor(path + Step(step.index, target), box.slots[target].size))
            }
        }
        return null
    }
}
