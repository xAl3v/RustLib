# RustLib API reference

> **Pre-1.0 notice:** the Java API is not yet stable and may change between releases. Pin the RustLib version you build against.

RustLib exposes a native (Rust) engine to other mods on Fabric, Quilt, NeoForge and Forge (Minecraft 26.1 and newer). Everything you need lives in the package `dev.rustlib`:

| Type | Purpose |
|---|---|
| `RustLibAPI` | The public API: noise, raycasting, AABB overlap queries, swept collision, frustum culling, compression, buffer helpers. **The only class other mods should call.** |
| `RaycastResult` (+ `RaycastResult.Face`) | Immutable result of the raycast methods. |
| `SweepResult` | Immutable result of `sweepAabb`. |
| `NativeUnavailableException` | Thrown when the native engine is not loaded. |
| `RustLibException` | Thrown when the native code reports an error. |
| `NativeBridge.State`, `NativeBridge.isAvailable()`, `NativeBridge.statusMessage()` | Public status helpers (the rest of `NativeBridge` is an implementation detail). |

## Contents

- [Getting started in 5 minutes](#getting-started-in-5-minutes)
- [Overview](#overview)
- [Adding RustLib as a dependency](#adding-rustlib-as-a-dependency)
- [Availability and fallback](#availability-and-fallback)
- [Buffer rules](#buffer-rules)
- [Memory layouts](#memory-layouts)
- [Method reference](#method-reference)
- [Types](#types)
- [Errors](#errors)
- [Threading](#threading)
- [System properties](#system-properties)
- [Limitations and performance guidance](#limitations-and-performance-guidance)
- [Common mistakes](#common-mistakes)
- [Recipes](#recipes)
- [Runnable example](#runnable-example)

## Getting started in 5 minutes

1. **Get the JAR.** Download `rustlib-<version>.jar` (the universal JAR) from CurseForge or the GitHub Releases page.
2. **Compile against it** and declare the dependency for your loader (see [Adding RustLib as a dependency](#adding-rustlib-as-a-dependency)).
3. **Check availability once**, then call the API with *direct* buffers:

```java
import dev.rustlib.RustLibAPI;
import dev.rustlib.RustLibAPI.NoiseType;
import java.nio.ByteBuffer;

if (RustLibAPI.isAvailable()) {
    ByteBuffer out = RustLibAPI.allocateFloats(16 * 16 * 16);
    RustLibAPI.fillNoise(NoiseType.SIMPLEX_3D, out, 16, 16, 16,
            0f, 0f, 0f, 0.05f, 0.05f, 0.05f, 1234, 4);
    float v = out.getFloat(0);
} else {
    // RustLibAPI.status() says why. Use your own Java code instead.
}
```

4. **Read [Buffer rules](#buffer-rules) and [Common mistakes](#common-mistakes)**: almost every problem comes from one of them.

A complete program that uses every function is in [`examples/RustLibDemo.java`](../examples/RustLibDemo.java).

## Overview

All bulk operations work on **direct `ByteBuffer`s**: the native code reads and writes the buffer's memory in place, with no copying. Results are either returned by value (`int`, `float`, `RaycastResult`) or written into a buffer you provide. Rust never keeps a pointer to your memory after a call returns, so there is nothing to close or free.

Typical flow:

1. Check `RustLibAPI.isAvailable()` (once, e.g. at startup).
2. Allocate buffers with `allocateFloats` / `allocateAabbs` (or your own direct buffers, following the [buffer rules](#buffer-rules)).
3. Call the method. Negative native results become a `RustLibException`; invalid Java-side arguments throw `IllegalArgumentException` / `NullPointerException`.

## Adding RustLib as a dependency

RustLib is not published to a Maven repository. Compile against the RustLib JAR and declare the dependency at runtime through your loader. One universal JAR works on every loader, so the same file is used for compiling and for all of them.

**`build.gradle`:** put the RustLib JAR somewhere in your project (for example `libs/`) and compile against it:

```groovy
dependencies {
    compileOnly files("libs/rustlib-<version>.jar")
}
```

`compileOnly` is correct: at runtime the loader provides RustLib as a separate mod. Do not bundle it inside your own JAR. Use the exact JAR file name you downloaded. The API classes have no Minecraft dependency, so they compile in any project.

**Runtime dependency, by loader.** Use the block for the loader(s) your mod supports:

*Fabric and Quilt* (`fabric.mod.json`; Quilt Loader reads this file too):

```json
{
  "depends": {
    "rustlib": "*"
  }
}
```

*NeoForge* (`META-INF/neoforge.mods.toml`):

```toml
[[dependencies.yourmodid]]
modId = "rustlib"
type = "required"
versionRange = "[0.3.0-beta.1,)"
ordering = "NONE"
side = "BOTH"
```

*Forge* (`META-INF/mods.toml`):

```toml
[[dependencies.yourmodid]]
modId = "rustlib"
mandatory = true
versionRange = "[0.3.0-beta.1,)"
ordering = "NONE"
side = "BOTH"
```

Replace `yourmodid` with your own mod id. Version ranges follow each loader's rules. A pre-release such as `0.3.0-beta.1` sorts *before* `0.3.0`, so for beta builds use the exact beta version as the lower bound (as above), or the range `*`/no range if you do not care.

**If RustLib is optional for your mod** (it also works without it): use `suggests` (Fabric/Quilt) or `type = "optional"` / `mandatory = false` (NeoForge/Forge) instead, and keep every reference to `RustLibAPI` inside a small class that is only loaded when RustLib is present. See [Recipe 10](#10-optional-dependency-wrapper).

## Availability and fallback

The native engine is loaded lazily and can fail (unsupported OS/architecture, JAR without the binary for the current platform, ABI mismatch, `-Drustlib.disable=true`). In those cases the game continues normally and the API reports it.

```java
if (RustLibAPI.isAvailable()) {
    // fast path
} else {
    LOGGER.info("RustLib acceleration disabled: {}", RustLibAPI.status());
    // pure-Java fallback
}
```

If you call an accelerated method without checking, it throws `NativeUnavailableException` (an `IllegalStateException`) when the engine is not usable. Alternatively catch it:

```java
try {
    RustLibAPI.fillNoise(NoiseType.PERLIN_3D, out, 16, 16, 16, 0, 0, 0, 0.1f, 0.1f, 0.1f, seed, 3);
} catch (NativeUnavailableException e) {
    fillNoiseInJava(out, ...);
}
```

Pure-Java helpers (`allocateFloats`, `allocateAabbs`, `putAabb`) do not need the native engine.

## Buffer rules

These rules apply to every `ByteBuffer` argument.

1. **Direct only.** The buffer must come from `ByteBuffer.allocateDirect` (or `RustLibAPI.allocate*`). Heap buffers cause an `IllegalArgumentException`.
2. **Native byte order.** Buffers of floats, doubles and ints (noise output, AABB boxes, overlap index output) must use `ByteOrder.nativeOrder()`. The Java methods check this where it matters and throw `IllegalArgumentException` otherwise. `allocateFloats` and `allocateAabbs` already return native-order buffers. Compression buffers and voxel grids are raw bytes, so order is irrelevant for them.
3. **Capacity and base address are used; `position` and `limit` are ignored.** The engine always sees the buffer from its base address to its capacity. It never reads or changes `position`/`limit`.
4. **Sub-views with `slice()`.** To operate on part of a buffer, create a view with `slice()` (or `slice(index, length)`). A slice's base address is the start of the view and its capacity is the view's length. **`slice()` resets the byte order to big-endian**, so call `.order(ByteOrder.nativeOrder())` on the slice:

   ```java
   ByteBuffer part = big.slice(offsetBytes, lengthBytes).order(ByteOrder.nativeOrder());
   ```
5. **No concurrent mutation.** Do not modify a buffer from another thread while a call is using it. Different threads may use different buffers concurrently.
6. **Alignment.** Float and int buffers must be 4-byte aligned; AABB (double) buffers must be 8-byte aligned. Buffers from `allocateDirect` are aligned; when slicing, use offsets that are multiples of 4 (floats/ints) or 8 (doubles). A misaligned buffer is rejected with error code -1.
7. **No overlap.** Input and output buffers of one call must not share memory (this includes two slices of the same buffer that intersect). Overlapping buffers are rejected with error code -1.

## Memory layouts

### AABB buffer

Each box is **6 doubles (48 bytes)**, in this order: `minX, minY, minZ, maxX, maxY, maxZ`. Box `i` starts at byte `i * 48`. `RustLibAPI.AABB_BYTES` is `48`. Native byte order, 8-byte aligned.

### Voxel grid

One byte per voxel; **non-zero means solid**, zero means empty. Index of voxel `(x, y, z)`:

```
index = (y * sizeZ + z) * sizeX + x
```

The grid needs `sizeX * sizeY * sizeZ` bytes. Voxel `(0, 0, 0)` has world coordinate `(gridX, gridY, gridZ)` and each voxel is 1 unit wide.

### Noise grid

Floats in native byte order (4 bytes each). Index of cell `(x, y, z)`:

```
index = x + sizeX * (y + sizeY * z)      // byte offset = index * 4
```

The sampling coordinate of cell `(i, j, k)` is `origin + (i, j, k) * step`.

### Overlap index output

`int` (4-byte) indices in native byte order; capacity for `outIndices.capacity() / 4` indices.

## Method reference

### State and configuration

#### `static boolean isAvailable()`

Returns `true` if the native engine is loaded and usable. Triggers loading if no attempt was made yet. Never throws.

#### `static String status()`

Human-readable text: the loaded engine version and platform, or the reason why the engine is unavailable. Never throws.

#### `static boolean isZstdAvailable()`

`true` if the engine is available **and** the native library was built with the `zstd` cargo feature. Zstd methods require this.

#### `static boolean setThreadCount(int threads)`

Sets the number of threads of the native thread pool, which is used internally for large workloads (large noise grids, large AABB lists).

- `threads`: `0` means automatic (half of the logical cores, at least 1). Negative values are treated as `0`. The pool is capped at 256 threads.
- Returns `true` if the setting was applied; `false` if the pool already exists (it is created on the first parallel computation), in which case the setting has no effect. Call it early, before any heavy work.
- Throws `NativeUnavailableException` if the engine is not available.

### Buffer helpers

#### `static final int AABB_BYTES = 48`

Bytes per AABB.

#### `static ByteBuffer allocateFloats(int count)`

Allocates a direct, native-order buffer for `count` floats (`count * 4` bytes). Throws `ArithmeticException` on `int` overflow.

#### `static ByteBuffer allocateAabbs(int count)`

Allocates a direct, native-order buffer for `count` AABBs (`count * 48` bytes). Throws `ArithmeticException` on `int` overflow.

#### `static void putAabb(ByteBuffer boxes, int index, double minX, double minY, double minZ, double maxX, double maxY, double maxZ)`

Writes box number `index` into `boxes` (absolute puts at byte offset `index * 48`). The buffer must be native-order and large enough, otherwise `IndexOutOfBoundsException` is thrown by `ByteBuffer`. It does not touch `position`/`limit`. Does not require the native engine.

```java
ByteBuffer boxes = RustLibAPI.allocateAabbs(2);
RustLibAPI.putAabb(boxes, 0, 0, 0, 0, 1, 1, 1);
RustLibAPI.putAabb(boxes, 1, 5, 0, 0, 6, 2, 1);
```

### Noise

#### `enum RustLibAPI.NoiseType`

| Constant | Description | Output range |
|---|---|---|
| `PERLIN_3D` | Improved 3D Perlin noise. Has a SIMD path in `fillNoise`. | [-1, 1] |
| `SIMPLEX_2D` | 2D Simplex noise; the `z` coordinate is ignored. | [-1, 1] |
| `SIMPLEX_3D` | 3D Simplex noise. | [-1, 1] |
| `WORLEY_3D` | 3D Worley (cellular) noise, F1 = distance to the nearest feature point. | [0, 1] |

All noise is **deterministic**: the same type, seed and coordinates always produce the same value. It is stateless (no per-seed tables), so any `int` seed works. Coordinates should satisfy `|c| < 2^30`. These are RustLib's own implementations and are **not** compatible with vanilla Minecraft noise.

#### `static float sampleNoise3D(float x, float y, float z, int seed)`

3D Perlin noise at one point. Range [-1, 1]. Throws `NativeUnavailableException` if the engine is unavailable. For many points use `fillNoise`.

#### `static float sampleNoise(NoiseType type, float x, float y, float z, int seed)`

Noise of the given type at one point (no fBm). `SIMPLEX_2D` ignores `z`. Throws `NullPointerException` if `type` is `null`. Returns `NaN` if the native code hit an internal error; do not rely on that for normal operation.

#### `static void fillNoise(NoiseType type, ByteBuffer out, int sizeX, int sizeY, int sizeZ, float originX, float originY, float originZ, float stepX, float stepY, float stepZ, int seed, int octaves)`

Fills `out` with fractional Brownian motion (fBm) noise for a `sizeX * sizeY * sizeZ` grid. Layout and coordinates: see [Noise grid](#noise-grid).

| Parameter | Description |
|---|---|
| `type` | Noise type (not `null`). |
| `out` | Direct, native-order buffer, at least `4 * sizeX * sizeY * sizeZ` bytes, 4-byte aligned. Only the first `4 * sizeX * sizeY * sizeZ` bytes are written. |
| `sizeX/Y/Z` | Grid dimensions, each `> 0`. |
| `originX/Y/Z` | World-space coordinate of cell (0, 0, 0). Must be finite. |
| `stepX/Y/Z` | Coordinate distance between neighbouring cells on each axis. Must be finite. |
| `seed` | Noise seed. |
| `octaves` | Number of fBm octaves, `1` to `8`. Lacunarity 2, gain 0.5. Values outside this range are clamped by the native code. |

The octave sum is normalized by the sum of the amplitudes, so the output stays within the same range as the single-sample noise of that type ([-1, 1], or [0, 1] for Worley). Each octave uses a different derived seed.

Exceptions: `NullPointerException` (null `type` or `out`); `IllegalArgumentException` (non-direct buffer, non-native byte order, a dimension `<= 0`, or `out` too small); `RustLibException` (code -1: non-finite origin/step, misaligned buffer); `NativeUnavailableException`.

```java
ByteBuffer out = RustLibAPI.allocateFloats(16 * 16 * 16);
RustLibAPI.fillNoise(NoiseType.PERLIN_3D, out, 16, 16, 16,
        cx * 16f, 0f, cz * 16f, 0.02f, 0.02f, 0.02f, seed, 4);
float v = out.getFloat((x + 16 * (y + 16 * z)) * 4);
```

### Raycasting and collisions

#### `static RaycastResult raycastAabb(ByteBuffer boxes, int count, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance)`

Casts a ray against the first `count` boxes of `boxes` and returns the nearest hit.

| Parameter | Description |
|---|---|
| `boxes` | Direct, native-order AABB buffer, 8-byte aligned (see [AABB buffer](#aabb-buffer)). |
| `count` | Number of boxes to test, `0 <= count` and `count * 48 <= boxes.capacity()`. |
| `ox, oy, oz` | Ray origin. Finite. |
| `dx, dy, dz` | Ray direction. Finite and non-zero. It **does not need to be normalized**. |
| `maxDistance` | Maximum distance, `>= 0`, measured along the normalized direction. Hits at exactly `maxDistance` count. |

Semantics:

- The returned `distance` is measured along the **normalized** direction, so the hit point is `origin + normalize(direction) * distance`.
- The nearest box wins; on an exact tie in distance the **lowest box index** wins.
- If the origin is already inside a box, the result has `face == Face.INSIDE` and `distance == 0`.
- No hit within `maxDistance` (or `count == 0`) returns `RaycastResult.MISS`.
- Large lists are processed in parallel internally; the result is the same as a sequential scan.

Exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct, wrong byte order, `count` out of range); `RustLibException` (code -1: NaN/infinite values, zero direction, negative `maxDistance`, misaligned buffer); `NativeUnavailableException`.

```java
RaycastResult r = RustLibAPI.raycastAabb(boxes, 2, 0, 0.5, 0.5, 1, 0, 0, 100);
if (r.hit()) System.out.println("box " + r.boxIndex() + " at " + r.distance());
```

#### `static RaycastResult raycastVoxels(ByteBuffer grid, int sizeX, int sizeY, int sizeZ, int gridX, int gridY, int gridZ, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance)`

Casts a ray through a voxel grid using the Amanatides-Woo algorithm and returns the first solid voxel.

| Parameter | Description |
|---|---|
| `grid` | Direct buffer, 1 byte per voxel, non-zero = solid (see [Voxel grid](#voxel-grid)). Only the first `sizeX * sizeY * sizeZ` bytes are used. |
| `sizeX/Y/Z` | Grid dimensions, each `> 0`, with `sizeX * sizeY * sizeZ <= grid.capacity()`. |
| `gridX/Y/Z` | World coordinate of voxel (0, 0, 0). |
| `ox..oz`, `dx..dz`, `maxDistance` | As for `raycastAabb`. |

Semantics:

- Origin, hit point and the returned `voxelX/Y/Z` are in **world coordinates**: `voxelX/Y/Z` already include the `gridX/Y/Z` offset.
- The origin may be outside the grid; the ray is clipped to the grid's bounds. A ray that leaves the grid without hitting a solid voxel is a miss.
- If the origin is inside a solid voxel, the result has `face == Face.INSIDE` and `distance == 0`.
- `face` is the face of the voxel through which the ray entered it (for a ray entering the grid from outside, the face of the grid it crossed).
- `boxIndex` is `-1` for voxel hits.
- Miss: `RaycastResult.MISS`.

Exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct buffer, or dimensions invalid / larger than the buffer); `RustLibException` (code -1: non-finite values, zero direction, negative `maxDistance`); `NativeUnavailableException`.

#### `static int findOverlappingAabbs(ByteBuffer boxes, int count, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, ByteBuffer outIndices)`

Finds which of the first `count` boxes overlap the query box, writing their indices (ascending) into `outIndices` as native-order `int`s.

- Overlap is **strict**: boxes that merely touch on a face, edge or corner do not count.
- **Returns the total number of overlapping boxes**, which can be larger than the capacity of `outIndices`. Only `outIndices.capacity() / 4` indices are written; if the return value exceeds that, the list is **truncated** and you should call again with a larger buffer (or just use the count).
- `outIndices` must be direct, native-order, 4-byte aligned and must not overlap `boxes`. A zero-capacity buffer is allowed if you only want the count.
- Query values must be finite.

Exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct, wrong byte order, `count` out of range); `RustLibException` (code -1: non-finite query, misaligned or overlapping buffers); `NativeUnavailableException`.

```java
ByteBuffer found = ByteBuffer.allocateDirect(64 * 4).order(ByteOrder.nativeOrder());
int total = RustLibAPI.findOverlappingAabbs(boxes, n, 0, 0, 0, 1, 2, 1, found);
int stored = Math.min(total, found.capacity() / 4);
```

#### `static SweepResult sweepAabb(ByteBuffer boxes, int count, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double mx, double my, double mz)`

Moves a box (`min`/`max` corners) by the vector `(mx, my, mz)` against the first `count` boxes and returns the movement that can actually be applied (`SweepResult`).

- Axes are resolved one at a time, like vanilla entity collision: **Y first**, then the horizontal axis with the larger `|movement|`, then the other one. Each axis is clipped by the boxes that strictly overlap the moving box on the other two axes.
- A box that only touches a face (within `1e-7`) does not block movement. A box that already overlaps the moving box does not push it out.
- `SweepResult.blockedX/Y/Z` tells you which requested components were reduced (for example `blockedY` when landing on the ground).
- Values must be finite. `boxes` follows the usual rules (direct, native order, 8-byte aligned).

Exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct, wrong byte order, `count` out of range); `RustLibException` (code -1: non-finite values, misaligned buffer); `NativeUnavailableException`.

```java
SweepResult r = RustLibAPI.sweepAabb(blocks, n, px, py, pz, px + 0.6, py + 1.8, pz + 0.6, vx, vy, vz);
double newX = px + r.dx(), newY = py + r.dy(), newZ = pz + r.dz();
boolean onGround = r.blockedY() && vy < 0;
```

#### `static int frustumCull(ByteBuffer boxes, int count, double[] planes, ByteBuffer out)`

Tests the first `count` boxes against a view frustum.

- `planes` holds 6 planes as `[a, b, c, d]` (24 doubles). A point is inside a plane when `a*x + b*y + c*z + d >= 0`, so normals must point **into** the frustum.
- Writes `1` (potentially visible) or `0` (culled) per box into `out` (1 byte per box, at least `count` bytes, must not overlap `boxes`) and **returns the number of visible boxes**.
- Conservative: a box that touches the frustum is never culled; a few boxes outside near the frustum corners may be kept.

Exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct, wrong byte order, `planes.length != 24`, `count` out of range); `RustLibException` (code -1: non-finite planes, misaligned or overlapping buffers); `NativeUnavailableException`.

### Compression

All compression methods work on direct buffers using `[0, srcLength)` of `src` and writing from the start of `dst` (base address; `position` is ignored). They return the **number of bytes written** to `dst`. `src` and `dst` must not overlap. LZ4 is the *block* format (no frame header, the original size is not stored: keep it yourself).

Common exceptions: `NullPointerException`; `IllegalArgumentException` (non-direct buffer, `srcLength < 0` or `srcLength > src.capacity()`); `RustLibException`; `NativeUnavailableException`.

#### `static int lz4MaxCompressedSize(int inputLength)`

Number of bytes that is always enough to hold the LZ4 compression of `inputLength` bytes. Use it to size `dst` for `lz4Compress`. `RustLibException` (-1) if `inputLength < 0` or the result does not fit in an `int`.

#### `static int lz4Compress(ByteBuffer src, int srcLength, ByteBuffer dst)`

Compresses `srcLength` bytes. Error -2 if `dst` is too small (use `lz4MaxCompressedSize` to be safe).

#### `static int lz4Decompress(ByteBuffer src, int srcLength, ByteBuffer dst)`

Decompresses an LZ4 block of `srcLength` bytes. `dst` must be at least as large as the original data. Error -2 if `dst` is too small, error -3 if the input is corrupt.

#### `static int zstdCompress(ByteBuffer src, int srcLength, ByteBuffer dst, int level)`

Zstandard compression. `level` is clamped to `1..22`. Requires a build with the `zstd` feature: check `isZstdAvailable()` first; otherwise error -4 is thrown. Error -2 if `dst` is too small. There is no Zstd max-size helper; allocate `dst` generously (for example `srcLength + srcLength / 128 + 1024`, which is a conservative size) and handle -2.

#### `static int zstdDecompress(ByteBuffer src, int srcLength, ByteBuffer dst)`

Decompresses a Zstandard frame. Requires the `zstd` feature (error -4 otherwise). Any failure, including an output buffer that is too small, is reported as error -3.

#### `static int zlibMaxCompressedSize(int inputLength)`

Number of bytes that is always enough to hold the zlib compression of `inputLength` bytes. `RustLibException` (-1) if `inputLength < 0` or the result does not fit in an `int`.

#### `static int zlibCompress(ByteBuffer src, int srcLength, ByteBuffer dst, int level)`

Compresses `srcLength` bytes into a **zlib stream** (RFC 1950, the format Minecraft uses for region-file chunks). `level` is clamped to `1..9` (6 is the usual default). `dst` must hold at least `zlibMaxCompressedSize(srcLength)` bytes, otherwise error -2 is thrown.

#### `static int zlibDecompress(ByteBuffer src, int srcLength, ByteBuffer dst)`

Decompresses a zlib stream. `dst` must be able to hold the original data (error -2 otherwise); corrupt or truncated input is reported as an error (-3, or -2 for some truncated streams), never as success.

> zlib output is interoperable with `java.util.zip` in both directions. Speed is comparable to the JDK's built-in zlib (measured between 0.9x and 1.8x depending on level and direction), so use it mainly for its zero-copy off-heap buffers, not for a large speedup.

## Types

### `record RaycastResult(boolean hit, Face face, int boxIndex, double distance, double x, double y, double z, int voxelX, int voxelY, int voxelZ)`

| Component | Meaning |
|---|---|
| `hit` | `true` if something was hit. If `false`, the other components are not meaningful. |
| `face` | Face through which the ray entered the box/voxel (`Face`). |
| `boxIndex` | Index of the hit box (`raycastAabb`), or `-1` (`raycastVoxels`). |
| `distance` | Distance from the origin along the **normalized** direction. |
| `x, y, z` | World-space hit point. |
| `voxelX/Y/Z` | World coordinates of the hit voxel (`raycastVoxels` only; `0` for AABB hits). |

`RaycastResult.MISS` is the shared miss instance: `hit == false`, `face == Face.NONE`, `boxIndex == -1`, `distance == +Infinity`, everything else `0`. Compare with `result.hit()`, not by identity.

### `enum RaycastResult.Face`

`NEG_X, POS_X, NEG_Y, POS_Y, NEG_Z, POS_Z, INSIDE, NONE`

- `NEG_X` / `POS_X` ... : the ray entered through the face on the negative/positive side of that axis. A ray travelling in `+X` therefore enters a box through `NEG_X`.
- `INSIDE`: the origin was already inside the box or solid voxel (`distance == 0`).
- `NONE`: no hit.

### `record SweepResult(double dx, double dy, double dz, boolean blockedX, boolean blockedY, boolean blockedZ)`

| Component | Meaning |
|---|---|
| `dx`, `dy`, `dz` | Movement that can actually be applied along each axis (same sign as requested, never larger in magnitude). |
| `blockedX`, `blockedY`, `blockedZ` | `true` if the requested movement on that axis was reduced by a collision. |

### `final class NativeUnavailableException extends IllegalStateException`

Thrown by API methods when the native engine is not loaded. The message contains the reason (also available from `RustLibAPI.status()`).

### `final class RustLibException extends RuntimeException`

Thrown when the native code returns an error. `int code()` returns the native error code; the message includes the operation name, a description and the code. See [Errors](#errors).

### `NativeBridge` (status only)

`NativeBridge` is an implementation detail, apart from these public members:

- `enum NativeBridge.State { NOT_LOADED, LOADED, FAILED, DISABLED }`
- `static State state()`: current loading state. `DISABLED` means `-Drustlib.disable=true`; `FAILED` means loading was attempted and failed.
- `static boolean isAvailable()`: `state() == LOADED`. Unlike `RustLibAPI.isAvailable()`, it does **not** trigger loading.
- `static String statusMessage()`: description of the state.

Prefer `RustLibAPI.isAvailable()` and `RustLibAPI.status()`.

## Errors

Java-side argument checks throw `IllegalArgumentException` / `NullPointerException` before the native code runs. Errors detected by the native code are negative return codes turned into `RustLibException`:

| Code | Meaning |
|---|---|
| `-1` | Invalid arguments: null or non-direct buffer, bad size, misalignment, NaN/infinity, zero direction vector, negative `maxDistance`, or overlapping buffers. |
| `-2` | Output buffer too small. |
| `-3` | Corrupt input data (decompression). |
| `-4` | Function not included in this native build (for example Zstd without the `zstd` feature). |
| `-99` | An internal panic was caught in Rust. The game stays stable; details go to stderr. This indicates a bug: please report it. |

## Threading

- All `RustLibAPI` methods are thread-safe and may be called from any thread.
- Raycast results use a per-thread scratch buffer, so concurrent raycasts do not interfere.
- Large noise grids and large AABB lists are processed on a dedicated native thread pool (named `rustlib-N`), separate from rayon's global pool. Configure its size with `setThreadCount` before first use.
- Never mutate a buffer from another thread while a call that uses it is running.

## System properties

| Property | Effect |
|---|---|
| `-Drustlib.disable=true` | Do not load the native library; `isAvailable()` returns `false` and `NativeBridge.state()` is `DISABLED`. |
| `-Drustlib.native.path=/path/to/librustlib.so` | Load this binary instead of the one bundled in the JAR (use `rustlib.dll` / `librustlib.dylib` on Windows / macOS). The file must exist. |

## Limitations and performance guidance

- **Batch your work.** Each call crosses JNI. Prefer one `fillNoise` for a whole chunk over thousands of `sampleNoise` calls, and one `raycastAabb` / `findOverlappingAabbs` over a large box list rather than many tiny ones. For small inputs, plain Java can be as fast or faster; benchmark your own workload before committing.
- Keep and reuse direct buffers. Allocating direct buffers is comparatively expensive and they are freed by the GC, not immediately.
- Noise is not vanilla-compatible. Do not use it where you must reproduce vanilla world generation.
- Precision: noise uses `float`; raycasts and AABBs use `double`. Noise coordinates should stay within `|c| < 2^30`.
- Zstd exists only in builds compiled with the `zstd` feature.
- Supported platforms: Windows, Linux and macOS on x86_64 and aarch64 (64-bit JVMs only), and only when the RustLib JAR contains the binary for that platform.
- Loaders: Fabric, Quilt, NeoForge and Forge on Minecraft 26.1+ (see [SUPPORT.md](SUPPORT.md) for what has been tested).
- The API is pre-1.0 and may change.

## Common mistakes

| Mistake | What happens | Fix |
|---|---|---|
| Using `ByteBuffer.allocate(...)` (heap buffer) | `IllegalArgumentException`: must be direct | `ByteBuffer.allocateDirect(...)` or `RustLibAPI.allocate*` |
| Forgetting the byte order after `slice()` | `slice()` resets to big-endian: `IllegalArgumentException` or wrong values | `buf.slice(off, len).order(ByteOrder.nativeOrder())` |
| Assuming `position`/`limit` matter | The engine ignores them and uses the whole buffer from its base address | Pass explicit lengths (`srcLength`, `count`); use `slice()` for sub-ranges |
| Not storing the original size of LZ4 data | You cannot size the output buffer when decompressing | Store the original length next to the compressed bytes |
| Treating the return of `findOverlappingAabbs` as "indices stored" | The list was truncated if the total exceeds the buffer | Read only `min(total, capacity / 4)` and call again with a bigger buffer if needed |
| Calling `sampleNoise` inside loops | JNI overhead on every call, often slower than Java | One `fillNoise` for the whole grid |
| Allocating new direct buffers on every call | Slow and freed late by the GC | Keep and reuse buffers (for example in a `ThreadLocal`) |
| Referencing `RustLibAPI` from a class that loads even when RustLib is missing | `NoClassDefFoundError` at startup | Put all calls in a wrapper class, see [Recipe 10](#10-optional-dependency-wrapper) |
| Expecting vanilla world generation from the noise | Terrain does not match vanilla | The noise is RustLib's own; do not use it where vanilla compatibility is required |
| Catching only `RustLibException` | `IllegalArgumentException` (your arguments) and `NativeUnavailableException` (engine missing) escape | Check `isAvailable()` first; treat `IllegalArgumentException` as a bug in your code |

## Recipes

The examples assume these imports:

```java
import dev.rustlib.*;
import dev.rustlib.RustLibAPI.NoiseType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
```

### 1. Fill a chunk-sized noise grid

```java
static final int N = 16;

float[][][] heightNoise(int chunkX, int chunkZ, int seed) {
    ByteBuffer buf = RustLibAPI.allocateFloats(N * N * N);
    RustLibAPI.fillNoise(NoiseType.SIMPLEX_3D, buf, N, N, N,
            chunkX * (float) N, 0f, chunkZ * (float) N,   // origin in world units
            0.05f, 0.05f, 0.05f,                          // step per block
            seed, 4);                                      // 4 octaves

    float[][][] result = new float[N][N][N];
    for (int z = 0; z < N; z++)
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                result[x][y][z] = buf.getFloat((x + N * (y + N * z)) * 4);
    return result;
}
```

You can also read straight from the buffer (`buf.getFloat(i * 4)`) without copying into arrays.

### 2. Raycast against AABBs

```java
ByteBuffer boxes = RustLibAPI.allocateAabbs(3);
RustLibAPI.putAabb(boxes, 0, 10, 0, 0, 11, 2, 1);   // far
RustLibAPI.putAabb(boxes, 1, 3, 0, 0, 4, 2, 1);     // near
RustLibAPI.putAabb(boxes, 2, 0, 5, 0, 1, 6, 1);     // off to the side

// Direction (2, 0, 0) is not normalized; that is fine.
RaycastResult r = RustLibAPI.raycastAabb(boxes, 3,
        0.0, 0.5, 0.5,      // origin
        2.0, 0.0, 0.0,      // direction
        64.0);              // max distance

if (r.hit()) {
    // r.boxIndex() == 1, r.face() == Face.NEG_X, r.distance() == 3.0
    System.out.printf("hit box %d via %s at (%.2f, %.2f, %.2f)%n",
            r.boxIndex(), r.face(), r.x(), r.y(), r.z());
}
```

### 3. Voxel raycast

```java
int sx = 16, sy = 16, sz = 16;
ByteBuffer grid = ByteBuffer.allocateDirect(sx * sy * sz);   // 1 byte per voxel
int gx = 32, gy = 64, gz = -16;                              // world coordinate of voxel (0,0,0)

// Make the voxel at world (40, 66, -10) solid:
int lx = 40 - gx, ly = 66 - gy, lz = -10 - gz;
grid.put((ly * sz + lz) * sx + lx, (byte) 1);

RaycastResult r = RustLibAPI.raycastVoxels(grid, sx, sy, sz, gx, gy, gz,
        30.5, 66.5, -9.5,       // origin (world coordinates, may be outside the grid)
        1.0, 0.0, 0.0,          // direction
        32.0);

if (r.hit()) {
    // r.voxelX() == 40, r.voxelY() == 66, r.voxelZ() == -10 (world coordinates)
    // r.face() == Face.NEG_X
}
```

### 4. Overlap query

```java
int n = 1000;
ByteBuffer boxes = RustLibAPI.allocateAabbs(n);
// ... fill with RustLibAPI.putAabb(boxes, i, ...) ...

ByteBuffer out = ByteBuffer.allocateDirect(256 * 4).order(ByteOrder.nativeOrder());
int total = RustLibAPI.findOverlappingAabbs(boxes, n, 0, 0, 0, 2, 2, 2, out);

int stored = Math.min(total, out.capacity() / 4);
for (int i = 0; i < stored; i++) {
    int boxIndex = out.getInt(i * 4);
    // handle collision with box boxIndex
}
if (total > stored) {
    // truncated: allocate a buffer for `total` indices and call again
}
```

### 5. LZ4 round trip

```java
byte[] original = ...;                                  // your data
ByteBuffer src = ByteBuffer.allocateDirect(original.length);
src.put(original);

ByteBuffer packed = ByteBuffer.allocateDirect(RustLibAPI.lz4MaxCompressedSize(original.length));
int packedLen = RustLibAPI.lz4Compress(src, original.length, packed);

// Store packedLen and original.length alongside the data: LZ4 blocks do not record the original size.
ByteBuffer restored = ByteBuffer.allocateDirect(original.length);
int restoredLen = RustLibAPI.lz4Decompress(packed, packedLen, restored);   // == original.length

byte[] back = new byte[restoredLen];
restored.get(0, back);   // absolute bulk get
```

For Zstd, guard with `RustLibAPI.isZstdAvailable()` and fall back to LZ4 otherwise.

### 6. Collision: move an entity against blocks

```java
// A floor whose top face is at y = 0.
ByteBuffer ground = RustLibAPI.allocateAabbs(1);
RustLibAPI.putAabb(ground, 0, -5, -1, -5, 5, 0, 5);

// A 0.6 x 1.8 x 0.6 entity at y = 0.5 tries to move down by 1 block.
SweepResult r = RustLibAPI.sweepAabb(ground, 1, 0, 0.5, 0, 0.6, 2.3, 0.6, 0, -1, 0);
// r.dy() == -0.5 (it can only fall to the floor), r.blockedY() == true, r.blockedX() == false
double newY = 0.5 + r.dy();
boolean onGround = r.blockedY();
```

### 7. Frustum culling

```java
// Six planes {a, b, c, d}; normals point INTO the visible volume (here a cube from -10 to 10).
double[] planes = {
         1, 0, 0, 10,   -1, 0, 0, 10,
         0, 1, 0, 10,    0, -1, 0, 10,
         0, 0, 1, 10,    0, 0, -1, 10 };

ByteBuffer boxes = RustLibAPI.allocateAabbs(2);
RustLibAPI.putAabb(boxes, 0, -1, -1, -1, 1, 1, 1);        // inside
RustLibAPI.putAabb(boxes, 1, 50, 50, 50, 51, 51, 51);     // outside

ByteBuffer visible = ByteBuffer.allocateDirect(2);        // 1 byte per box
int count = RustLibAPI.frustumCull(boxes, 2, planes, visible);
// count == 1; visible.get(0) == 1, visible.get(1) == 0
```

### 8. zlib, compatible with `java.util.zip`

```java
ByteBuffer src = ByteBuffer.allocateDirect(data.length);
src.put(data);
ByteBuffer packed = ByteBuffer.allocateDirect(RustLibAPI.zlibMaxCompressedSize(data.length));
int packedLen = RustLibAPI.zlibCompress(src, data.length, packed, 6);

// packed[0, packedLen) is a standard zlib stream: java.util.zip.Inflater can read it,
// and RustLibAPI.zlibDecompress can read what java.util.zip.Deflater wrote.
```

### 9. Reuse buffers per thread

```java
private static final ThreadLocal<ByteBuffer> NOISE_BUF =
        ThreadLocal.withInitial(() -> RustLibAPI.allocateFloats(16 * 16 * 16));

void fillChunk(int chunkX, int chunkZ, int seed) {
    ByteBuffer buf = NOISE_BUF.get();   // allocated once per thread, then reused
    RustLibAPI.fillNoise(NoiseType.PERLIN_3D, buf, 16, 16, 16,
            chunkX * 16f, 0f, chunkZ * 16f, 0.02f, 0.02f, 0.02f, seed, 3);
    // read from buf before the next call on this thread overwrites it
}
```

### 10. Optional dependency wrapper

When your mod works without RustLib, never let a class that mentions `RustLibAPI` load unless RustLib is present. The JVM links classes lazily, so a nested holder class that is only touched after the check is safe:

```java
public final class Accel {
    private static final boolean USABLE = detect();

    private static boolean detect() {
        try {
            Class.forName("dev.rustlib.RustLibAPI");   // is RustLib on the classpath at all?
            return Native.available();                  // loads Native, which touches RustLibAPI
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public static boolean usable() { return USABLE; }

    /** Returns false if RustLib cannot be used, so the caller runs its Java fallback. */
    public static boolean fillNoise(ByteBuffer out, int n, float scale, int seed) {
        if (!USABLE) return false;
        Native.fill(out, n, scale, seed);
        return true;
    }

    /** Only loaded after the checks above, so a missing RustLib never causes NoClassDefFoundError. */
    private static final class Native {
        static boolean available() { return dev.rustlib.RustLibAPI.isAvailable(); }
        static void fill(ByteBuffer out, int n, float scale, int seed) {
            dev.rustlib.RustLibAPI.fillNoise(dev.rustlib.RustLibAPI.NoiseType.PERLIN_3D, out, n, n, n,
                    0f, 0f, 0f, scale, scale, scale, seed, 3);
        }
    }
}
```

This pattern does not depend on the loader. The dependency declaration (`suggests` / `optional`) is what tells the loader to load RustLib first when it is installed.

## Runnable example

[`examples/RustLibDemo.java`](../examples/RustLibDemo.java) calls every function of the API and checks the results. It needs no Minecraft and is the quickest way to see the API working. How to run it is described in [`examples/README.md`](../examples/README.md).
