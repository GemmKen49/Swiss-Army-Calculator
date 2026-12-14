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
| Colours, button shapes, text sizes | `app/src/main/kotlin/com/offline/calculator/ui/theme/Style.kt` |
| Calculator keys and their SHIFT / ALPHA functions | `.../calc/ScientificKeys.kt` |
| Graph and converter keys | `.../ui/common/KeyLayouts.kt` |
| Units and categories | `.../convert/Units.kt` |

Theme, colour, button shape, spacing and text size can also be changed in the app.

## Using the calculator
- The keypad has two layouts: number pad and function keys. Switch with `ƒ(x)` / `123`.
- Gold labels need SHIFT. ALPHA opens a QWERTY keyboard (memories A–F, X, Y, M, and `=`).
- Top bar: phone keyboard, undo and redo (separate for each screen), History and Settings.
- SHIFT Ans (DRG) switches DEG / RAD / GRA.
- `⏎` adds a line. After `=`, the next key starts a new line; an operator starts it with `Ans`.
- Tap an answer to cycle fraction, mixed number and decimal.
- ∫, d/dx and Σ use `X`. Set the angle unit to RAD for calculus with trigonometry.
- SOLVE (SHIFT CALC) solves for `X`. CALC asks for each memory's value.
- STO and RCL ask which memory to use.
- Not included: matrix, vector, statistics, complex and base-N modes.

## Graphs
Each tab keeps its own name, type (standard or radial), ranges, grid steps and functions.
A new tab opens on these settings; change them later under **Display**.
The axis scale is even (1 : 1) by default; it can be a custom x : y ratio or stretched.
The angle button on the plot switches that tab between DEG, RAD and GRA.

## Notes
- Graphs always use radians; the DEG/RAD switch applies to the calculator.
- `200+10%` gives 220. `E` means scientific notation (`1.5E3`); `e` is the constant.
- Signing: keep a private backup of your keystore values. Without the same key,
  Android will not install an update over the existing app.

## Modes, memories and number bases
- SHIFT AC chooses the mode: Calculator, Equation solver (polynomials to degree 6, 2–3 simultaneous
  equations, or any equation in x) or Matrices (A, B, C up to 4×4: + − ×, powers, det, inverse, transpose).
- SHIFT RCL (STO) keeps a value under a name of up to 3 characters; RCL lists what is stored.
- ENG opens a wheel to choose the power of ten.
- Converter → Operations: bases 2–36 with + − × ÷, remainder, AND, OR, XOR, NOT and shifts (whole numbers).

## Graph tools
Tangent line and area shading (buttons at the bottom left of the plot), sliders you add (any free letter or symbol, with its own range and step),
inequalities (+ Function, or tap a function's name), labels beside traced points,
minimum and maximum under "Key points", and save as image (Pictures/Calculator).
