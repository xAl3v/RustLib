# RustLib examples

`RustLibDemo.java` is a runnable tour of the whole RustLib API: noise, raycasts (boxes and voxels), overlap queries,
swept collision, frustum culling, LZ4, zlib (including interoperability with `java.util.zip`) and optional Zstandard.
It needs **no Minecraft**. Each step checks its own result, prints `[ ok ]` or `[FAIL]`, and the process exits with
`0` only if every check passed, so it also works as a quick smoke test of a RustLib build.

The program is written the way an outside mod developer would use the API: check `RustLibAPI.isAvailable()` first,
use direct buffers, batch the work. Read it together with [docs/API.md](../docs/API.md).

## Run it

You need a JDK 25, the RustLib JAR, and the `slf4j-api` JAR (RustLib logs through it; inside Minecraft it is
already provided). From the repository root:

```bash
java -cp rustlib-<version>.jar:slf4j-api-<version>.jar examples/RustLibDemo.java
```

On Windows use `;` instead of `:` in the class path.

- The universal JAR contains the native library for every platform, so no other setup is needed.
- A JAR built locally (`./gradlew build`) contains the native library for your own platform only.
- To try a specific native binary, add `-Drustlib.native.path=/path/to/librustlib.so` (`rustlib.dll` on Windows,
  `librustlib.dylib` on macOS).

Expected last lines: `All checks passed.` When Zstandard is not part of the native build, that step prints `[skip]`;
this is normal because Zstandard is optional.

If RustLib cannot load, the program prints the reason (`RustLibAPI.status()`) and exits with code `2`.

Pass `--require-zstd` after the file name to make a missing Zstandard a failure instead of a skip. The CI does this, because it builds the native library with Zstandard.

## Using the API inside a mod

The demo does not depend on any loader. To use RustLib from a mod, declare the dependency for your loader and, if
RustLib is optional for your mod, wrap the calls as shown in [Recipe 10](../docs/API.md#10-optional-dependency-wrapper).
See [Adding RustLib as a dependency](../docs/API.md#adding-rustlib-as-a-dependency).
