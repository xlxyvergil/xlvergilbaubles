# XLVerGil Baubles

Weapon modification content for TACZ gun builds: 26 Flame-Chaser / Divine Key series variants and event-record
cards across 3 carrier items, with tier upgrades, achievements and evolution chains, themed after Honkai Impact 3rd.
Modification cards are installed into weapon modification slots. Runs on both client and server.

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| Mod loader | NeoForge 21.1.x |
| Java | 21 |
| Required mods | **XLVLib**, TACZ (Timeless and Classics Zero), TAA (TACZ Attribute Add), SimpleBedrockModel (client) |
| Optional | JEI, Patchouli, Lootr, KubeJS |

## Install

1. Install the loader for 1.21.1.
2. Drop `xlvergilbaubles-<mod_version>-<minecraft_version>.jar`, XLVLib and the required mods above into your `mods/` folder.
3. Launch the game; the weapon modification cards appear in this mod's creative tab and are installed through the weapon workbench.

The same jar works on a dedicated server; nothing is client-only.

## Versions

| Minecraft | Branch | Loader | Artifact |
|---|---|---|---|
| 1.20.1 | `1.20.1` | Forge 47.x | `xlvergilbaubles-<version>-1.20.1.jar` |
| 1.21.1 | `1.21.1` | NeoForge 21.1.x | `xlvergilbaubles-<version>-1.21.1.jar` |

## Build from source

```sh
gradlew.bat build     # Windows
./gradlew build       # Linux / macOS
```

The first build takes a while (mappings download). Output: `build/libs/xlvergilbaubles-<version>-<minecraft_version>.jar`.
In an IDE, `gradlew runClient` / `runServer`.

## Release

Pushing a tag `v<mod_version>-<minecraft_version>` triggers `.github/workflows/build.yml`: build, GitHub release,
CurseForge upload. Release notes come from [CHANGELOG.md](CHANGELOG.md).

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).

---

XLVerGil Baubles 是基于 XLVLib 的武器改装件内容模组，需与 XLVLib 一起安装。
