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
     * How many degrees the look direction of {@code s} is away from touching {@code target}.
     * 0 when the crosshair ray (out to 8 blocks) intersects the box.
     */
    public static double angleOffBox(PlayerSnapshot s, Box target) {
        double ex = s.x, ey = s.eyeY(), ez = s.z;
        double[] look = s.look();
        if (target.rayHits(ex, ey, ez, look[0], look[1], look[2], 8.0)) return 0;
        double[] toCenter = {target.centerX() - ex, target.centerY() - ey, target.centerZ() - ez};
        double dist = Math.sqrt(toCenter[0] * toCenter[0] + toCenter[1] * toCenter[1] + toCenter[2] * toCenter[2]);
        double hw = (target.maxX - target.minX) / 2, hh = (target.maxY - target.minY) / 2;
        double radius = Math.sqrt(hw * hw + hh * hh);
        double angularRadius = dist <= radius ? 90 : Math.toDegrees(Math.asin(radius / dist));
        return Math.max(0, angle(look, toCenter) - angularRadius);
    }

    public static double hypot(double a, double b) {
        return Math.sqrt(a * a + b * b);
    }
}
