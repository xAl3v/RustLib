# Support status

What works on which loader and Minecraft version. This table is the source of truth; the README links here.

| Loader | Minecraft | Java | Status | Tested in game | Notes |
|---|---|---|---|---|---|
| Fabric | 26.1.x | 25 | **Alpha** | Yes (Windows x86_64 only) | Built and unit-tested by CI on 5 platforms. The universal JAR 0.2.0 was run in the game on Windows x86_64 (Minecraft 26.1, Fabric Loader 0.20.1, Java 25): the native engine loaded (`RustLib ready`, with zstd). This only proves that it loads: no mod has called the API in the game yet. The Linux, macOS and ARM binaries have not been run in the game. |
| Quilt | 26.1.x | 25 | **Alpha** | Yes (Windows x86_64 only) | Quilt runs the Fabric entrypoint of the same JAR. The universal JAR 0.2.0 was run on Quilt Loader 0.30.2 with Minecraft 26.1.2: `RustLib ready`. On Minecraft 26.4 Quilt Loader 0.30.1 refused to start because of the old `~26.1` metadata; the range is now `>=26.1` and has not been run again. |
| NeoForge | 26.1.x | 25 | **Alpha** | Yes (Windows x86_64 only) | Built by CI against NeoForge 26.1.2.71. The universal JAR 0.2.0 was run on NeoForge 26.4.1.5-beta (Minecraft 26.4.1): `RustLib ready`. |
| Forge | 26.1.x | 25 | **Alpha** | Yes (Windows x86_64 only) | Built by CI against Forge 26.1.2-64.1.8. The universal JAR 0.2.0 was run on Forge 68.0.2 (Minecraft 26.4.1): `RustLib ready`. |
| Fabric / NeoForge / Forge | 1.21.x | 21 | Considering | No | Needs the core to compile for an older Java. |
| Fabric / Forge | 1.18 to 1.20.4 | 17 | Considering | No | |
| Fabric / Forge | 1.7 to 1.16 | 8 | Considering | No | Needs a Java 8 compatible core. Long term. |

`26.1.x` is the series that is built against. The metadata also accepts newer Minecraft releases (see *Known issues*); the *Notes* column lists what was actually run.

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
to try a mod. The real fix is to sign the DLL, which is not done: the SignPath Foundation declined the application
(the project does not have enough reputation yet) and other options are being evaluated. The block is not
consistent: the same PC blocked the DLL on 2026-12-26 and loaded it on 2026-12-27, and the cause of the
difference is not known.

**Newer and older Minecraft versions than the tested ones.** The metadata of every loader asks for Minecraft 26.1 or newer
(Fabric Loader 0.18.4 or newer, NeoForge 26.1 or newer, Forge 62 or newer). The core does not use Minecraft classes, but
a later Minecraft release can still change a loader's entrypoint API, so only the combinations in the table with
*Yes* are known to work. Until 2026-12-27 the Fabric and Quilt metadata asked for `~26.1`, which made Quilt Loader stop on
Minecraft 26.4.

## Reporting a problem

Open a [bug report](https://github.com/xAl3v/RustLib/issues/new/choose) and fill in the loader, Minecraft version, Java
version and the output of `RustLibAPI.status()` (also in the game log). Reports for combinations marked *Planned*,
*Considering* or *Unsupported* are not expected to be fixed.
