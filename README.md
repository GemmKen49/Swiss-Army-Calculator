# Offline Calculator

Android calculator (Kotlin, Jetpack Compose), Android 12+. No permissions, no internet.

Scientific calculator with textbook display and several answer lines, graphing (trace,
roots, intersections, table), unit conversion, persistent history (last 500), customisable look.

## First-time setup
1. Repo **Settings > Secrets and variables > Actions > New repository secret**:
   add `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.
2. Add `build.yml` as `.github/workflows/build.yml`.
3. Upload `calculator.zip` to the repo root on the default branch (`main`).

The workflow extracts the zip, commits the files, deletes the zip, runs the tests and
builds a signed APK. Download it from the run page under **Artifacts**.
Run it by hand from **Actions > Build Calculator > Run workflow**.

## Updating
Upload a new `calculator.zip`. Files that came from the previous zip and are no longer
in the new one are removed (tracked in `.zip-manifest`). The workflow never changes
files in `.github/workflows`; replace `build.yml` by hand when a new one is provided.

## Customising
| What | Where |
|---|---|
| Colours, button shapes, text sizes | `app/src/main/kotlin/com/avesdrop/sigma/ui/theme/Style.kt` |
| Calculator keys and their SHIFT / ALPHA functions | `.../calc/ScientificKeys.kt` |
| Graph and converter keys | `.../ui/common/KeyLayouts.kt` |
| Units and categories | `.../convert/Units.kt` |

Theme, colour, button shape, spacing and text size can also be changed in the app. Buttons are square by default (Settings changes that; a shape you chose earlier is kept).
The app id is `com.avesdrop.sigma` (set in `app/build.gradle.kts`); the launcher icon is `app/src/main/res/drawable/ic_launcher_foreground.xml`, a white sigma on the colour in `values/colors.xml`.

## Using the calculator
- The keypad has two layouts: number pad and function keys. Switch with `ƒ(x)` / `123`.
- Gold labels need SHIFT. ALPHA opens a QWERTY keyboard (memories A–F, X, Y, M, and `=`).
- Top bar: home, phone keyboard, undo and redo (separate for each screen), the **info guide**, History and Settings.
- The info button (ⓘ, beside History) opens the guide as a full page. From a tool it opens on that tool's entry; from the home screen it
  opens on the list of every entry. `‹ All topics` (or the system back gesture) returns to the list, and from there any entry can be
  opened. The top bar's back arrow closes the guide. The text is in `.../guide/Guide.kt` if you want to change it.
- SHIFT Ans (DRG) switches DEG / RAD / GRA.
- `⏎` adds a line. After `=`, the next key starts a new line; an operator starts it with `Ans`.
- Tap an answer to cycle fraction, mixed number and decimal.
- ∫, d/dx and Σ use `X`. Set the angle unit to RAD for calculus with trigonometry.
- SOLVE (SHIFT CALC) solves for `X`. CALC asks for each memory's value.
- STO and RCL ask which memory to use.
- `a=2` on its own stores 2 under the letter a. Every letter works (`a` and `A` are different); `e` (Euler's number), `E` (×10ⁿ) and `X`
  (SOLVE) keep their jobs and say so if you try. The value can be an expression, e.g. `b=a+1`; assigning again replaces the value, and lines
  above keep the answers they had. Letters are the same store as STO names, so RCL lists them, and they can be used in graph functions
  (except x, y and r).
- A letter with no value yet stays a letter and the expression is tidied up: `a+1` gives `a+1`, `a*2` gives `2a`, `a+1+1` gives `a+2`,
  `(a+1)^2` gives `a²+2a+1`. It works for sums of terms with up to 4 letters; anything else, such as `sin(a)` or `1/a`, is shown as typed.
  Letters that cancel (`a-a+3`) give an ordinary number.
- SHIFT Σ types `±`. An answer with ± shows both readings, e.g. `3  or  -1` for `1±2`. Up to three ± signs per line.
- Not included: a complex-number mode.

## Graphs
Each tab keeps its own name, type (standard, radial or arrow diagram), ranges, grid steps and functions.
An **arrow diagram** draws two ovals, the values going in on the left and the results on the right, with one arrow per
y = f(x) function in its colour. Set the values under Display or in the box above the diagram: a list like `1, 2, 5`, a range
like `-3..3`, or a range with a step like `0..2 step 0.5` (up to 40 values; numbers may be expressions such as 2π).
Tap a value to follow its arrows; below the diagram each function is marked one-to-one or many-to-one, and a cross marks
a value the function cannot take. Points, key points and tables belong to the other types, so they are hidden here.
A new tab opens on these settings; change them later under **Display**.
The axis scale is even (1 : 1) by default; it can be a custom x : y ratio or stretched.
The angle button on the plot switches that tab between DEG, RAD and GRA.

## Notes
- Each graph tab has its own angle unit (the DEG / RAD / GRA button). A new tab starts in the unit chosen in Settings, which is DEG at first.
- `200+10%` gives 220. `E` means scientific notation (`1.5E3`); `e` is the constant.
- Signing: keep a private backup of your keystore values. Without the same key,
  Android will not install an update over the existing app.

## Modes, memories and number bases
- The app opens on **Home**, a list of everything it can do in two columns, in alphabetical order. The home icon at the top left
  (beside the keyboard icon) returns there; the bottom navigation bar is gone.
- Home is also how you switch modes: its cards open the Calculator, Graph, Converter, Equation solver,
  Matrices, Statistics or Venn diagram directly. There is no separate Mode button.
- The small ▾ / ▴ key at the end of each keypad's top bar collapses or opens the keypad; it is remembered.
- **Equation solver**: a setup screen comes first. Pick the type (polynomial, simultaneous or any equation)
  and the degree or number of unknowns from drop-downs (degree up to 10, up to 10 unknowns), then Create.
  Each equation is a row of boxes in a sideways scroller, with a delete icon at its top right and
  "+ Equation" below (up to 20 equations). Simultaneous systems may have more equations than unknowns
  (closest fit if no exact answer) or fewer (answers in terms of the free unknowns).
  "Any equation" also does plain calculations, and solves polynomials exactly.
  Letters work here too: a stored letter counts as its number, a box or equation line such as `a=2` stores it
  (`x=5` is still an equation), and a letter with no value stays in the answer (`a·x + 1 = 7` gives `x = 6 / a`; boxes
  keep letters for polynomials up to x², other types ask for a value).
- **Matrices**: tabs along the top create, rename and remove matrices (up to 10, up to 6×6, capital-letter names).
  "Insert matrix" pops up a list of matrices to type into the calculation. Operations: + − ×, powers,
  det, inverse, transpose. A bare `⁻¹`, `ᵀ`, `^` or `det(` uses the matrix you are in (in matrix B, `⁻¹` means B⁻¹).
  The keypad has Ans and = ; ( and ) sit in its top bar.
- **Trigonometry** (Home card): the **Unit circle** page is a space like the graph's. The hand turns only with the round handle at its
  end (it moves along the circle) or with the angle box; drag anywhere else to move the view, pinch to zoom. The angle box takes degrees or radians (`π/6` works); the unit button inside its left end switches
  between them. **Snap** at its right is a step in that unit (blank is free). Degrees and radians each keep their own snap step in that one box (a step that does not divide a full turn, such as 0.1 rad, stops at its last multiple and then goes to 0): it shows the step for the unit you are in. Buttons at the top right: lock
  (sideways, up and down, zoom), tangent line (drawn in green like the sin and cos lines: the hand carried on to the line x = 1), a floating **Values** window you can drag around (sin, cos, tan, csc,
  sec, cot as exact values for multiples of 15° and as decimals, plus the point), and reset view. The **Details**
  section (angle in both units, quadrant, reference angle, same-direction angles) folds away and is remembered.
  **Identities** lists Pythagorean, reciprocal, negative-angle, complementary, supplementary, sum and difference,
  double, triple and half angle, power-reduction, product-to-sum and sum-to-product identities, and tests both
  sides at your own angles A and B. **Check** compares two expressions in x that you type, such as `sin(2*x)` and
  `2*sin(x)*cos(x)`, at 13 angles. That is a numerical check, not a proof.
- **Sequences** (Home card): pages for **Arithmetic** (a, d, n gives the nth term, the sum of n terms and the first terms;
  fold-away sections tell whether a number is a term and find a and d from two terms), **Geometric** (a, r, n the same way,
  plus the sum to infinity, or "none" when r is not between −1 and 1; two terms can give two options when the gap is even),
  **Formula** (a formula in n such as `n^2+1`, from n to n: the first terms, the count, the last term and the sum) and **Rule**
  (the next term from the one before: use `a` for the previous term and `n` for the position, such as `2*a+1`). Sums are
  also shown as fractions when they are simple. A series whose terms die away is noted as "looks like it adds up to about…";
  that is a numerical hint, not a proof. Up to 100,000 terms in a run.
- **Vectors** (Home card): browser-style tabs along the top (+ opens a new tab on a setup screen for its name and the
  number of components; tap the open tab again to rename it; ✕ closes). Each tab keeps its own vectors. The dropdown at the
  top right sets 2 to 10 components (for Operations, Points, Lines and Plot).
  **Operations**: a + b, a − b, k·a, lengths (exact surds such as 2√5 for whole-number vectors), unit vector, dot product,
  angle between, projection, parallel and perpendicular checks, cross product and areas (3 components, or the z part for 2),
  and the angles with each axis. **Points**: vector PQ, distance, midpoint and the point dividing PQ in the ratio m : n
  (a negative ratio goes outside the segment). **Lines**: r = A + t·d, the distance from a point to the line, the foot of
  the perpendicular, whether the point is on the line, and the point at a given t. **Three vectors**: a·(b×c), box and
  tetrahedron volumes, a coplanar check and the vector triple products. **Direction**: components to length, angle and
  bearing, and back, in degrees or radians. **Plot**: a and b from the Operations page, and a + b, a − b, a × b and the
  projection of a on b, drawn as arrows from the origin (tick the ones to show). Two components give a flat plot (drag to
  move, pinch to zoom); with three or more there is a 2D / 3D switch, and the 3D view turns when you drag, with a floor grid
  and dotted lines dropping each tip onto it. Higher sizes draw their first two or three components.
- **Price index** (Home card): **Single** (I = Q₁ ÷ Q₀ × 100: leave one of Q₀, Q₁, I empty), **Table** (a row per item
  with name, base price, price now and weight; each item's index, Σw, ΣIw and the composite index Ī = ΣIw ÷ Σw; weights can
  be counts, percentages or pie-chart angles), **Missing** (find one empty index or weight from the composite index),
  **Chain** (I(2 on 0) = I(1 on 0) × I(2 on 1) ÷ 100, and a series moved to a new base year), **Aggregate** (Laspeyres,
  Paasche, Fisher, Marshall–Edgeworth, Dutot, Carli and Jevons from prices and quantities) and **Real value** (an amount in
  base-year money). Rows have a small delete button at their top right and **+ Item** at the bottom (up to 30 rows).
- **Log and Exp** (Home card): **Logarithm** (log to any base, ln, log₁₀, the change-of-base working, and b to a power),
  **Laws** (tries the 8 logarithm laws or 6 exponent laws at numbers you choose and marks each ✓, ✗ or — when undefined),
  **Solve** (A·B^(Cx+D) = K or log_B(Cx+D) = K, with the working) and **Growth** (P = P₀·e^(kt): leave one of P₀, P, k, t
  empty and it is worked out, with the doubling time or half-life).
- **Functions** (Home card): browser-style tabs (a new tab asks for its name first; tap the open tab again to rename it), each
  with its own list of functions typed as text, e.g. `f(x) = 2x² - 3x + 1` and `g(x) = x + 4`. **+ Function** asks for a name
  (a letter and up to two digits, such as `h` or `f2`) and a function may call the ones above it (`h(3)`, `f(g(x))`). A
  letter other than x uses its stored value; with no value it stays in the answer (`f(2)` for `a·x` gives `2a`, solving
  `a·x + 1 = 7` gives `x = 6 / a`, a quadratic with letters gives the formula). Typing `a=2` in a function box or in the
  Solve equation stores a, as in the calculator. Pages: **Evaluate** (f(2), f(g(1)) …), **Solve** (an equation such as `f(x) = 11`, isolating x, factoring
  or using the quadratic formula, with each answer checked back in the equation), **Composite** (f∘g and g∘f expanded, with
  a numeric check), **Inverse** (swap and rearrange, with a warning where the inverse needs a restricted domain) and
  **Quadratic** (the formula step by step: discriminant, both roots, vertex, axis, intercepts, completed square and factors).
  Angles are in radians. Powers use `^` or superscripts; `√`, `sin`, `ln` and the like work as on the calculator.
- **Venn diagram**: browser-style tabs like the graph's (+ for a new one, ✕ to close; the tabs and everything typed in
  them are remembered). A new tab opens on a setup screen for its name, the number of sets (2 to 4) and each set's name;
  **Setup** on the page changes them later. Three pills switch the page (the choice is remembered per tab): **Diagram**
  fills the screen like the graph (pinch to zoom, drag to pan, tap a region or the empty space inside the box to list its
  elements; the round reset button is at its top right), **Sets** holds the comma-separated elements of each set and of
  **No set** (elements in none of the sets, drawn in a band under the diagram), and **Results** lists the union,
  intersection, differences and symmetric differences. Up to 500 elements per set; elements are compared as text, numbers by value.
- **Statistics**: browser-style tabs (a new tab asks for its name first; tap the open tab again to rename it), each with one
  list with results and quartiles, charts, and normal and binomial probability.
  The histogram and box plot open on a set-up (start, end and step; blank is automatic); tap a histogram bar to
  list its values. The box plot's Q1 and Q3 share one row. Scatter has x and y ranges, and tapping a point shows
  its value. Probability values and chart set-ups are kept between sessions.
- SHIFT RCL (STO) keeps a value under a name of up to 3 characters; RCL lists what is stored.
- ENG opens a wheel to choose the power of ten.
- Converter → Operations: bases 2–36 with + − × ÷, remainder, AND, OR, XOR, NOT and shifts (whole numbers).

## Graph tools
Tangent line and area shading (buttons at the bottom left of the plot), sliders you add (any free letter or symbol, with its own range and step),
labels beside traced points,
minimum and maximum under "Key points", and save as image (Pictures/Calculator).

## Graph functions
- Equations in x and y work too, e.g. `x²+y²=10` or `y²=x`: type `y` with the ALPHA keyboard. With `<`, `>`, `≤`
  or `≥` the region is shaded. Equations need a standard plot (not radial). Tracing marks where each equation meets the traced x; tables and key points use
  ordinary functions of x only.
- **+ Function** asks for a name (blank gives y1, y2 …) and a colour (blank is automatic; tap the swatch for a
  triangle colour wheel). Rows show the name and a colon, e.g. `y1:`. Tap the name to change it later.
- **+ Slider** sits to the left of **+ Function**.
- A row such as `a=2` on its own stores a instead of drawing anything (the row says so); the other rows can then use a.
  A letter with no value shows an error until it has one or has a slider.
- The graph keypad's `=` types an equals sign. SHIFT + `=` offers `<`, `>`, `≤` and `≥`. Write `y ≥ x²` or just
  `≥ x²`; only one symbol per function.

## Points, transformations, tables and view locks
- **Points** (graph page): add points by typing x and y; they show as dots named A, B, C …
- **Transformations**: move by, move to, resize, rotate or flip all points, a single point or one function
  (drop-downs for "Apply to" and "Do"). The original stays faded. Tracing, key points and the function tables use the original function.
- **Table**: tables lie sideways. "+ Add table" offers all functions together, points, changes between steps
  and an inequality check.
- **Display > Tap step** makes taps on the plot land only on multiples of the step.
- The lock button on the plot locks sideways movement, up and down movement or zoom, and sets the centre.
- Statistics > Plot on graph adds the list to the current graph as points (position, value), first 100.
- Whether the sliders section is open or closed, and which panel (Plot, Functions, …) you were on, is remembered for each graph tab.
- Points can have a one-character label of your own (blank = A, B, C …); a label already in use is refused.
- With sideways movement locked, a mostly sideways drag on the plot follows your finger as a trace, a mostly
  vertical drag still scrolls, and two fingers zoom.
- New graph tabs take the first free name ("Graph 1", "Graph 2" …).
- Boxes let go of their focus when there is nothing to type on: when the built-in keypad is folded away, or (with
  the phone keyboard switched on in Settings) when that keyboard is closed. Expanding the keypad again puts the
  focus back on the box the keys write to.
