package com.offline.calculator.convert

/** Which category and units the converter shows. */
data class ConverterUnits(val category: Int = 0, val from: Int = 0, val to: Int = 1) {
    fun swapped() = copy(from = to, to = from)
}
