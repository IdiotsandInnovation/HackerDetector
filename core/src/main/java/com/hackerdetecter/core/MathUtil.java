package com.hackerdetecter.core;

public final class MathUtil {
    private MathUtil() {}

    /** Wraps an angle to [-180, 180). */
    public static double wrap(double deg) {
        deg %= 360.0;
        if (deg >= 180.0) deg -= 360.0;
        if (deg < -180.0) deg += 360.0;
        return deg;
    }

    public static double[] look(double yaw, double pitch) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        double cp = Math.cos(p);
        return new double[]{-Math.sin(y) * cp, -Math.sin(p), Math.cos(y) * cp};
    }

    /** Yaw (deg) needed to look from (fx, fz) towards (tx, tz). */
    public static double yawTo(double fx, double fz, double tx, double tz) {
        return Math.toDegrees(Math.atan2(-(tx - fx), tz - fz));
    }

    /** Pitch (deg) needed to look from f to t. */
    public static double pitchTo(double fx, double fy, double fz, double tx, double ty, double tz) {
        double dx = tx - fx, dz = tz - fz;
        return -Math.toDegrees(Math.atan2(ty - fy, Math.sqrt(dx * dx + dz * dz)));
    }

    /** Angle in degrees between two vectors. */
    public static double angle(double[] a, double[] b) {
        double la = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        double lb = Math.sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2]);
        if (la < 1e-9 || lb < 1e-9) return 0;
        double c = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (la * lb);
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, c))));
    }

    /**
     * How many degrees the look direction of {@code s} is away from touching {@code target}:
     * 0 when the crosshair ray (out to 8 blocks) intersects the box, otherwise the smallest angle
     * between the look direction and any point of the box.
     */
    public static double angleOffBox(PlayerSnapshot s, Box target) {
        double ex = s.x, ey = s.eyeY(), ez = s.z;
        double[] look = s.look();
        if (target.rayHits(ex, ey, ez, look[0], look[1], look[2], 8.0)) return 0;
        if (target.distanceTo(ex, ey, ez) == 0) return 0;
        // the closest direction lies on the box surface; a fine grid over the box is accurate to well under a degree
        final int n = 12;
        double best = 180;
        double[] dir = new double[3];
        for (int i = 0; i <= n; i++) {
            double x = target.minX + (target.maxX - target.minX) * i / n;
            for (int j = 0; j <= n; j++) {
                double y = target.minY + (target.maxY - target.minY) * j / n;
                for (int k = 0; k <= n; k++) {
                    if (i != 0 && i != n && j != 0 && j != n && k != 0 && k != n) continue; // surface only
                    double z = target.minZ + (target.maxZ - target.minZ) * k / n;
                    dir[0] = x - ex;
                    dir[1] = y - ey;
                    dir[2] = z - ez;
                    best = Math.min(best, angle(look, dir));
                }
            }
        }
        return best;
    }

    public static double hypot(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }
}
