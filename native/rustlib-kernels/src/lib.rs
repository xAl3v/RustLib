//! RustLib kernels: pure compute code with no JNI and no Java types.
//!
//! Keeping these separate from the FFI layer means they can be unit-tested and benchmarked
//! without a JVM, and reused later by other front-ends (a stable host API, WebAssembly...).

pub mod aabb;
pub mod compress;
pub mod error;
pub mod noise;
pub mod pool;
pub mod raycast;
