//! Batched AABB collisions: one query box against N boxes.

/// Writes into `out` the indices of the boxes that overlap `q` (strict overlap:
/// faces that merely touch do NOT count). Returns the total number of overlaps, which may be
/// greater than `out.len()` (`snprintf` style): the caller detects truncation by comparing.
///
/// `boxes` = [minX, minY, minZ, maxX, maxY, maxZ] * n. Simple loop with no costly branches,
/// designed so that LLVM can auto-vectorize it.
pub fn overlaps(boxes: &[f64], q: [f64; 6], out: &mut [i32]) -> usize {
    let mut total = 0usize;
    for (i, c) in boxes.chunks_exact(6).enumerate() {
        let hit = (c[0] < q[3]) & (c[3] > q[0]) & (c[1] < q[4]) & (c[4] > q[1]) & (c[2] < q[5]) & (c[5] > q[2]);
        if hit {
            if total < out.len() {
                out[total] = i as i32;
            }
            total += 1;
        }
    }
    total
}

/// Tolerance used when deciding whether a box is "in front of" the moving box (same value as vanilla).
const EPS: f64 = 1.0e-7;

/// Clips the movement `d` of box `b` along `axis` (0=x, 1=y, 2=z) against all `boxes`.
/// Only boxes that strictly overlap `b` on the other two axes can block the movement.
fn clip_axis(boxes: &[f64], b: &[f64; 6], axis: usize, mut d: f64) -> f64 {
    if d.abs() < EPS {
        return 0.0;
    }
    let (a1, a2) = ((axis + 1) % 3, (axis + 2) % 3);
    for c in boxes.chunks_exact(6) {
        let overlap = (b[a1] < c[a1 + 3]) & (b[a1 + 3] > c[a1]) & (b[a2] < c[a2 + 3]) & (b[a2 + 3] > c[a2]);
        if !overlap {
            continue;
        }
        if d > 0.0 && c[axis] >= b[axis + 3] - EPS {
            d = d.min(c[axis] - b[axis + 3]);
        } else if d < 0.0 && c[axis + 3] <= b[axis] + EPS {
            d = d.max(c[axis + 3] - b[axis]);
        }
    }
    d
}

/// Moves box `b` by `mv` against `boxes`, resolving one axis at a time like vanilla's entity
/// collision: Y first, then the horizontal axis with the larger |movement|, then the other.
/// Returns the movement that can actually be applied and a mask of blocked axes (bit0=x, bit1=y, bit2=z).
pub fn sweep(boxes: &[f64], mut b: [f64; 6], mv: [f64; 3]) -> ([f64; 3], u32) {
    let order = if mv[0].abs() >= mv[2].abs() { [1, 0, 2] } else { [1, 2, 0] };
    let mut res = [0.0f64; 3];
    let mut mask = 0u32;
    for &axis in &order {
        let d = clip_axis(boxes, &b, axis, mv[axis]);
        if d != mv[axis] {
            mask |= 1 << axis;
        }
        res[axis] = d;
        b[axis] += d;
        b[axis + 3] += d;
    }
    (res, mask)
}

/// Frustum culling of N boxes against 6 planes (`[a, b, c, d] * 6`, a point is inside a plane when
/// `a*x + b*y + c*z + d >= 0`). Writes 1 (potentially visible) or 0 (culled) per box into `out`
/// and returns the number of visible boxes. Uses the "positive vertex" test, which never culls a
/// box that touches the frustum (it may keep a few boxes near corners: conservative, like vanilla).
pub fn frustum_cull(boxes: &[f64], planes: &[f64; 24], out: &mut [u8]) -> usize {
    let mut visible = 0usize;
    for (c, o) in boxes.chunks_exact(6).zip(out.iter_mut()) {
        let mut inside = true;
        for p in planes.chunks_exact(4) {
            let x = if p[0] >= 0.0 { c[3] } else { c[0] };
            let y = if p[1] >= 0.0 { c[4] } else { c[1] };
            let z = if p[2] >= 0.0 { c[5] } else { c[2] };
            if p[0] * x + p[1] * y + p[2] * z + p[3] < 0.0 {
                inside = false;
                break;
            }
        }
        *o = inside as u8;
        visible += inside as usize;
    }
    visible
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sweep_floor_wall_and_free() {
        let floor = [-10.0, -1.0, -10.0, 10.0, 0.0, 10.0];
        let player = [0.0, 0.5, 0.0, 0.6, 2.3, 0.6];
        // falling onto the floor: stops at y = 0, blocked on Y only
        let (r, m) = sweep(&floor, player, [0.0, -2.0, 0.0]);
        assert!((r[1] - -0.5).abs() < 1e-9 && m == 0b010);
        // free horizontal movement above the floor
        let (r, m) = sweep(&floor, player, [1.0, 0.0, 0.5]);
        assert_eq!((r, m), ([1.0, 0.0, 0.5], 0));
        // wall at x = 2: stops 1.4 away (box max x is 0.6)
        let wall = [2.0, 0.0, -5.0, 3.0, 5.0, 5.0];
        let (r, m) = sweep(&wall, player, [5.0, 0.0, 0.0]);
        assert!((r[0] - 1.4).abs() < 1e-9 && m == 0b001);
    }

    #[test]
    fn frustum_simple_box_frustum() {
        // an axis-aligned "frustum": the cube [0,10]^3 (inward normals)
        let planes = [
            1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 10.0, //
            0.0, 1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 10.0, //
            0.0, 0.0, 1.0, 0.0, 0.0, 0.0, -1.0, 10.0,
        ];
        let boxes = [
            1.0, 1.0, 1.0, 2.0, 2.0, 2.0, // inside
            -3.0, 1.0, 1.0, -1.0, 2.0, 2.0, // fully outside (-x)
            9.5, 9.5, 9.5, 12.0, 12.0, 12.0, // straddles a corner
            0.0, 0.0, 11.0, 1.0, 1.0, 12.0, // outside (+z)
        ];
        let mut out = [9u8; 4];
        assert_eq!(frustum_cull(&boxes, &planes, &mut out), 2);
        assert_eq!(out, [1, 0, 1, 0]);
    }

    #[test]
    fn overlap_strict_and_truncation() {
        let boxes = [
            0.0, 0.0, 0.0, 1.0, 1.0, 1.0, // 0: overlaps
            1.0, 0.0, 0.0, 2.0, 1.0, 1.0, // 1: only touches the face
            0.5, 0.5, 0.5, 3.0, 3.0, 3.0, // 2: overlaps
        ];
        let q = [0.5, 0.0, 0.0, 1.0, 1.0, 1.0];
        let mut out = [0i32; 1];
        let n = overlaps(&boxes, q, &mut out);
        assert_eq!(n, 2);
        assert_eq!(out[0], 0);
    }
}
