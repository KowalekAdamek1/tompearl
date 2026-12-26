# TomPearlCheats

- Minecraft: 1.21.11
- Loader: Fabric
- Java: 21
- GUI: Right Shift
- Categories: All, Combat, Movement, Player, Render, World, Misc

The current source update expands the GUI catalogue to include the full module list recovered from the earlier design. This is a catalogue/UI milestone, **not a claim that every listed feature is implemented**. Each module still needs its own event hooks, settings, and behavior before it can be considered functional. Do not use unfinished toggles as proof that a feature works.

## Build

Use Java 21 and Gradle 9.2.1 or newer compatible with the configured Fabric Loom version. Run `gradle build`; the remapped mod JAR is produced in `build/libs/`. GitHub Actions runs the same build automatically.

## Module categories

Combat, Movement, Player, Render, World and Misc. Module names and descriptions are centralized in `ModuleRegistry.java`.
