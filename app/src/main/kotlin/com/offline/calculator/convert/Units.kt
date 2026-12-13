package com.offline.calculator.convert

import kotlin.math.PI

/** A unit is defined by how it maps to and from the base unit of its category. */
class ConversionUnit(
    val name: String,
    val symbol: String,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double,
)

class UnitCategory(val name: String, val units: List<ConversionUnit>)

private fun unit(name: String, symbol: String, factor: Double) =
    ConversionUnit(name, symbol, { it * factor }, { it / factor })

/** Add a unit or a whole category here and it appears in the app automatically. */
object Units {
    val categories: List<UnitCategory> = listOf(
        UnitCategory("Length", listOf(
            unit("Metre", "m", 1.0), unit("Kilometre", "km", 1000.0), unit("Centimetre", "cm", 0.01),
            unit("Millimetre", "mm", 0.001), unit("Micrometre", "µm", 1e-6), unit("Nanometre", "nm", 1e-9),
            unit("Inch", "in", 0.0254), unit("Foot", "ft", 0.3048), unit("Yard", "yd", 0.9144),
            unit("Mile", "mi", 1609.344), unit("Nautical mile", "nmi", 1852.0),
        )),
        UnitCategory("Mass", listOf(
            unit("Kilogram", "kg", 1.0), unit("Gram", "g", 0.001), unit("Milligram", "mg", 1e-6),
            unit("Tonne", "t", 1000.0), unit("Pound", "lb", 0.45359237), unit("Ounce", "oz", 0.028349523125),
            unit("Stone", "st", 6.35029318), unit("Carat", "ct", 0.0002),
        )),
        UnitCategory("Temperature", listOf(
            ConversionUnit("Celsius", "°C", { it + 273.15 }, { it - 273.15 }),
            ConversionUnit("Fahrenheit", "°F", { (it - 32) * 5 / 9 + 273.15 }, { (it - 273.15) * 9 / 5 + 32 }),
            unit("Kelvin", "K", 1.0),
            unit("Rankine", "°R", 5.0 / 9.0),
        )),
        UnitCategory("Area", listOf(
            unit("Square metre", "m²", 1.0), unit("Square kilometre", "km²", 1e6),
            unit("Square centimetre", "cm²", 1e-4), unit("Hectare", "ha", 1e4), unit("Acre", "ac", 4046.8564224),
            unit("Square foot", "ft²", 0.09290304), unit("Square inch", "in²", 0.00064516),
            unit("Square mile", "mi²", 2589988.110336),
        )),
        UnitCategory("Volume", listOf(
            unit("Litre", "L", 1.0), unit("Millilitre", "mL", 0.001), unit("Cubic metre", "m³", 1000.0),
            unit("US gallon", "US gal", 3.785411784), unit("UK gallon", "UK gal", 4.54609),
            unit("US quart", "US qt", 0.946352946), unit("US pint", "US pt", 0.473176473),
            unit("US cup", "cup", 0.2365882365), unit("US fluid ounce", "US fl oz", 0.0295735295625),
            unit("Tablespoon (US)", "tbsp", 0.01478676478125), unit("Teaspoon (US)", "tsp", 0.00492892159375),
            unit("Cubic foot", "ft³", 28.316846592),
        )),
        UnitCategory("Speed", listOf(
            unit("Metre per second", "m/s", 1.0), unit("Kilometre per hour", "km/h", 1 / 3.6),
            unit("Mile per hour", "mph", 0.44704), unit("Knot", "kn", 1852.0 / 3600),
            unit("Foot per second", "ft/s", 0.3048),
        )),
        UnitCategory("Time", listOf(
            unit("Second", "s", 1.0), unit("Millisecond", "ms", 0.001), unit("Minute", "min", 60.0),
            unit("Hour", "h", 3600.0), unit("Day", "d", 86400.0), unit("Week", "wk", 604800.0),
            unit("Year (365.25 days)", "yr", 31557600.0),
        )),
        UnitCategory("Data", listOf(
            unit("Byte", "B", 1.0), unit("Bit", "bit", 0.125),
            unit("Kilobyte", "kB", 1e3), unit("Megabyte", "MB", 1e6), unit("Gigabyte", "GB", 1e9),
            unit("Terabyte", "TB", 1e12), unit("Kibibyte", "KiB", 1024.0), unit("Mebibyte", "MiB", 1048576.0),
            unit("Gibibyte", "GiB", 1073741824.0), unit("Tebibyte", "TiB", 1099511627776.0),
        )),
        UnitCategory("Pressure", listOf(
            unit("Pascal", "Pa", 1.0), unit("Kilopascal", "kPa", 1000.0), unit("Bar", "bar", 1e5),
            unit("PSI", "psi", 6894.757293168), unit("Atmosphere", "atm", 101325.0),
            unit("mm of mercury", "mmHg", 133.322387415),
        )),
        UnitCategory("Energy", listOf(
            unit("Joule", "J", 1.0), unit("Kilojoule", "kJ", 1000.0), unit("Calorie", "cal", 4.184),
            unit("Kilocalorie", "kcal", 4184.0), unit("Watt hour", "Wh", 3600.0),
            unit("Kilowatt hour", "kWh", 3.6e6), unit("BTU", "BTU", 1055.05585262),
            unit("Electronvolt", "eV", 1.602176634e-19),
        )),
        UnitCategory("Power", listOf(
            unit("Watt", "W", 1.0), unit("Kilowatt", "kW", 1000.0), unit("Megawatt", "MW", 1e6),
            unit("Horsepower", "hp", 745.6998715822702), unit("Metric horsepower", "PS", 735.49875),
        )),
        UnitCategory("Force", listOf(
            unit("Newton", "N", 1.0), unit("Kilonewton", "kN", 1000.0),
            unit("Pound force", "lbf", 4.4482216152605), unit("Kilogram force", "kgf", 9.80665),
        )),
        UnitCategory("Angle", listOf(
            unit("Degree", "°", PI / 180), unit("Radian", "rad", 1.0), unit("Gradian", "gon", PI / 200),
            unit("Turn", "turn", 2 * PI),
        )),
        UnitCategory("Frequency", listOf(
            unit("Hertz", "Hz", 1.0), unit("Kilohertz", "kHz", 1e3), unit("Megahertz", "MHz", 1e6),
            unit("Gigahertz", "GHz", 1e9), unit("Revolutions per minute", "rpm", 1.0 / 60),
        )),
        UnitCategory("Fuel economy", listOf(
            unit("Kilometres per litre", "km/L", 1.0),
            // Consumption per distance is the inverse of economy.
            ConversionUnit("Litres per 100 km", "L/100 km", { 100 / it }, { 100 / it }),
            unit("Miles per US gallon", "US mpg", 1.609344 / 3.785411784),
            unit("Miles per UK gallon", "UK mpg", 1.609344 / 4.54609),
        )),
    )

    fun convert(value: Double, from: ConversionUnit, to: ConversionUnit): Double = to.fromBase(from.toBase(value))
}
