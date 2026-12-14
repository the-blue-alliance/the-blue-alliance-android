# Local Development Notes

## Local Backend

The TBA web server (backend + frontend) is checked out at `~/code2/the-blue-alliance` (start it with `docker compose up -d` there). When the app targets the local dev server (e.g. `http://10.0.2.2:8080` in the emulator), requests go to that container. Point the debug build at it with `tba.url.debug=http://10.0.2.2:8080/` and `tba.api.key.debug=tba-dev-key` in `local.properties`.

**Seeding data.** The backend's `/local/bootstrap` dev tool copies data from prod; it needs a prod read key (thebluealliance.com/account). A plain `GET localhost:8080/local/bootstrap` also creates the `tba-dev-key` read key. Then POST one key at a time (`frc254`, `2024micmp4`, a match key, or a whole year like `2026`):
```bash
curl -X POST localhost:8080/local/bootstrap --data-urlencode bootstrap_key=2026 --data-urlencode apiv3_key=<prod-read-key>
```
A full year queues thousands of tasks and takes ~25 min to drain (watch http://localhost:8000/taskqueue); API responses stay stale until the `cache-clearing` queue empties. It pegs the `tba` container's CPU and memory, so don't run Gradle builds while it drains.

**Persistence gotcha.** dev_appserver keeps the datastore in SQLite at `/tmp/appengine.demo-test.root` *inside the `tba` container*, not in the `datastore` service's volume. `stop`/`start` keeps it, but anything that recreates the container (`down`, `up --build`, config changes) wipes it. To keep it, mount a named volume there with a local, untracked `docker-compose.override.yml`. The volume root must be mode `700`, or dev_appserver silently falls back to an unpersisted `…root.1` dir.

## Testing Signed-In Features Locally

Signed-in features (myTBA favorites/notifications — anything gated on `isSignedIn` / Firebase
Auth) are testable locally **without a real Google account**. Debug builds wire Firebase Auth to
the local emulator: `AuthModule` calls `useEmulator("10.0.2.2", 9099)` whenever `BuildConfig.DEBUG`.

1. Make sure the local stack is up — the Docker Compose backend includes the Firebase Auth
   emulator on `:9099`. Check: `curl -s localhost:9099` returns `200`.
2. Install + launch via the script — `scripts/install-and-launch.sh`, or `scripts/emu launch <component>`
   after a build. This grants Android 17's `ACCESS_LOCAL_NETWORK`; **without it the app can't reach
   `10.0.2.2`** (the backend *or* the auth emulator), so sign-in silently fails.
3. In the app, tap **Sign in with Google**. In debug this calls `MainActivity.signInWithEmulator()`,
   which signs in a fake user (`user@thebluealliance.com`) against the emulator — no OAuth dialog.

`isSignedIn` is then true and the myTBA tabs render (otherwise the screen shows only the sign-in
prompt). For myTBA data to sync, point `tba.url.debug` at the local backend (`http://10.0.2.2:8080/`).

## Build Commands

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug   # always install to emulator after building
./gradlew :app:testDebugUnitTest
```

After installing a debug build, always relaunch the app on the emulator with `scripts/emu launch`
(it also grants Android 17's `ACCESS_LOCAL_NETWORK` so the `10.0.2.2` local backend stays reachable):
```bash
scripts/emu launch com.thebluealliance.androidclient.development/com.thebluealliance.android.MainActivity
```

## Emulator Interaction

Use `scripts/emu` (a Python CLI included in the repo) instead of raw `adb` commands. It provides text-based UI element matching which is far more reliable than guessing pixel coordinates.

```bash
scripts/emu screenshot screenshots/<name>.png   # capture screenshot
scripts/emu find "text"                          # find UI elements by text
scripts/emu tap "text"                           # tap element by text (must match exactly one)
scripts/emu tap-xy <x> <y>                       # tap at exact device pixel coordinates
scripts/emu back                                 # press BACK key
scripts/emu list                                 # dump full UI hierarchy as readable tree
scripts/emu logcat --tag <tag> --grep <pattern> -n <count>  # filtered logcat
scripts/emu launch <package/activity>            # force-stop and start activity
scripts/emu drag-hold <x1> <y1> <x2> <y2> --shot <path> [--at 0.25 0.5 ...] [--cancel]
                                                 # screenshot with the finger still down
```

Use `find` before `tap` to verify unique matching; use `list` to explore the UI hierarchy.

## PR Screenshots (before/after in PR descriptions)

This is the standard way to put before/after screenshots in a PR — WITHOUT committing
image files. Images live on an orphan `screenshot-assets` branch (its own history, never
merged) and serve from `raw.githubusercontent.com`, so they render inline in the PR body.
Release assets do NOT work here — the org has immutable releases enabled.

```bash
# Uploads images, then rewrites the PR body's screenshot block in place.
scripts/pr-screenshots.sh --pr <N> \
  --row "Label" before.png after.png \   # one table row: Before | After | Diff (repeatable)
  --shot "Label" single.png              # a single image, listed after the table (repeatable)
```

Every visual change gets the same evidence: one table where each row shows **Before |
After | Diff** side by side. The script computes the diff itself (changed pixels in
magenta over a dimmed "after", with the % of pixels changed under it), so don't make or
upload diff images by hand. Capture before and after from the same screen state at the
same size; the script refuses a size mismatch. Use `--shot` only for states with no
"before". Needs python3 + Pillow; `--no-diff` drops the column.

If the change touches anything that moves (tab swipes, back gestures, sheets or bands
behind content), add rows for frames taken mid-gesture, since a screen at rest can look
identical while the motion is broken. `scripts/emu drag-hold` holds the finger down
while it captures, e.g. `--at 0.15 0.5 0.9` for a swipe filmstrip. Start at x=0 for a
predictive back preview; `--cancel` calls the back off.

Omit `--pr` to just print the markdown. Re-runs cleanly replace the
`<!-- screenshots:start/end -->` block. Works on fork PRs too (run as a maintainer).
The script never touches your working tree, index, or current branch (pure git plumbing
into the asset branch). Each filename is content-hashed so GitHub's image proxy can't
serve a stale cached copy.

**Getting real data for the shots.** Use the seeded local backend (see Local Backend), or point
the *debug* build at prod with a personal read key (thebluealliance.com/account) in
`local.properties`, then rebuild:
```
tba.url.debug=https://www.thebluealliance.com/
tba.api.key.debug=<your-read-key>
```
Drive navigation with deep links — more reliable than tapping, and in-app search only
matches teams/events you've already browsed:
```bash
adb shell am start -n com.thebluealliance.androidclient.development/com.thebluealliance.android.MainActivity \
  -a android.intent.action.VIEW -d "https://www.thebluealliance.com/event/2024micmp4"
```

**Flushing the asset branch when it gets too full.** Assets accumulate on the branch
forever. To reset it (the script recreates it on the next run):
```bash
git push origin --delete screenshot-assets
```
This breaks image links in any *already-merged/closed* PRs that referenced old assets, so
only flush when those are done. Open PRs you still care about should be re-screenshotted
after a flush.

**Heads-up:** the Docker backend + a Gradle build + the emulator running together can OOM
the machine (containers exit 137). Build with Docker stopped, then start it (or hit prod)
only when capturing.

## Android Documentation

When researching Android APIs, libraries, or best practices, use `android docs search "<query>"` and `android docs fetch "<url>"` instead of web search. This is an offline curated knowledge base that has up-to-date, authoritative Android documentation.

## Architecture

- **UI:** Jetpack Compose with Material 3, MVVM via `@HiltViewModel`
- **DI:** Hilt — modules in `di/`, `@Singleton` repositories
- **Data layer:** Room DB (`TBADatabase`) ← DAOs ← Entities; Retrofit API (`TbaApi`) ← DTOs
- **Repositories** bridge API ↔ Room: fetch from API, store entities, expose `Flow`s of domain models
- **Navigation:** Type-safe Compose navigation with `Screen` sealed class

### Adding a new data type (pattern to follow)

1. Entity in `data/local/entity/` — `@Entity` data class
2. DAO in `data/local/dao/` — `@Dao` interface with observe/insert/delete
3. Register entity + DAO in `TBADatabase`, bump version
4. Provide DAO in `di/DatabaseModule`
5. Add repository methods (or new repository) in `data/repository/`
6. Wire into ViewModel
