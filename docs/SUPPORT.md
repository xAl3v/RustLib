# Support status

What works on which loader and Minecraft version. This table is the source of truth; the README links here.

| Loader | Minecraft | Java | Status | Tested in game | Notes |
|---|---|---|---|---|---|
| Fabric | 26.1 and newer | 25 | **Beta** | Yes (Windows x86_64 only) | Built and unit-tested by CI on 5 platforms. The universal JAR (CI build of 2026-12-27, still numbered 0.2.0) printed `RustLib ready` (with zstd) on Fabric Loader 0.20.1 with Minecraft 26.1 (Fabric API 0.155.5) and with Minecraft 26.4.1 (Fabric API 0.170.1). This only proves that it loads: no mod has called the API in the game yet. The Linux, macOS and ARM binaries have not been run in the game. Also `RustLib ready` on Fabric Loader 0.18.4 with Minecraft 26.1, the oldest loader the metadata accepts. Not tested: Fabric Loader 0.19.x. |
| Quilt | 26.1 and newer | 25 | **Beta** | Yes (Windows x86_64 only) | Quilt runs the Fabric entrypoint of the same JAR. `RustLib ready` on Quilt Loader 0.30.2 with Minecraft 26.1, 26.1.2 and 26.3, and on Quilt Loader 0.30.1 with Minecraft 26.4.1. Quilt Loader 0.26.2 cannot start Minecraft 26.x at all (see *Known issues*). |
| NeoForge | 26.1 and newer | 25 | **Beta** | Yes (Windows x86_64 only) | Built by CI against NeoForge 26.1.2.71. `RustLib ready` on NeoForge 26.1.0.19-beta (Minecraft 26.1) and on 26.4.1.5-beta and 26.4.1.7-beta (Minecraft 26.4.1). |
| Forge | 26.1 and newer | 25 | **Beta** | Yes (Windows x86_64 only) | Built by CI against Forge 26.1.2-64.1.8. `RustLib ready` on Forge 62.0.9 (Minecraft 26.1) and on Forge 68.0.2 (Minecraft 26.4.1). Not tested: Forge 63 to 67. |
| Fabric / NeoForge / Forge | 1.21.x | 21 | Considering | No | Needs the core to compile for an older Java. |
| Fabric / Forge | 1.18 to 1.20.4 | 17 | Considering | No | |
| Fabric / Forge | 1.7 to 1.16 | 8 | Considering | No | Needs a Java 8 compatible core. Long term. |

`26.1` is the series that is built against. The metadata also accepts newer Minecraft releases (see *Known issues*); the *Notes* column lists what was actually run.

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
difference is not known. Smart App Control was set to On on the test PC.

**Old Quilt Loader versions cannot run Minecraft 26.x.** Quilt Loader 0.26.2 stops before any mod is loaded with
`Unsupported class file major version 69` (Minecraft 26.x is compiled for Java 25 and that loader's class reader does
not know that version). Use Quilt Loader 0.30 or newer; 0.30.1 and 0.30.2 were tested.

**Minecraft versions other than the tested ones.** The metadata of every loader asks for Minecraft 26.1 or newer
(Fabric Loader 0.18.4 or newer, NeoForge 26.1 or newer, Forge 62 or newer). The core does not use Minecraft classes, but
a later Minecraft release can still change a loader's entrypoint API, so only the combinations in the table are known to
work. The tested range is Minecraft 26.1 (oldest) to 26.4.1 (newest at the time of testing).

## Reporting a problem

Open a [bug report](https://github.com/xAl3v/RustLib/issues/new/choose) and fill in the loader, Minecraft version, Java
version and the output of `RustLibAPI.status()` (also in the game log). Reports for combinations marked *Planned*,
*Considering* or *Unsupported* are not expected to be fixed.
