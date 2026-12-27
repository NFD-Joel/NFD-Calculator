package com.xaytag.app.core

private fun q(symbol: String, name: String, unit: String = "", start: String = "") = Quantity(symbol, name, unit, start)
private const val VOLTAGE = "Voltage"; private const val CURRENT = "Current"; private const val RESISTANCE = "Resistance"; private const val POWER = "Power"
private val PF = q("cosφ", "Power factor", "", "0.85")
private val RHO = q("ρ", "Resistivity (copper 0.0178, aluminium 0.0286)", "Ω·mm²/m", "0.0178")
private const val DROP = "Only the voltage drop. How much current the cable may carry depends on how it is laid, so check your local standard too. The resistivity is for 20 °C, a warm cable loses a little more."

val GROUPS = listOf("Basics", "AC and three-phase", "Motors", "Cables", "Winding and transformers", "General")

/** Die mitgelieferten Formeln. Jede lässt sich nach jeder Größe umstellen, das prüfen die Tests. Kennungen nie ändern, daran hängen Favoriten. */
val LIBRARY: List<Formula> = listOf(
    Formula("ohm", "Ohm's law", GROUPS[0], "U = R × I", listOf(q("U", VOLTAGE, "V", "220"), q("R", RESISTANCE, "Ω"), q("I", CURRENT, "A")), usual = "I"),
    Formula("power", "Power", GROUPS[0], "P = U × I", listOf(q("P", POWER, "W"), q("U", VOLTAGE, "V", "220"), q("I", CURRENT, "A")), "For direct current and for heaters and lamps on alternating current."),
    Formula("power-r", "Power in a resistor", GROUPS[0], "P = I² × R", listOf(q("P", POWER, "W"), q("I", CURRENT, "A"), q("R", RESISTANCE, "Ω"))),
    Formula("power-u", "Power from voltage and resistance", GROUPS[0], "P = U² ÷ R", listOf(q("P", POWER, "W"), q("U", VOLTAGE, "V", "220"), q("R", RESISTANCE, "Ω"))),
    Formula("series", "Resistors in series", GROUPS[0], "R = R1 + R2", listOf(q("R", "Total", "Ω"), q("R1", "First", "Ω"), q("R2", "Second", "Ω"))),
    Formula("parallel", "Resistors in parallel", GROUPS[0], "1 ÷ R = 1 ÷ R1 + 1 ÷ R2", listOf(q("R", "Total", "Ω"), q("R1", "First", "Ω"), q("R2", "Second", "Ω"))),
    Formula("divider", "Voltage divider", GROUPS[0], "U ÷ U2 = R1 ÷ R2 + 1", listOf(q("U", "Input voltage", "V"), q("U2", "Voltage across R2", "V"), q("R1", "Upper resistor", "Ω"), q("R2", "Lower resistor", "Ω")), "Without a load on the output."),
    Formula("cost", "Energy cost", GROUPS[0], "K = P ÷ 1000 × t × p", listOf(q("K", "Cost"), q("P", POWER, "W"), q("t", "Time", "h"), q("p", "Price per kWh"))),

    Formula("ac1", "Single-phase power", GROUPS[1], "P = U × I × cosφ", listOf(q("P", "Active power", "W"), q("U", VOLTAGE, "V", "220"), q("I", CURRENT, "A"), PF)),
    Formula("ac3", "Three-phase power", GROUPS[1], "P = √3 × U × I × cosφ", listOf(q("P", "Active power", "W"), q("U", "Voltage between phases", "V", "380"), q("I", "Current per phase", "A"), PF)),
    Formula("s3", "Three-phase apparent power", GROUPS[1], "S = √3 × U × I", listOf(q("S", "Apparent power", "VA"), q("U", "Voltage between phases", "V", "380"), q("I", "Current per phase", "A"))),
    Formula("star", "Star voltage", GROUPS[1], "U = √3 × Us", listOf(q("U", "Between phases", "V", "380"), q("Us", "Phase to neutral", "V"))),
    Formula("comp", "Power factor correction", GROUPS[1], "Q = P × (tan(acos(cosφ1)) − tan(acos(cosφ2)))", listOf(q("Q", "Capacitor power", "var"), q("P", "Active power", "W"), q("cosφ1", "Power factor now", "", "0.75"), q("cosφ2", "Wanted power factor", "", "0.95"))),
    Formula("xc", "Reactance of a capacitor", GROUPS[1], "X = 1000000 ÷ (2 × π × f × C)", listOf(q("X", "Reactance", "Ω"), q("f", "Frequency", "Hz", "50"), q("C", "Capacitance", "µF"))),
    Formula("xl", "Reactance of a coil", GROUPS[1], "X = 2 × π × f × L", listOf(q("X", "Reactance", "Ω"), q("f", "Frequency", "Hz", "50"), q("L", "Inductance", "H"))),

    Formula("motor3", "Current of a three-phase motor", GROUPS[2], "I = P ÷ (√3 × U × cosφ × η ÷ 100)", listOf(q("I", CURRENT, "A"), q("P", "Shaft power", "W"), q("U", "Voltage between phases", "V", "380"), PF, q("η", "Efficiency", "%", "88"))),
    Formula("motor1", "Current of a single-phase motor", GROUPS[2], "I = P ÷ (U × cosφ × η ÷ 100)", listOf(q("I", CURRENT, "A"), q("P", "Shaft power", "W"), q("U", VOLTAGE, "V", "220"), PF, q("η", "Efficiency", "%", "75"))),
    Formula("sync", "Synchronous speed", GROUPS[2], "n = 120 × f ÷ p", listOf(q("n", "Speed", "rpm"), q("f", "Frequency", "Hz", "50"), q("p", "Number of poles", "", "4")), "The number of poles, not pole pairs: 2, 4, 6, 8."),
    Formula("slip", "Slip", GROUPS[2], "s = (1 − n ÷ ns) × 100", listOf(q("s", "Slip", "%"), q("n", "Real speed", "rpm"), q("ns", "Synchronous speed", "rpm", "1500"))),
    Formula("torque", "Torque", GROUPS[2], "M = 60 × P ÷ (2 × π × n)", listOf(q("M", "Torque", "Nm"), q("P", "Shaft power", "W"), q("n", "Speed", "rpm"))),
    Formula("eff", "Efficiency", GROUPS[2], "η = Pout ÷ Pin × 100", listOf(q("η", "Efficiency", "%"), q("Pout", "Power out", "W"), q("Pin", "Power in", "W"))),
    Formula("belt", "Belt drive", GROUPS[2], "n1 × d1 = n2 × d2", listOf(q("n1", "Speed of the motor", "rpm"), q("d1", "Pulley on the motor", "mm"), q("n2", "Speed of the machine", "rpm"), q("d2", "Pulley on the machine", "mm")), "Without belt slip."),
    Formula("steinmetz", "Three-phase motor on one phase", GROUPS[2], "C = 70 × P ÷ 1000 × (230 ÷ U)² × 50 ÷ f", listOf(q("C", "Run capacitor", "µF"), q("P", "Shaft power", "W"), q("U", VOLTAGE, "V", "220"), q("f", "Frequency", "Hz", "50")), "Rule of thumb for small motors whose winding suits this voltage in delta. The motor then gives only about 70 % of its power. Use a run capacitor for at least 400 V AC, and let it discharge before you touch it."),

    Formula("drop1", "Voltage drop, single-phase or DC", GROUPS[3], "ΔU = 2 × L × I × cosφ × ρ ÷ A", listOf(q("ΔU", "Voltage drop", "V", "6.6"), q("L", "Length, one way", "m"), q("I", CURRENT, "A"), q("cosφ", "Power factor, 1 for DC", "", "1"), RHO, q("A", "Cross-section", "mm²")), DROP, usual = "A"),
    Formula("drop3", "Voltage drop, three-phase", GROUPS[3], "ΔU = √3 × L × I × cosφ × ρ ÷ A", listOf(q("ΔU", "Voltage drop", "V", "11.4"), q("L", "Length, one way", "m"), q("I", CURRENT, "A"), PF, RHO, q("A", "Cross-section", "mm²")), DROP, usual = "A"),
    Formula("drop-pct", "Voltage drop in percent", GROUPS[3], "u = ΔU ÷ U × 100", listOf(q("u", "Drop", "%", "3"), q("ΔU", "Voltage drop", "V"), q("U", VOLTAGE, "V", "220"))),
    Formula("wire-r", "Resistance of a wire", GROUPS[3], "R = ρ × L ÷ A", listOf(q("R", RESISTANCE, "Ω"), RHO, q("L", "Length of the wire", "m"), q("A", "Cross-section", "mm²"))),
    Formula("wire-a", "Diameter and cross-section", GROUPS[3], "A = π × d² ÷ 4", listOf(q("A", "Cross-section", "mm²"), q("d", "Diameter", "mm"))),
    Formula("density", "Current density", GROUPS[3], "J = I ÷ A", listOf(q("J", "Current density", "A/mm²"), q("I", CURRENT, "A"), q("A", "Cross-section", "mm²"))),

    Formula("ratio", "Transformer voltages", GROUPS[4], "U1 ÷ U2 = N1 ÷ N2", listOf(q("U1", "Primary voltage", "V", "220"), q("U2", "Secondary voltage", "V"), q("N1", "Primary turns"), q("N2", "Secondary turns"))),
    Formula("ratio-i", "Transformer currents", GROUPS[4], "I1 × N1 = I2 × N2", listOf(q("I1", "Primary current", "A"), q("N1", "Primary turns"), q("I2", "Secondary current", "A"), q("N2", "Secondary turns"))),
    Formula("emf", "Turns for a voltage", GROUPS[4], "U = 4.44 × f × N × B × A ÷ 10000", listOf(q("U", VOLTAGE, "V", "220"), q("f", "Frequency", "Hz", "50"), q("N", "Turns"), q("B", "Flux density", "T", "1.2"), q("A", "Iron cross-section", "cm²"))),
    Formula("rewind-n", "Rewind for another voltage, turns", GROUPS[4], "N2 = N1 × U2 ÷ U1", listOf(q("N2", "New turns"), q("N1", "Old turns"), q("U2", "New voltage", "V"), q("U1", "Old voltage", "V")), "Same connection, frequency and number of parallel paths."),
    Formula("rewind-d", "Rewind for another voltage, wire", GROUPS[4], "d2 = d1 × √(U1 ÷ U2)", listOf(q("d2", "New wire diameter", "mm"), q("d1", "Old wire diameter", "mm"), q("U1", "Old voltage", "V"), q("U2", "New voltage", "V")), "Keeps the power and the current density."),
    Formula("strands", "Several thin wires instead of one", GROUPS[4], "D² = n × d²", listOf(q("D", "Thick wire", "mm"), q("n", "Number of thin wires", "", "2"), q("d", "Thin wire", "mm")), "Same copper cross-section, diameters without enamel."),

    Formula("rule3", "Rule of three", GROUPS[5], "a ÷ b = c ÷ x", listOf(q("a", "This much"), q("b", "costs or needs"), q("c", "Then this much"), q("x", "costs or needs"))),
    Formula("percent", "Percentage", GROUPS[5], "W = G × p ÷ 100", listOf(q("W", "Part"), q("G", "Whole"), q("p", "Percent", "%"))),
    Formula("circle", "Circle", GROUPS[5], "A = π × d² ÷ 4", listOf(q("A", "Area"), q("d", "Diameter")), "Any unit of length, the area is then in its square."),
    Formula("cylinder", "Cylinder volume", GROUPS[5], "V = π × d² ÷ 4 × h", listOf(q("V", "Volume"), q("d", "Diameter"), q("h", "Height"))),
    Formula("pythagoras", "Right triangle", GROUPS[5], "c² = a² + b²", listOf(q("c", "Longest side"), q("a", "Side a"), q("b", "Side b"))),
    Formula("speed", "Speed", GROUPS[5], "v = s ÷ t", listOf(q("v", "Speed", "km/h"), q("s", "Distance", "km"), q("t", "Time", "h"))),
)
