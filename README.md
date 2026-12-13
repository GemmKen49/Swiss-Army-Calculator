# Offline Calculator

Android calculator (Kotlin, Jetpack Compose), Android 12+. No permissions, no internet.

Basic and scientific calculator, graphing (trace, roots, intersections, table),
unit conversion, persistent history (last 500), customisable look.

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
| Which keys appear and where | `.../ui/common/KeyLayouts.kt` |
| Units and categories | `.../convert/Units.kt` |

Theme, colour, button shape, spacing and text size can also be changed in the app.

## Notes
- Graphs always use radians; the DEG/RAD switch applies to the calculator.
- `200+10%` gives 220. `E` means scientific notation (`1.5E3`); `e` is the constant.
- Signing: keep a private backup of your keystore values. Without the same key,
  Android will not install an update over the existing app.
