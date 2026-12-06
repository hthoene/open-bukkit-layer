// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

/** Vanilla's table-based math where its results differ from {@link Math}'s in the last digits. */
final class VMath {
    private static final double FRAC_BIAS = Double.longBitsToDouble(4805340802404319232L);
    private static final double[] ASIN = new double[257];
    private static final double[] COS = new double[257];

    static {
        for (int i = 0; i < 257; i++) {
            double asin = Math.asin(i / 256.0);
            COS[i] = Math.cos(asin);
            ASIN[i] = asin;
        }
    }

    private VMath() {
    }

    /** Vanilla's {@code Mth.atan2}: the arc tangent from a table and one correction step. */
    static double atan2(double y, double x) {
        double d0 = x * x + y * y;
        if (Double.isNaN(d0)) {
            return Double.NaN;
        }
        boolean negY = y < 0;
        if (negY) {
            y = -y;
        }
        boolean negX = x < 0;
        if (negX) {
            x = -x;
        }
        boolean swapped = y > x;
        if (swapped) {
            double t = y;
            y = x;
            x = t;
        }
        double inv = invSqrt(d0);
        x *= inv;
        y *= inv;
        double d2 = FRAC_BIAS + y;
        int i = (int) Double.doubleToRawLongBits(d2);
        double d3 = ASIN[i];
        double d4 = COS[i];
        double d5 = d2 - FRAC_BIAS;
        double d6 = y * d4 - x * d5;
        double d7 = (6.0 + d6 * d6) * d6 * 0.16666666666666666;
        double d8 = d3 + d7;
        if (swapped) {
            d8 = Math.PI / 2 - d8;
        }
        if (negX) {
            d8 = Math.PI - d8;
        }
        return negY ? -d8 : d8;
    }

    private static double invSqrt(double x) {
        double half = 0.5 * x;
        double y = Double.longBitsToDouble(6910469410427058090L - (Double.doubleToRawLongBits(x) >> 1));
        return y * (1.5 - half * y * y);
    }

    /** Vanilla's {@code Mth.wrapDegrees(float)}: into [-180, 180). */
    static float wrapDegrees(float degrees) {
        float f = degrees % 360.0F;
        if (f >= 180.0F) {
            f -= 360.0F;
        }
        if (f < -180.0F) {
            f += 360.0F;
        }
        return f;
    }
}
