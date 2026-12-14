package com.offline.calculator.convert

/** Which category and units the converter shows. */
data class ConverterUnits(val category: Int = 0, val from: Int = 0, val to: Int = 1) {
    fun swapped() = copy(from = to, to = from)

    /** "Operations" comes after the unit categories; its [from] and [to] are positions in [Bases.range]. */
    val isOperations get() = category == Units.categories.size

    companion object {
        /** Starts at decimal to binary. */
        fun operations() = ConverterUnits(Units.categories.size, from = 10 - Bases.range.first, to = 0)
    }
}
