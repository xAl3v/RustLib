# Changelog

Versions follow `MAJOR.MINOR.PATCH` with an optional pre-release suffix (`-alpha.N`, `-beta.N`). The file names do
not contain the Minecraft version: see [docs/SUPPORT.md](docs/SUPPORT.md) for what is supported and tested.

## Unreleased

### Added
- `examples/RustLibDemo.java`: a runnable program that uses every function of the API and checks the results.
- API guide: "Getting started in 5 minutes", dependency declarations for Fabric/Quilt, NeoForge and Forge, a "Common mistakes" table, and new recipes (swept collision, frustum culling, zlib, per-thread buffers, optional dependency wrapper).

### Changed
- Documentation (README and API guide) no longer describes RustLib as Fabric-only.
- Javadoc added for the noise sampling and Zstandard methods; internal native names removed from it.

## 0.3.0-beta.1 (Beta)

The first Beta. Before this, 0.2.0 was an Alpha for Fabric only.

### Added
- **Quilt, NeoForge and Forge support**, next to Fabric (Quilt runs the Fabric entrypoint).
- **One universal JAR** (`rustlib-<version>.jar`) that loads on all four loaders. One JAR per loader is still built.
- A release workflow: pushing a tag `vX.Y.Z` builds on 5 platforms and creates a draft GitHub Release with checksums.
- A support status table ([docs/SUPPORT.md](docs/SUPPORT.md)), issue templates and a code signing policy section.

### Changed
- Supported Minecraft versions: **26.1 and newer** on every loader (Fabric and Quilt used to ask for `~26.1`).
  The oldest Fabric Loader accepted is 0.18.4 (was 0.19.3), the oldest Forge is 62.
- JAR file names no longer contain the Minecraft version.
- The project is a Gradle multi-module build (`core`, `loaders/*`) and the Rust code is split into a compute crate and
  the JNI crate. The public Java API (`RustLibAPI`) and the native ABI are unchanged.

### Fixed
- Quilt stopped on Minecraft 26.4 because of the `~26.1` range.

### Notes
- Run in the game on **Windows x86_64 only**: `RustLib ready` on Fabric, Quilt, NeoForge and Forge, with Minecraft 26.1
  and 26.4.1 (and Quilt also on 26.1.2 and 26.3). The Linux, macOS and ARM binaries are built and tested by CI but have
  not been run in the game yet.
- The Windows `rustlib.dll` is **not code-signed**. Smart App Control can block it; the game then continues in degraded
  mode (`RustLibAPI.isAvailable()` is `false`). See [known issues](docs/SUPPORT.md#known-issues).
- No other mod has called the API in the game yet, so the API may still change before 1.0.0.
- Quilt needs Quilt Loader 0.30 or newer.

## 0.2.0 (Alpha)
- First public release: Fabric only.
