import dev.rustlib.RaycastResult;
import dev.rustlib.RustLibAPI;
import dev.rustlib.RustLibAPI.NoiseType;
import dev.rustlib.SweepResult;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Runnable tour of the whole RustLib API, written the way an outside mod developer would use it.
 * It needs no Minecraft: only the RustLib core classes. Every step checks its own result, so this file
 * doubles as a smoke test of the API documented in docs/API.md. See examples/README.md for how to run it.
 */
public final class RustLibDemo {
    private static int failures;

    public static void main(String[] args) throws Exception {
        // CI builds the native library with Zstandard, so it passes --require-zstd to turn a missing Zstd into a failure.
        boolean requireZstd = java.util.Arrays.asList(args).contains("--require-zstd");

        // 1. Always check availability first. If the engine cannot load, the game must keep working.
        if (!RustLibAPI.isAvailable()) {
            System.out.println("RustLib is not available: " + RustLibAPI.status());
            System.out.println("A real mod would switch to its own Java code here.");
            System.exit(2);
        }
        System.out.println(RustLibAPI.status());

        noise();
        aabbRaycast();
        voxelRaycast();
        overlaps();
        sweep();
        frustum();
        lz4();
        zlib();
        zstd(requireZstd);

        System.out.println(failures == 0 ? "\nAll checks passed." : "\n" + failures + " check(s) FAILED.");
        System.exit(failures == 0 ? 0 : 1);
    }

    // ---------------------------------------------------------------------------------------- noise
    static void noise() {
        int n = 16;
        ByteBuffer out = RustLibAPI.allocateFloats(n * n * n);
        // One call for the whole chunk: much cheaper than 4096 single-point calls.
        RustLibAPI.fillNoise(NoiseType.SIMPLEX_3D, out, n, n, n,
                0f, 0f, 0f,            // world coordinate of cell (0,0,0)
                0.05f, 0.05f, 0.05f,   // distance between cells
                1234, 4);              // seed, octaves
        // Cell (x, y, z) lives at float index x + n * (y + n * z); byte offset = index * 4.
        float v = out.getFloat((3 + n * (5 + n * 7)) * 4);
        check(v >= -1f && v <= 1f, "noise value is within [-1, 1] (got " + v + ")");

        // The same inputs always give the same output.
        ByteBuffer again = RustLibAPI.allocateFloats(n * n * n);
        RustLibAPI.fillNoise(NoiseType.SIMPLEX_3D, again, n, n, n, 0f, 0f, 0f, 0.05f, 0.05f, 0.05f, 1234, 4);
        check(out.equals(again), "noise is deterministic for the same seed");
    }

    // ---------------------------------------------------------------------------- raycast vs. boxes
    static void aabbRaycast() {
        ByteBuffer boxes = RustLibAPI.allocateAabbs(3);
        RustLibAPI.putAabb(boxes, 0, 10, 0, 0, 11, 2, 1);   // far
        RustLibAPI.putAabb(boxes, 1, 3, 0, 0, 4, 2, 1);     // near: this one must win
        RustLibAPI.putAabb(boxes, 2, 0, 5, 0, 1, 6, 1);     // off to the side

        RaycastResult r = RustLibAPI.raycastAabb(boxes, 3, 0.0, 0.5, 0.5, 2.0, 0.0, 0.0, 64.0);
        check(r.hit() && r.boxIndex() == 1 && r.face() == RaycastResult.Face.NEG_X
                && Math.abs(r.distance() - 3.0) < 1e-9, "raycastAabb hits the nearest box: " + r);

        RaycastResult miss = RustLibAPI.raycastAabb(boxes, 3, 0.0, 0.5, 0.5, -1.0, 0.0, 0.0, 64.0);
        check(!miss.hit(), "raycastAabb miss when pointing away");
    }

    // -------------------------------------------------------------------------- raycast in a voxel grid
    static void voxelRaycast() {
        int sx = 16, sy = 16, sz = 16;
        ByteBuffer grid = ByteBuffer.allocateDirect(sx * sy * sz);   // 1 byte per voxel, 0 = empty
        int gx = 32, gy = 64, gz = -16;                              // world position of voxel (0,0,0)
        grid.put(((66 - gy) * sz + (-10 - gz)) * sx + (40 - gx), (byte) 1);   // solid voxel at world (40, 66, -10)

        RaycastResult r = RustLibAPI.raycastVoxels(grid, sx, sy, sz, gx, gy, gz,
                30.5, 66.5, -9.5, 1.0, 0.0, 0.0, 32.0);
        check(r.hit() && r.voxelX() == 40 && r.voxelY() == 66 && r.voxelZ() == -10
                && r.face() == RaycastResult.Face.NEG_X, "raycastVoxels hits the solid voxel in world coordinates: " + r);
    }

    // --------------------------------------------------------------------------------- overlap query
    static void overlaps() {
        ByteBuffer boxes = RustLibAPI.allocateAabbs(3);
        RustLibAPI.putAabb(boxes, 0, 0, 0, 0, 1, 1, 1);
        RustLibAPI.putAabb(boxes, 1, 5, 0, 0, 6, 1, 1);
        RustLibAPI.putAabb(boxes, 2, 0.5, 0.5, 0.5, 2, 2, 2);

        ByteBuffer found = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder());
        int total = RustLibAPI.findOverlappingAabbs(boxes, 3, 0.2, 0.2, 0.2, 0.8, 0.8, 0.8, found);
        // The return value is the TOTAL; only min(total, capacity / 4) indices were written.
        int stored = Math.min(total, found.capacity() / 4);
        check(total == 2 && stored == 2 && found.getInt(0) == 0 && found.getInt(4) == 2,
                "findOverlappingAabbs returns boxes 0 and 2 (total=" + total + ")");
    }

    // ------------------------------------------------------------------------------- swept collision
    static void sweep() {
        ByteBuffer ground = RustLibAPI.allocateAabbs(1);
        RustLibAPI.putAabb(ground, 0, -5, -1, -5, 5, 0, 5);          // a floor whose top is at y = 0

        // A 0.6 x 1.8 x 0.6 entity hovering at y = 0.5 tries to fall 1 block.
        SweepResult r = RustLibAPI.sweepAabb(ground, 1, 0, 0.5, 0, 0.6, 2.3, 0.6, 0, -1, 0);
        check(Math.abs(r.dy() + 0.5) < 1e-6 && r.blockedY() && !r.blockedX(),
                "sweepAabb stops the fall on the floor (dy=" + r.dy() + ")");
    }

    // ------------------------------------------------------------------------------- frustum culling
    static void frustum() {
        // A cube-shaped "frustum" covering [-10, 10] on every axis. Normals point INTO the volume.
        double[] planes = {
                 1, 0, 0, 10,   -1, 0, 0, 10,
                 0, 1, 0, 10,    0, -1, 0, 10,
                 0, 0, 1, 10,    0, 0, -1, 10 };
        ByteBuffer boxes = RustLibAPI.allocateAabbs(2);
        RustLibAPI.putAabb(boxes, 0, -1, -1, -1, 1, 1, 1);           // inside
        RustLibAPI.putAabb(boxes, 1, 50, 50, 50, 51, 51, 51);        // far outside
        ByteBuffer visible = ByteBuffer.allocateDirect(2);           // one byte per box
        int count = RustLibAPI.frustumCull(boxes, 2, planes, visible);
        check(count == 1 && visible.get(0) == 1 && visible.get(1) == 0, "frustumCull keeps only the inside box");
    }

    // ----------------------------------------------------------------------------------------- LZ4
    static void lz4() {
        byte[] original = sampleData();
        ByteBuffer src = ByteBuffer.allocateDirect(original.length);
        src.put(original);

        ByteBuffer packed = ByteBuffer.allocateDirect(RustLibAPI.lz4MaxCompressedSize(original.length));
        int packedLen = RustLibAPI.lz4Compress(src, original.length, packed);

        // LZ4 blocks do not store the original size: the caller must remember it.
        ByteBuffer restored = ByteBuffer.allocateDirect(original.length);
        int restoredLen = RustLibAPI.lz4Decompress(packed, packedLen, restored);

        byte[] back = new byte[restoredLen];
        restored.get(0, back);
        check(java.util.Arrays.equals(original, back) && packedLen < original.length,
                "LZ4 round trip (" + original.length + " -> " + packedLen + " bytes)");
    }

    // ---------------------------------------------------------------------------------------- zlib
    static void zlib() throws Exception {
        byte[] original = sampleData();
        ByteBuffer src = ByteBuffer.allocateDirect(original.length);
        src.put(original);

        ByteBuffer packed = ByteBuffer.allocateDirect(RustLibAPI.zlibMaxCompressedSize(original.length));
        int packedLen = RustLibAPI.zlibCompress(src, original.length, packed, 6);

        // The result is a standard zlib stream: java.util.zip can read it.
        byte[] stream = new byte[packedLen];
        packed.get(0, stream);
        Inflater inflater = new Inflater();
        inflater.setInput(stream);
        byte[] viaJdk = new byte[original.length];
        int n = inflater.inflate(viaJdk);
        inflater.end();
        check(n == original.length && java.util.Arrays.equals(original, viaJdk),
                "zlib stream written by RustLib is readable with java.util.zip.Inflater");

        // And the other direction: compress with the JDK, decompress with RustLib.
        Deflater deflater = new Deflater(6);
        deflater.setInput(original);
        deflater.finish();
        byte[] jdkOut = new byte[original.length + 64];
        int jdkLen = deflater.deflate(jdkOut);
        deflater.end();
        ByteBuffer jdkPacked = ByteBuffer.allocateDirect(jdkLen);
        jdkPacked.put(0, jdkOut, 0, jdkLen);
        ByteBuffer restored = ByteBuffer.allocateDirect(original.length);
        int restoredLen = RustLibAPI.zlibDecompress(jdkPacked, jdkLen, restored);
        check(restoredLen == original.length, "RustLib reads a zlib stream written by java.util.zip.Deflater");
    }

    // ---------------------------------------------------------------------------------------- zstd
    static void zstd(boolean required) {
        // Zstandard is optional: it only exists in native builds compiled with the `zstd` cargo feature.
        if (!RustLibAPI.isZstdAvailable()) {
            if (required) check(false, "Zstandard is required here but this native build does not include it");
            else System.out.println("[skip] Zstandard is not part of this native build (isZstdAvailable() == false)");
            return;
        }
        byte[] original = sampleData();
        ByteBuffer src = ByteBuffer.allocateDirect(original.length);
        src.put(original);
        ByteBuffer packed = ByteBuffer.allocateDirect(original.length + original.length / 128 + 1024);
        int packedLen = RustLibAPI.zstdCompress(src, original.length, packed, 3);
        ByteBuffer restored = ByteBuffer.allocateDirect(original.length);
        check(RustLibAPI.zstdDecompress(packed, packedLen, restored) == original.length, "Zstandard round trip");
    }

    // -------------------------------------------------------------------------------------- helpers
    private static byte[] sampleData() {
        byte[] data = new byte[64 * 1024];
        for (int i = 0; i < data.length; i++) data[i] = (byte) ((i / 64) % 16);   // very compressible
        return data;
    }

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "[ ok ] " : "[FAIL] ") + what);
        if (!ok) failures++;
    }
}
