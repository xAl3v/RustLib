//! Binary block compression / decompression: LZ4 (always) and Zstd (`zstd` feature).
//! Operates directly on DirectByteBuffer slices: zero intermediate copies.

use crate::error::{ERR_BUFFER, ERR_DATA};

pub fn lz4_max_size(len: usize) -> usize {
    lz4_flex::block::get_maximum_output_size(len)
}

pub fn lz4_compress(src: &[u8], dst: &mut [u8]) -> Result<usize, i32> {
    lz4_flex::block::compress_into(src, dst).map_err(|_| ERR_BUFFER)
}

pub fn lz4_decompress(src: &[u8], dst: &mut [u8]) -> Result<usize, i32> {
    lz4_flex::block::decompress_into(src, dst).map_err(|e| match e {
        lz4_flex::block::DecompressError::OutputTooSmall { .. } => ERR_BUFFER,
        _ => ERR_DATA,
    })
}

/// Upper bound for the zlib stream of `len` input bytes.
pub fn zlib_max_size(len: usize) -> usize {
    zlib_rs::deflate::compress_bound(len)
}

/// zlib (RFC 1950) compression, the format Minecraft uses for region-file chunks.
/// `level` is clamped to 1..=9 (6 is the usual default). Writes straight into `dst`.
pub fn zlib_compress(src: &[u8], dst: &mut [u8], level: i32) -> Result<usize, i32> {
    use zlib_rs::{deflate::DeflateConfig, ReturnCode};
    // zlib-rs can report success with a truncated stream when `dst` is too small, so require the
    // worst-case size up front: with it, compression can never run out of space.
    if dst.len() < zlib_max_size(src.len()) {
        return Err(ERR_BUFFER);
    }
    let (out, rc) = zlib_rs::deflate::compress_slice(dst, src, DeflateConfig::new(level.clamp(1, 9)));
    match rc {
        ReturnCode::Ok => Ok(out.len()),
        ReturnCode::BufError => Err(ERR_BUFFER),
        _ => Err(ERR_DATA),
    }
}

/// zlib decompression; `dst` must be able to hold the full original data.
pub fn zlib_decompress(src: &[u8], dst: &mut [u8]) -> Result<usize, i32> {
    use zlib_rs::{inflate::InflateConfig, ReturnCode};
    let (out, rc) = zlib_rs::inflate::uncompress_slice(dst, src, InflateConfig::default());
    match rc {
        ReturnCode::Ok | ReturnCode::StreamEnd => Ok(out.len()),
        ReturnCode::BufError => Err(ERR_BUFFER),
        _ => Err(ERR_DATA),
    }
}

#[cfg(feature = "zstd")]
pub fn zstd_compress(src: &[u8], dst: &mut [u8], level: i32) -> Result<usize, i32> {
    zstd::bulk::compress_to_buffer(src, dst, level.clamp(1, 22)).map_err(|_| ERR_BUFFER)
}

#[cfg(feature = "zstd")]
pub fn zstd_decompress(src: &[u8], dst: &mut [u8]) -> Result<usize, i32> {
    zstd::bulk::decompress_to_buffer(src, dst).map_err(|_| ERR_DATA)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lz4_roundtrip() {
        let data: Vec<u8> = (0..100_000u32).map(|i| (i % 251) as u8).collect();
        let mut comp = vec![0u8; lz4_max_size(data.len())];
        let n = lz4_compress(&data, &mut comp).unwrap();
        assert!(n < data.len());
        let mut back = vec![0u8; data.len()];
        let m = lz4_decompress(&comp[..n], &mut back).unwrap();
        assert_eq!(&back[..m], &data[..]);
    }

    #[test]
    fn lz4_errors() {
        let data = vec![7u8; 1000];
        let mut tiny = [0u8; 4];
        assert_eq!(lz4_compress(&data, &mut tiny), Err(ERR_BUFFER));
        let mut out = [0u8; 16];
        assert!(lz4_decompress(&[0xFF, 0xFF, 0xFF], &mut out).is_err());
    }

    #[test]
    fn zlib_roundtrip_and_errors() {
        let data: Vec<u8> = (0..100_000u32).map(|i| (i % 251) as u8).collect();
        let mut comp = vec![0u8; zlib_max_size(data.len())];
        let n = zlib_compress(&data, &mut comp, 6).unwrap();
        assert!(n < data.len());
        let mut back = vec![0u8; data.len()];
        assert_eq!(zlib_decompress(&comp[..n], &mut back), Ok(data.len()));
        assert_eq!(back, data);
        let mut small = vec![0u8; 100];
        assert_eq!(zlib_decompress(&comp[..n], &mut small), Err(ERR_BUFFER));
        assert_eq!(zlib_decompress(&[1, 2, 3, 4], &mut back), Err(ERR_DATA));
        // a truncated stream must never be reported as success
        for cut in [n - 1, n / 2, 3] {
            assert!(zlib_decompress(&comp[..cut], &mut back).is_err(), "truncated at {cut}");
        }
        let mut tiny = [0u8; 4];
        assert_eq!(zlib_compress(&data, &mut tiny, 6), Err(ERR_BUFFER));
    }

    #[cfg(feature = "zstd")]
    #[test]
    fn zstd_roundtrip() {
        let data: Vec<u8> = (0..50_000u32).map(|i| (i % 97) as u8).collect();
        let mut comp = vec![0u8; data.len() + 1024];
        let n = zstd_compress(&data, &mut comp, 3).unwrap();
        let mut back = vec![0u8; data.len()];
        let m = zstd_decompress(&comp[..n], &mut back).unwrap();
        assert_eq!(&back[..m], &data[..]);
    }
}
