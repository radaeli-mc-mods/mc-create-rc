# Create: RC

Reusable minimal project foundation for NeoForge 21.1.265 and Minecraft 1.21.1.

## Start a new project

1. Copy this folder to a new project directory.
2. Update the project values in `gradle.properties` (`mod_id`, name, version,
   package, authors, description, and license).
3. Rename `src/main/java/com/radaeli/create_rc/neoforge/CreateRcMod.java` and
   its package to match the new mod ID.
4. Update the `MOD_ID` constant and the labels in `.vscode/tasks.json`.
5. Set `rootProject.name` in `settings.gradle`.

The resource metadata is expanded from `gradle.properties` during the build.
The Java entry point is intentionally the only source file; add gameplay code
after the project identity has been replaced.

## Development

- Build: `./gradlew build` (Windows: `gradlew.bat build`)
- Run client: `./gradlew runClient` (Windows: `gradlew.bat runClient`)
- VS Code: use `Create: RC: Build` or `Create: RC: Run NeoForge Client` from
  the task runner.

The GitHub Actions workflows run the build for pull requests, create semantic
version tags for Conventional Commit changes merged to `main`, and publish a
release containing the built mod JAR for each tag.
