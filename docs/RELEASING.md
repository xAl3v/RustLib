# Releasing RustLib

A release is a Git tag. The JAR always comes from CI, never from a local build.

1. **Set the version** in `gradle.properties` (`mod_version`) and in `native/Cargo.toml` (`version`, and the
   same value for `native/rustlib-kernels/Cargo.toml`), then run `cargo build` once so `Cargo.lock` follows.
   Merge that change into `main` and wait for the `build` workflow to be green.
2. **Tag it**: the tag is `v` + the version, for example `v0.3.0`.
   ```
   git tag v0.3.0
   git push origin v0.3.0
   ```
3. **Wait for the `release` workflow** (Actions tab). It runs the same build and tests as every push, checks that
   the tag matches `mod_version`, and creates a **draft** Release with:
   - `rustlib-<version>+fabric-<minecraft series>.jar`  (the Fabric/Quilt one to publish)
   - `rustlib-<version>+neoforge-<minecraft series>.jar`  (the NeoForge one to publish)
   - `rustlib-<version>+forge-<minecraft series>.jar`  (the Forge one to publish)
   - `rustlib-<version>+<minecraft series>.jar`  (the universal one: Fabric, Quilt, NeoForge and Forge in a single file)
   - a `-sources.jar` for each of them
   - `SHA256SUMS.txt`
4. **Write the notes** in the draft (Releases page): *Added / Changed / Fixed / Notes*, with **Breaking** changes
   highlighted. GitHub pre-fills a list of merged pull requests.
5. **Publish release**. Versions `0.x` are marked as pre-release automatically.
6. Upload the same JAR to CurseForge (type: Alpha / Beta / Release). The display name is just `RustLib <version>`.

If the tag does not match `mod_version`, the workflow fails before creating anything: fix the version, delete the
tag (`git push --delete origin v0.3.0`, `git tag -d v0.3.0`) and tag again.
