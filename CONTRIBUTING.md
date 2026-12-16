# Contributing

## Development setup

The build pins a JDK 25 toolchain (`gradle/gradle-daemon-jvm.properties`) and
needs the Android SDK (compile SDK 37). Gradle is provided by the wrapper.

```bash
./gradlew testDebugUnitTest assembleDebug    # unit tests, then the debug APK
./gradlew testDebugUnitTest --tests 'com.phoenix.agent.PhoenixNodeAgentTest'
./gradlew installDebug                       # install on a connected device
```

Unit test reports are written to `app/build/reports/tests/testDebugUnitTest/index.html`.
The instrumented tests (`./gradlew connectedDebugAndroidTest`) need a device or
emulator and are not run in CI.

## Continuous integration

Every pull request and every push to `main` runs:

- **Build and test**: `./gradlew testDebugUnitTest assembleDebug` on JDK 25.
- **Repo hygiene**: rejects tracked build output (including APKs) and whitespace errors.

Both checks must pass before a pull request is merged. Pull requests are labelled
automatically from their title, and Dependabot proposes Gradle and GitHub Actions
updates every week.

## Conventions

- Branches and commit titles use a type prefix: `feat`, `fix`, `refactor`, `docs`, `test`, `ci`, `chore`.
- Keep pull requests to a single change, with tests for new behaviour and bug fixes.
- New tests must be deterministic: wait for a condition with a timeout rather than a fixed
  sleep, and bind servers to port `0`.
- Log lines passed to `onLog` are parsed by `MainActivity`; keep the documented prefixes
  stable (see the comment on `PhoenixNodeAgent`).
- Comments describe behaviour and contracts. Issue history belongs in commit messages and
  pull requests.

## Workflow

Every change goes through the same seven steps, one bounded change at a time.

1. **Inspect.** Assign yourself and open the files the work touches, and their tests.
2. **Validate.** Compare the description of the work with what the code does today. If
   they disagree, fix the description before writing code.
3. **Scope.** Confirm what is out of scope. Extra work found along the way becomes a new
   issue rather than growing this change.
4. **Implement.** Branch from an up-to-date `main` and make the smallest change that
   does the job.
5. **Test.** Run `./gradlew testDebugUnitTest assembleDebug` before pushing.
6. **Review.** Open a pull request. Its body says `Closes <repo>#<issue>`, or `Part of ...`
   when the issue needs several pull requests (only the last one says `Closes`). CI must
   be green.
7. **Merge.** Squash-merge with the pull request title as the commit title, with the change
   listed under Unreleased in `CHANGELOG.md` in the same pull request.

Branches are named `<type>/<issue#>-<slug>`, for example `feat/31-task-input`.
`<type>` matches the pull request title prefix: `feat`, `fix`, `refactor`, `docs`,
`test`, `ci`, `chore` or `tooling`.

Changes to what Core and the agents say to each other start with a spec pull request in
[Phoenix Core](https://github.com/Phoenix-Mesh/phoenix/blob/main/CONTRIBUTING.md#changes-that-cross-repositories).
Cross-repository references are written in full, for example
`Depends on Phoenix-Mesh/phoenix#31`.

## Minimum Android version

The agent supports Android 5.0 (API 21) and later, and is validated on a device running
Android 5.1. Do not raise `minSdk` for a dependency update. A library release that needs a
higher `minSdk` fails **Build and test** with "uses-sdk:minSdkVersion 21 cannot be smaller
than version 23 declared in library ...". When that happens, do not merge the pull request:
add an `ignore` entry for that version range in `.github/dependabot.yml` and close it.
Dependabot then proposes the newest release that still supports API 21.

## Dependency updates

Dependabot opens pull requests titled `chore(deps): ...` for Gradle (including the
version catalog, the Gradle wrapper and the Android Gradle Plugin) and
`chore(ci): ...` for GitHub Actions. Merge them when CI is green. They are not listed in
the changelog.

## Releasing

1. Set `versionName` and `versionCode` in `app/build.gradle.kts` and move Unreleased in
   `CHANGELOG.md` to a dated section for the new version.
2. Merge to `main` with CI green.
3. Tag the merge commit and push the tag:

   ```bash
   git tag -a v0.3.1 -m "Phoenix Android Agent v0.3.1"
   git push origin v0.3.1
   ```

4. Create the release from the tag in the GitHub UI and paste the changelog section.

Update the compatibility table in Phoenix Core's README when the protocol support changes.
