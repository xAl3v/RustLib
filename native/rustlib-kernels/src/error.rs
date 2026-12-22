//! Error codes shared by all kernels. The JNI layer returns them to Java unchanged, and the
//! Java layer translates them into exceptions with a clear message (see `RustLibException`).

pub const ERR_INVALID: i32 = -1; // invalid arguments (null, size, NaN, alignment...)
pub const ERR_BUFFER: i32 = -2; // output buffer too small
pub const ERR_DATA: i32 = -3; // corrupt input data (decompression)
pub const ERR_UNSUPPORTED: i32 = -4; // function not compiled in (e.g. `zstd` feature disabled)
pub const ERR_PANIC: i32 = -99; // panic caught in Rust (set by the JNI layer)
