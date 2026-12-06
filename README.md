# Jasmine Client

A better, faster Minecraft client.

## Features
- Optimized rendering and performance
- Custom HUD and UI
- Multi-version support via ViaFabricPlus (Fabric)
- In-game account switching

## Requirements
- Minecraft
- Windows x64, Linux x64, macOS x64 or macOS Apple silicon
- Fabric Loader or NeoForge
- Architectury API
- Fabric only: Fabric API and ViaFabricPlus (Soft Dependency)

## Install
1. Download the Pupper Client JAR from [Modrinth](https://modrinth.com/mod/pupper-client)
2. Put it in your `mods` folder.
3. Also install **Architectury API**.
4. On Fabric, also install **Fabric API**
5. Launch the profile for that loader.

## Develop
Shared code and assets live in `common`; the loader modules hold only entrypoints and integrations.
The default branch is `architectury/26.2`, and `ver/<minecraft_version>` branches remain supported.

    ./gradlew build              # both distributions, staged in build/libs
    ./gradlew :fabric:runClient
    ./gradlew :neoforge:runClient

Maintainers publish by bumping `mod_version` and pushing to `architectury/<minecraft_version>`.
Open an issue before larger contributions.

## License
Jasmine Client is licensed under the GNU General Public License, version 3 or later
(GPL-3.0-or-later) — see [LICENSE](LICENSE). Portions derived from Soar Client (MIT)
are attributed in [NOTICE](NOTICE); third-party components are listed in
[THIRD-PARTY.md](THIRD-PARTY.md).
