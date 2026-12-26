# Support status

What works on which loader and Minecraft version. This table is the source of truth; the README links here.

| Loader | Minecraft | Java | Status | Tested in game | Notes |
|---|---|---|---|---|---|
| Fabric | 26.1.x | 25 | **Alpha** | Yes (Windows x86_64 only) | Built and unit-tested by CI on 5 platforms. Release 0.2.0 was run in the game on Windows x86_64 (Minecraft 26.1, Fabric Loader 0.20.1, Java 25): the native engine loaded (`RustLib ready`, with zstd) and a world ran normally. This only proves that it loads: no mod has called the API in the game yet. The Linux, macOS and ARM binaries have not been run in the game. A later test with a newer CI build was blocked by Windows App Control on the same PC (see *Known issues*). |
| Quilt | 26.1.x | 25 | Considering | No | Quilt loads Fabric mods, so the Fabric JAR may work. Not tested. |
| NeoForge | 26.1.x | 25 | In development | Partly | The `loaders/neoforge` module is built by CI against NeoForge 26.1.2.71. In the game (Windows x86_64, NeoForge 26.4.1.5-beta, Minecraft 26.4.1) the mod is detected and its entrypoint runs, but the native library was blocked by Windows App Control (see *Known issues*), so `RustLib ready` has not been seen yet. |
| Forge | 26.1.x | 25 | In development | No | The `loaders/forge` module is built by CI against Forge 26.1.2-64.1.8 (ForgeGradle 7). Not run in the game yet. |
| Fabric / NeoForge / Forge | 1.21.x | 21 | Considering | No | Needs the core to compile for an older Java. |
| Fabric / Forge | 1.18 to 1.20.4 | 17 | Considering | No | |
| Fabric / Forge | 1.7 to 1.16 | 8 | Considering | No | Needs a Java 8 compatible core. Long term. |

`26.1.x` means every patch release of that Minecraft series (the metadata asks for `~26.1`).

## Status meanings

| Status | Meaning |
|---|---|
| **Stable** | API frozen (1.0 or later), tested in game, issues are fixed as a priority. |
| **Beta** | Feature complete, tested in game, the API may still change. |
| **Alpha** | Builds and passes CI, little or no game testing, expect bugs. |
| **In development** | Being built now, no usable release yet. |
| **Planned** | Decided, not started. |
| **Considering** | Possible, no commitment. |
| **Unsupported** | Not supported and not planned. |

"Tested in game" is **Partly** when an older release was run in the game but the current one was not. It is only
changed to **Yes** when a person has actually run the current release on that loader and Minecraft version and
the log shows `RustLib ready`. CI passing does not count.

## Known issues

**Windows blocks the native library (App Control / Smart App Control).** The native engine is a `.dll` that is
not code-signed. On Windows PCs where Smart App Control (or another App Control policy) is active, Windows can
refuse to load it. The log then shows:

```
Could not load the RustLib native library: UnsatisfiedLinkError: ...\rustlib.dll: An App Control policy blocked this file
RustLib running in degraded mode (FAILED)
```

The game keeps running and `RustLibAPI.isAvailable()` returns `false`: the accelerated functions are simply not
available, so mods that use RustLib must handle that case. Turning Smart App Control off avoids it, but Microsoft
does not let it be turned back on without reinstalling Windows (as far as we know), so we do not recommend it just
to try a mod. The real fix is to sign the DLL in CI; this is planned and not done yet.

## Reporting a problem

Open a [bug report](https://github.com/xAl3v/RustLib/issues/new/choose) and fill in the loader, Minecraft version, Java
version and the output of `RustLibAPI.status()` (also in the game log). Reports for combinations marked *Planned*,
*Considering* or *Unsupported* are not expected to be fixed.
