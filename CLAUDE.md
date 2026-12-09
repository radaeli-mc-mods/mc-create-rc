# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Current state

This is a NeoForge 1.21.1 mod (Java 21) named `Create: RC`. Phases 1 to 8 are implemented and await in-game validation; see `docs/VALIDACAO-FASE-1.md` to `docs/VALIDACAO-FASE-8.md`. Their code lives in `src/main/java/com/radaeli/create_rc/registry`, `rcu`, `pairing`, `permissions`, `session`, `pilot`, `control`, `loading`, `fpv` and `integration`, with client-only code in `client` and `mixin/client`. There is no lint or format configuration. Phase 0 proofs of concept live in a separate `src/poc` source set (never packaged in the mod JAR); status and findings are in `docs/DISCOVERY-TECNICO.md` and `docs/ARQUITETURA.md`. Dependencies are pinned in `gradle/pinned-artifacts.properties` (`.\gradlew.bat verifyPinnedDependencies`).

The intended gameplay is specified in `docs/creaet-rc-prd.md` (PRD, Portuguese) and `docs/PLANO-IMPLEMENTACAO.md` (phased plan). The plan starts with discovery proofs of concept before any RCU, pairing, or session code is written. Treat those documents as the source of requirements, and keep PRDs and plans in the repo rather than publishing them to `mod-docs`.

## Commands

Windows is the primary environment; use `gradlew.bat`, or `./gradlew` on other platforms.

- Build: `.\gradlew.bat build`. Output is `build/libs/create_rc-<version>-neoforge.jar` plus a sources jar.
- Run client: `.\gradlew.bat runClient` (game directory `runs/client`).
- Run dedicated server: `.\gradlew.bat runServer` (game directory `runs/server`, `--nogui`).
- POC GameTests: `.\gradlew.bat runPocGameTest [-Pintegrations=tweaked]` (server-side POCs 01, 02, 06; world in `runs/poc-gametest` is wiped each run).
- RCU GameTests: `.\gradlew.bat runGameTest` (`src/gametest`; world in `runs/gametest` is wiped each run). Each test has its own batch, because `RcuScene` keeps shared static state that one test's cleanup would clear for the others. Add `-Pintegrations=tweaked,curios,ftbchunks` (or `all`) to run them with the optional mods loaded.
- Unit tests: `.\gradlew.bat test` (`src/test`; plain JUnit with no Minecraft classes).
- Lint: none configured.
- Override the version for a build: `-Pmod_version=X.Y.Z` (the release workflow does this).

CI runs `./gradlew build --no-daemon --no-parallel --console=plain`. Match those flags when reproducing CI locally. The VS Code tasks also set `GRADLE_USER_HOME` to `.gradle-create_rc`.

## Project identity

`gradle.properties` holds the identity: `mod_id`, `mod_name`, `mod_version`, `mod_group_id`, plus the pinned `minecraft_version` (1.21.1), `neoforge_version` (21.1.265, the minimum Curios 9.6.1 needs; it is also the mod's declared minimum), and `java_version` (21). `processResources` expands these values into `META-INF/neoforge.mods.toml` and `pack.mcmeta`. The archive name is `${mod_id}-neoforge`.

If `mod_id` changes, these must change together: the `MOD_ID` constant and entry class package, `rootProject.name` in `settings.gradle`, and the labels in `.vscode/tasks.json`.

## Release pipeline

Commit messages on `main` drive releases, so they must follow Conventional Commits.

- `.github/workflows/auto-tag.yml` runs on every push to `main`. It reads the latest `v*` tag and bumps it from the commits since that tag: `feat:` gives minor, `fix:` or `perf:` gives patch, and `!` or `BREAKING CHANGE:` gives major. While the major version is 0, a breaking change bumps minor instead. Other commit types create no tag. If no tag exists yet, the first tag is `v` plus `mod_version` from `gradle.properties`.
- Pushing a `v*` tag triggers `release-on-tag.yml`, which builds with `-Pmod_version` and publishes the JAR to a GitHub Release.
- `gradle.properties` `mod_version` is not updated by the pipeline. It only seeds the first tag.
- `pr-checks.yml` runs the full build for pull requests targeting `main`.

## Architecture

- `CreateRcMod` is the only entry point. It is annotated `@Mod(MOD_ID)`, and the `neoforge` subpackage marks this as loader-specific code. The README says to keep this the only source file until the project identity has been replaced.
- `build.gradle` applies the ModDevGradle plugin (`net.neoforged.moddev` 2.0.144). The `neoForge` block declares the `client` and `server` run configurations and maps the main source set to `mod_id`. The Java toolchain is pinned to `java_version`.
- `settings.gradle` resolves plugins from the Gradle plugin portal and `maven.neoforged.net`.
- Implemented in phase 1: the RCU block with a persistent UUID, and the server-authoritative index (`RcuRegistry`, `RcuIndex`, `RcuSavedData`). Implemented in phase 2: pairing (`pairing`), permissions and `/create_rc rcu access` (`permissions`), and session states, limits and the `PilotSessionManager`/`FpvSessionManager` contracts (`session`). Implemented in phase 3: Linked Controller piloting (`pilot`, `control`). Implemented in phase 4 (`loading`): sessions on a sublevel installation hold a reference (`LoadReferences`), `LoadingService` and `SublevelLoader` keep the sublevel and its chunks loaded with vanilla region tickets plus a Sable force ticket, with a grace period, quotas and admin config (`LoadingConfig`, `create_rc-server.toml`); `/create_rc loading` is the read-only diagnostic. Sessions on an unloaded sublevel wait in `LOADING`. Implemented in phase 5 (`fpv`): the FPV camera block and its in-memory `CameraRegistry` (cameras on the RCU's sublevel, or static cameras linked to a static RCU within 32 blocks), the per-observer server mini-tracker `RemoteViewTracker` that wraps vanilla and Sable packets in `RemoteBatchPayload`, `FpvService` for FPV session state, and on the client a second `ClientLevel`/`LevelRenderer` (`client/fpv/RemoteView`) swapped in per frame with the virtual camera pose. `/create_rc fpv view|stop|status` is the diagnostic path that needs no goggles. Implemented in phase 6 (`fpv/goggles`): FPV Goggles worn in the vanilla helmet slot, bound to an RCU like a controller but never counted as one (`PairableItems.isController`), and a configurable FPV key (`client/fpv/FpvKeys`, default `O`) that sends a TOGGLE the server resolves from the worn goggles; FPV and pilot sessions are independent. Link range (`range`, see `docs/VALIDACAO-ALCANCE.md`): a pilot is routed by `RemoteSignalRouter` only while the same player has an active FPV session on that installation and the setup's `LinkRange` reaches it (unlimited for now); without FPV the controller keeps Create's native range, and `control/ReleaseRepair` clears inputs left on receivers that moved out of native range while held. A diagnostic range readout (`client/fpv/ReachHud`) is off by default (`debug.reachHud` in `create_rc-client.toml`). Implemented in phase 7: camera switching keys (`FpvService.cycle`, `Activity.CAMERA_*`), the camera's default FOV on the block through Create's value box (`FpvCameraBlockEntity` is a `SmartBlockEntity`), per-player FOV overrides kept on the client (`client/fpv/FovOverrides`), the FPV HUD and signal screen (`client/fpv/FpvHud`, fed by the server's `Status` payload and an `Echo` round trip; pure rules in `fpv/FpvSignal`, `StreamCoverage`, `EchoLatency`, `camera/FovSteps`), and body sound routing while observing (`client/fpv/FpvAudio`, `mixin/client/ClientLevelSoundMixin`). Implemented in phase 8 (`integration`): Create: Tweaked Controllers pilots like the Linked Controller (`pilot/ControllerKind` by registry name, the kind sent in `PilotActivityPayload`, `mixin/TweakedControllerServerHandlerMixin` feeding buttons and 0..15 axes into separate `RemoteSignalRouter` channels); Curios lets the goggles count from any `head` slot and from a dedicated `fpv_goggles` slot added to players (`fpv/goggles/GogglesSlots` picks one pair: helmet, then dedicated, then head); FTB Chunks claims are a `PermissionService.ClaimPolicy` judged at the RCU's world chunk on every session check (outcome `PROTECTED`, close reason `PROTECTED_AREA`). Still planned: phase 9 onward (lifecycle, failsafe and edge cases). The plan also requires the mod to run for a single loader (NeoForge) and a single Minecraft version.
- Create, Sable, and Create Aeronautics are required dependencies, as is `r_ui_lib` on the client only (declared `side="CLIENT"`; it draws the RCU access screen, so keep its class references inside `client`). Tweaked Controllers, Curios, and FTB Chunks are optional. Their exact artifacts are pinned in `gradle/pinned-artifacts.properties`. `build.gradle` adds the required ones at compile and run time; the optional ones are always compile-only and reach the run configurations only when `-Pintegrations=...` is given. Optional integrations must be absent-safe: only `integration/tweaked`, `integration/curios` and `integration/ftbchunks` may reference their classes, called after `integration/Integrations` says the mod is loaded, and `OptionalIsolationTest` fails the build otherwise. Mixins into optional mods are gated in `CreateRcMixinPlugin`.
- The plan says not to create the packages the PRD proposes ahead of need.
