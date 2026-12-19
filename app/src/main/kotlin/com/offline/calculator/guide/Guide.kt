package com.offline.calculator.guide

import com.offline.calculator.calc.CalcMode

/** A screen that has an entry in the info guide. */
enum class GuideTopic { CALCULATOR, CONVERTER, EQUATIONS, FUNCTIONS, GRAPH, LOGEXP, MATRICES, INDEX, SEQUENCES, STATISTICS, TRIG, VECTORS, VENN, HISTORY, SETTINGS }

/** A short heading with a few points under it. */
class GuideSection(val heading: String, val points: List<String>)

class GuideEntry(val topic: GuideTopic, val title: String, val summary: String, val sections: List<GuideSection>)

/**
 * The text behind the info button. EDIT THIS FILE to change or add guide entries; the button opens the guide on the
 * entry for the screen you are on, or on the list of every entry from the home screen. Each point is one short
 * sentence or example.
 */
object Guide {
    /** The calculator's modes each have an entry; the compiler stops here when a new mode is added. */
    fun topicFor(mode: CalcMode): GuideTopic = when (mode) {
        CalcMode.DEFAULT -> GuideTopic.CALCULATOR
        CalcMode.EQUATION -> GuideTopic.EQUATIONS
        CalcMode.MATRIX -> GuideTopic.MATRICES
        CalcMode.STATISTICS -> GuideTopic.STATISTICS
        CalcMode.VENN -> GuideTopic.VENN
        CalcMode.TRIG -> GuideTopic.TRIG
        CalcMode.SEQUENCE -> GuideTopic.SEQUENCES
        CalcMode.LOGEXP -> GuideTopic.LOGEXP
        CalcMode.VECTORS -> GuideTopic.VECTORS
        CalcMode.INDEX -> GuideTopic.INDEX
        CalcMode.FUNCTIONS -> GuideTopic.FUNCTIONS
    }

    fun entry(topic: GuideTopic): GuideEntry = all.first { it.topic == topic }

    /** The tools in alphabetical order, as on the home screen, then History and Settings. */
    val all: List<GuideEntry> by lazy {
        entries.filter { it.topic != GuideTopic.HISTORY && it.topic != GuideTopic.SETTINGS }.sortedBy { it.title.lowercase() } +
            entries.filter { it.topic == GuideTopic.HISTORY || it.topic == GuideTopic.SETTINGS }
    }

    private fun s(heading: String, vararg points: String) = GuideSection(heading, points.toList())

    private val entries: List<GuideEntry> = listOf(
        GuideEntry(
            GuideTopic.CALCULATOR, "Calculator",
            "A scientific calculator with a textbook display, several lines and a history that is kept.",
            listOf(
                s(
                    "Typing",
                    "Use the built-in keys, or the phone keyboard (keyboard icon, top left).",
                    "The keypad has two layouts: ƒ(x) shows the function keys and 123 shows the number pad.",
                    "Gold labels are SHIFT functions. ALPHA opens a QWERTY keyboard for letters (memories A–F, X, Y, M) and =.",
                    "⏎ starts a new line, and each line has its own answer. After =, a number starts a fresh line; an operator carries on from Ans.",
                    "The ▾ key at the end of the keypad's top bar folds the keypad away, and ▴ opens it again.",
                ),
                s(
                    "Answers",
                    "Tap an answer to cycle between fraction, mixed number and decimal.",
                    "200+10% gives 220. E is scientific notation (1.5E3); e is the constant 2.718….",
                    "SHIFT Σ types ±. 1±2 shows both answers: 3 or -1.",
                ),
                s(
                    "Memories and solving",
                    "a=2 on a line of its own stores 2 under the letter a. Any letter works, and a and A are different. The value can be an expression, like b=a+1.",
                    "Assign again to change it: a=6 replaces the 2. Lines above keep the answers they had.",
                    "e, E and X keep their jobs (Euler's number, ×10ⁿ and the SOLVE unknown), so they can't be assigned.",
                    "A letter with no value yet stays a letter, and the expression is tidied up: a+1+1 gives a+2, a*2 gives 2a, (a+1)^2 gives a²+2a+1. Give the letter a value and it becomes a number.",
                    "Expressions that are not simply sums of terms, such as sin(a) or 1/a, are shown as you typed them.",
                    "STO (SHIFT RCL) asks for a name of up to 3 characters to keep the answer under. RCL lists what you have stored, including letters you assigned. A one-letter name does the same as assigning that letter.",
                    "SOLVE (SHIFT CALC) solves an equation such as X^2=9 for X. CALC asks for a value for each memory in the expression.",
                    "∫, d/dx and Σ work in X. Switch the angle unit to RAD before calculus with trigonometry.",
                ),
                s(
                    "Also",
                    "SHIFT Ans (DRG) switches between degrees, radians and gradians.",
                    "ENG opens a wheel to choose the power of ten for the answer.",
                    "Undo and redo, in the middle of the top bar, only act on the screen you are on.",
                    "Every calculation is saved in History (clock icon).",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.CONVERTER, "Converter",
            "Converts between units without needing the internet. Currencies are not included.",
            listOf(
                s(
                    "Converting",
                    "Pick a category (length, temperature and so on) from the drop-down at the top right.",
                    "Type the number on the top line and pick its unit on the left. The line below shows the answer in the target unit, scrolling sideways if it is long.",
                    "The button between the two lines swaps source and target.",
                    "The list underneath shows the same value in every unit of the category; tap one to make it the target.",
                    "Save to history (top left of the screen) keeps the conversion in History.",
                ),
                s(
                    "Operations",
                    "Choose Operations in the category list to work with number bases 2 to 36.",
                    "Type a number in the source base; the keypad only offers the digits that base has.",
                    "Calculate with + − × ÷, remainder, AND, OR, XOR, NOT and shifts. These work on whole numbers only.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.EQUATIONS, "Equation solver",
            "Solves polynomials, simultaneous equations and any single equation.",
            listOf(
                s(
                    "Setting up",
                    "A setup screen comes first. Choose the type: polynomial, simultaneous or any equation.",
                    "Choose the degree (up to 10) or the number of unknowns (up to 10) from the drop-down, then tap Create.",
                    "Each equation is one row of boxes that scrolls sideways. The small bin at a row's top right deletes it, and + Equation adds another (up to 20).",
                ),
                s(
                    "Solving",
                    "Polynomial: fill in the coefficients of each term. Polynomials are solved exactly where they can be.",
                    "Simultaneous: with more equations than unknowns you get the closest fit if nothing fits exactly. With fewer, the answers are written in terms of the free unknowns.",
                    "Any equation: type something like cos(x)=x and it solves for x. It also does plain calculations.",
                ),
                s(
                    "Letters",
                    "A letter with a stored value counts as that number: after a=2 in the calculator, a×x+1=7 gives x = 3.",
                    "Type a=2 in a box or on an equation line to store it. x=5 is still an equation to solve.",
                    "A letter with no value stays in the answer: a×x+1=7 gives x = 6 / a. This works for one equation and for polynomials up to x²; simultaneous equations and higher degrees ask you to give the letter a value.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.FUNCTIONS, "Functions",
            "Works with functions typed as text and shows every step of the working.",
            listOf(
                s(
                    "Defining",
                    "Type each function in its own box, for example f(x) = 2x² − 3x + 1 and g(x) = x + 4. A function may call the ones above it, such as f(g(x)) or h(3).",
                    "+ Function adds another and asks for its name: a letter and up to two digits, such as h, p or f2. The ✕ in a box removes it.",
                    "Letters other than x: if a letter has a stored value it is used. A letter with no value stays in the answer (f(2) for a·x gives 2a). Typing a=2 in a box, or in the Solve equation, stores it.",
                    "Tabs along the top keep separate sets of functions. A new tab asks for a name first; tap the open tab again to rename it.",
                    "Powers use ^ or superscripts. √, sin, ln and the like work as on the calculator, with angles in radians.",
                ),
                s(
                    "Pages",
                    "Evaluate: f(2), f(g(1)) and so on, with the substitution shown.",
                    "Solve: type an equation such as f(x) = 11. It isolates x, factors, or uses the quadratic formula, then checks each answer back in the equation.",
                    "Composite: f∘g and g∘f, expanded and checked with a number.",
                    "Inverse: swap x and y and rearrange. A warning appears where the inverse only works on part of the domain.",
                    "Quadratic: the formula step by step (discriminant, both roots) plus the vertex, axis, intercepts, completed square and factors.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.GRAPH, "Graph",
            "Plots functions, equations and arrow diagrams, with tabs that are kept between sessions.",
            listOf(
                s(
                    "Tabs and setup",
                    "Each tab is a plot. + opens a new one on a setup screen: name, type (standard, radial or arrow diagram), ranges and grid steps.",
                    "Change these later under Display. The axis scale is even (1 : 1) by default; it can also be a custom ratio or stretched.",
                    "The buttons down the right side zoom, reset the view, lock movement and switch DEG / RAD / GRA for that tab. A new tab starts in the angle unit chosen in Settings.",
                ),
                s(
                    "Functions",
                    "Under Functions, + Function asks for a name (blank gives y1, y2…) and a colour (blank is automatic).",
                    "Equations in x and y work too: x²+y²=10. Type y with the ALPHA keyboard. y ≥ x² shades a region.",
                    "SHIFT = on the graph keypad offers <, >, ≤ and ≥.",
                    "+ Slider adds a letter you can drag between a minimum and maximum, for curves like y = a·x².",
                    "A letter you gave a value in the calculator (a=2) also works in a function, except x, y and r, which a graph uses itself.",
                    "A row such as a=2 on its own gives that letter its value instead of drawing anything; the row says it is stored. A letter with no value shows an error until you give it one or add a slider.",
                ),
                s(
                    "On the plot",
                    "Tap the plot to trace: it shows x and y for each function there. Set a tap step under Display to land only on multiples of it.",
                    "Lock sideways movement and a mostly sideways drag follows the trace while a vertical drag still scrolls.",
                    "Buttons at the bottom left draw a tangent line and shade an area. Save as image puts a picture in Pictures/Calculator.",
                    "Key points lists roots, intersections, minimums and maximums. Table lists values; add more tables with + Add table.",
                    "Points lets you add dots by typing x and y, and transformations move, resize, rotate or flip them and the functions.",
                ),
                s(
                    "Arrow diagram",
                    "Two ovals: values going in on the left, results on the right, one arrow per function.",
                    "Type the values as a list (1, 2, 5) or a range (-3..3, or 0..2 step 0.5). Tap a value to follow its arrows.",
                    "Each function is marked one-to-one or many-to-one. A cross shows a value the function cannot take.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.LOGEXP, "Log and Exp",
            "Logarithms, the laws of logs and powers, equations with them, and growth and decay.",
            listOf(
                s(
                    "The idea",
                    "log_b x asks: what power do I raise b to, to get x? So log₂ 8 = 3, because 2³ = 8.",
                    "ln is the logarithm to base e (2.718…). log₁₀ is the one on the calculator's log key.",
                    "The antilog goes the other way: b to the power y.",
                ),
                s(
                    "Logarithm page",
                    "Type the base b and the number x. It shows log_b x, ln x and log₁₀ x, and the working using the change-of-base rule.",
                    "Try b = 2 and x = 8: the answer is 3. Open Antilog to check it: 2 to the power 3 is 8.",
                    "x must be above 0 and b above 0, not 1. Otherwise the answer is shown as undefined.",
                ),
                s(
                    "Laws page",
                    "Pick Logarithm laws or Exponent laws and type your own numbers. Each law is worked out on both sides and marked ✓ when they agree, ✗ if they do not, and — when it is undefined.",
                    "This is for seeing the laws work, for example log(xy) = log x + log y.",
                ),
                s(
                    "Solve page",
                    "A·B^(Cx+D) = K: for example 3·2^(x+1) = 24 is A = 3, B = 2, C = 1, D = 1, K = 24. The answer is x = 2.",
                    "log_B(Cx+D) = K: for example log₂(x+1) = 3 is B = 2, C = 1, D = 1, K = 3. The answer is x = 7.",
                    "The Working section shows each step.",
                ),
                s(
                    "Growth page",
                    "P = P₀·e^(kt). Fill in three of P₀ (start), P (end), k (rate) and t (time) and leave one empty. It works out the empty one.",
                    "It also gives the doubling time (for growth) or the half-life (for decay, with a negative k).",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.MATRICES, "Matrices",
            "Grids of numbers: add, multiply, find determinants and inverses.",
            listOf(
                s(
                    "Your matrices",
                    "Tabs along the top hold your matrices (up to 10, each up to 6×6, named with capital letters). + adds one, ✕ removes one and Rename changes its letter.",
                    "The − and + buttons set the rows and columns. Then tap a box and type its number.",
                ),
                s(
                    "Calculating",
                    "Type a calculation in the line below the grid, such as A×B, A+B or det(A), and tap Calculate. Insert matrix ▾ pops up a list of your matrices to put into it.",
                    "Operations: + − ×, powers, det, inverse and transpose.",
                    "A bare ⁻¹, ᵀ, ^ or det( uses the matrix you are in: in matrix B, ⁻¹ means B⁻¹.",
                    "The sizes must fit: A×B needs A's columns to equal B's rows.",
                    "Store in puts the result into one of your matrices.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.INDEX, "Price index",
            "Index numbers for prices, such as how much dearer things are than in a base year.",
            listOf(
                s(
                    "Pages",
                    "Single: I = Q₁ ÷ Q₀ × 100. Leave one of Q₀ (base), Q₁ (now) and I empty to find it.",
                    "Table: one row per item with its name, base price, price now and weight. It gives each item's index, Σw, ΣIw and the composite index Ī = ΣIw ÷ Σw. Weights can be counts, percentages or pie-chart angles.",
                    "Missing: find one empty index or weight from the composite index.",
                    "Chain: I(2 on 0) = I(1 on 0) × I(2 on 1) ÷ 100, and moving a series to a new base year.",
                    "Aggregate: Laspeyres, Paasche, Fisher, Marshall–Edgeworth, Dutot, Carli and Jevons from prices and quantities.",
                    "Real value: an amount in base-year money.",
                ),
                s(
                    "Rows",
                    "The small bin at a row's top right deletes it. + Item at the bottom adds one (up to 30).",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.SEQUENCES, "Sequences",
            "Arithmetic and geometric sequences, formulas and rules, with sums.",
            listOf(
                s(
                    "Pages",
                    "Arithmetic: enter the first term a, the difference d and n. It gives the nth term, the sum of n terms and the first terms. Fold-away sections test whether a number is a term, and find a and d from two terms.",
                    "Geometric: a, r and n the same way, plus the sum to infinity (or 'none' when r is not between −1 and 1).",
                    "Formula: a formula in n such as n^2+1, from one n to another. It gives the first terms, the count, the last term and the sum.",
                    "Rule: the next term from the one before. Use a for the previous term and n for the position, such as 2*a+1.",
                ),
                s(
                    "Notes",
                    "Sums also appear as fractions where they are simple.",
                    "A series whose terms die away is noted as 'looks like it adds up to about…'. That is a numerical hint, not a proof.",
                    "Up to 100,000 terms in a run.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.STATISTICS, "Statistics",
            "Results for a list of numbers, charts, and probability.",
            listOf(
                s(
                    "Data page",
                    "Type numbers in the box, separated by commas (4, 7, 9), and tap Add. The results for the whole list appear below: mean, median, spread and quartiles.",
                    "Tap a value in the table to remove it. Clear list empties it.",
                    "Tabs along the top each keep their own list, charts and probability boxes. + opens a new tab on a setup screen; tap the open tab again to rename it.",
                    "Plot on graph adds the list to the current graph as points (position, value), the first 100.",
                ),
                s(
                    "Charts page",
                    "Choose Histogram, Box plot or Scatter. Each opens on a set-up first: the start, end and step (blank is automatic). Setup / Chart switches between the two.",
                    "Tap a histogram bar to list the values in it. The box plot shows Q1 and Q3 in one row.",
                    "Scatter has x and y ranges, and tapping a point shows its value.",
                ),
                s(
                    "Probability page",
                    "Choose Normal, Inverse normal or Binomial and fill in the boxes (for example lower, upper, mean and deviation).",
                    "Your values and chart set-ups are kept between sessions.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.TRIG, "Trigonometry",
            "A unit circle you can move around, a list of identities, and a checker for your own.",
            listOf(
                s(
                    "Unit circle",
                    "The hand turns only with the round handle at its end, which slides along the circle, or by typing in the angle box. Dragging anywhere else moves the view, and pinching zooms.",
                    "The angle box takes degrees or radians (π/6 works). The small deg / rad button inside it switches between them.",
                    "Snap, to its right, makes the hand land on multiples of a step in the unit you are in. Blank is free. Degrees and radians each keep their own step.",
                    "Buttons at the top right: lock the view, draw the tangent line, show the Values window (sin, cos, tan, csc, sec, cot; drag it where you like) and reset the view.",
                    "Details (angle in both units, quadrant, reference angle) folds away.",
                ),
                s(
                    "Identities",
                    "An identity is a rule that is true for every angle, such as sin²A + cos²A = 1. Pick a group (Pythagorean, double angle, sum and difference and so on).",
                    "Type angles A and B in degrees. Each identity shows both sides worked out at those angles, and whether they agree.",
                    "Seeing the two numbers match is a good way to learn what the identity says.",
                ),
                s(
                    "Check",
                    "Test your own: type both sides using x for the angle, for example sin(2*x) on the left and 2*sin(x)*cos(x) on the right.",
                    "Multiply with *, powers with ^. Choose whether x is in degrees or radians.",
                    "It compares the two sides at 13 angles and says Equal or shows an angle where they differ. That is a numerical check, not a proof.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.VECTORS, "Vectors",
            "Vector arithmetic, points and lines in 2 to 10 dimensions.",
            listOf(
                s(
                    "Setup",
                    "Tabs along the top each keep their own vectors. + opens a new tab on a setup screen where you name it and choose the number of components; tap the open tab again to change the name.",
                    "The drop-down at the top right sets the number of components (2 to 10), for Operations, Points, Lines and Plot.",
                ),
                s(
                    "Pages",
                    "Operations: a + b, a − b, k·a, lengths (exact, like 2√5, for whole-number vectors), unit vector, dot product, angle between, projection, parallel and perpendicular checks, cross product and areas, and the angles with each axis.",
                    "Points: the vector PQ, the distance, the midpoint, and the point that divides PQ in the ratio m : n (a negative ratio goes outside the segment).",
                    "Lines: r = A + t·d, the distance from a point to the line, the foot of the perpendicular, whether a point is on the line, and the point at a given t.",
                    "Three vectors: a·(b×c), box and tetrahedron volumes, a coplanar check and the vector triple products.",
                    "Direction: components to length, angle and bearing, and back, in degrees or radians.",
                    "Plot: a and b (and a + b, a − b, a × b, a on b, whichever you tick) drawn as arrows from the origin. Two components give a flat plot you drag and pinch; three give a 3D view you drag to turn, with dotted lines dropping each tip onto the floor. With more components the first two or three are drawn.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.VENN, "Venn diagram",
            "Shows how up to four sets overlap, and lists unions, intersections and differences.",
            listOf(
                s(
                    "Tabs and setup",
                    "Tabs work like the graph's: + for a new one, ✕ to close. They and everything in them are kept.",
                    "A new tab opens on a setup screen for its name, the number of sets (2 to 4) and each set's name. Setup on the page changes them later.",
                ),
                s(
                    "Pages",
                    "Sets: type the elements of each set, separated by commas. No set holds elements that are in none of the sets.",
                    "Diagram: pinch to zoom and drag to pan. Tap a region, or the empty space inside the box, to list its elements. The round button resets the view.",
                    "Results: union, intersection, differences and symmetric differences.",
                    "Up to 500 elements per set. Elements are compared as text, and numbers by value.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.HISTORY, "History",
            "Your last 500 calculations, kept after you close the app.",
            listOf(
                s(
                    "Using it",
                    "Long-press any text in an entry to select and copy it.",
                    "Edit brings the expression back into the calculator. Use answer puts the result into the calculator (for plain numbers).",
                    "✕ deletes one entry; Clear all deletes everything.",
                    "Converter results saved with Save to history appear here too.",
                ),
            ),
        ),
        GuideEntry(
            GuideTopic.SETTINGS, "Settings",
            "Change how the app looks and feels.",
            listOf(
                s(
                    "Options",
                    "Theme (follow the phone, light, dark or black), colour (including colours from your wallpaper) and button shape (circle, rounded or square).",
                    "Button spacing and button text size, with a preview of the keypad underneath.",
                    "Angle unit for the calculator: DEG, RAD or GRA. New graph tabs start in it, and each tab then has its own button.",
                    "Vibrate on key press.",
                    "Reset appearance puts the look back to the defaults.",
                    "The phone keyboard switch is the keyboard icon in the top bar.",
                ),
            ),
        ),
    )
}
