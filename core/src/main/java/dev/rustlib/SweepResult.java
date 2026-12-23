package dev.rustlib;

/**
 * Result of {@link RustLibAPI#sweepAabb}: the movement that can actually be applied and which axes were blocked.
 *
 * @param dx       movement allowed along X
 * @param dy       movement allowed along Y
 * @param dz       movement allowed along Z
 * @param blockedX true if the requested X movement was reduced by a collision
 * @param blockedY true if the requested Y movement was reduced by a collision (e.g. landing on the ground)
 * @param blockedZ true if the requested Z movement was reduced by a collision
 */
public record SweepResult(double dx, double dy, double dz, boolean blockedX, boolean blockedY, boolean blockedZ) {}
