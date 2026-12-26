# XLVerGil Baubles

Accessories and weapon modification cards for TACZ gun builds: 74 variants across 26 host items, tier upgrades, achievements and evolution
chains, themed after Honkai Impact 3rd. Runs on both client and server.

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| Mod loader | NeoForge 21.1.x |
| Java | 21 |
| Required mods | **TCC Lib**, TACZ (Timeless and Classics Zero), SimpleBedrockModel (client) |
| Optional | JEI, TAA (TACZ Attribute Add) |

## Install

1. Install the loader for 1.21.1.
2. Drop `xlvergilbaubles-1.0.0.jar`, TCC Lib and the required mods above into your `mods/` folder.
3. Launch the game; the accessories appear in the Baubles tab of the creative menu.

The same jar works on a dedicated server; nothing is client-only.

## Versions

| Minecraft | Branch | Loader | Artifact |
|---|---|---|---|
| 1.20.1 | `1.20.1` | Forge 47.x | `xlvergilbaubles-<version>.jar` |
| 1.21.1 | `1.21.1` | NeoForge 21.1.x | `xlvergilbaubles-<version>.jar` |

## Build from source

```sh
gradlew.bat build     # Windows
./gradlew build       # Linux / macOS
```

The first build takes a while (mappings download). Output: `build/libs/xlvergilbaubles-1.0.0.jar`.
In an IDE, `gradlew runClient` / `runServer`.

## Release

Pushing a tag `v<mod_version>-<minecraft_version>` triggers `.github/workflows/build.yml`: build, GitHub release,
CurseForge upload. Release notes come from [CHANGELOG.md](CHANGELOG.md).

## License

GPL-3.0. See [LICENSE.md](LICENSE.md).

---

XLVerGil Baubles 是从早期饰品框架拆出的非枪械饰品与武器改装件线，需与 TCC Lib 一起安装。
