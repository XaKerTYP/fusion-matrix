package com.fusionmatrix.util;

import java.util.Locale;

public final class EnergyFormat {
    public static final long SAFE_MAX_ENERGY = Long.MAX_VALUE / 2L; // ~4.61 Exa-EU (prevents long overflow)

    private EnergyFormat() {}

    public static long safeAdd(long a, long b) {
        if (a >= SAFE_MAX_ENERGY - b) {
            return SAFE_MAX_ENERGY;
        }
        return Math.max(0L, a + b);
    }

    public static long safeMultiply(long value, double factor) {
        if (value <= 0L || factor <= 0.0) return 0L;
        double result = value * factor;
        if (result >= SAFE_MAX_ENERGY || Double.isInfinite(result) || Double.isNaN(result)) {
            return SAFE_MAX_ENERGY;
        }
        return (long) result;
    }

    public static String format(long eu) {
        double abs = Math.abs((double) eu);
        String sign = eu < 0 ? "-" : "";
        if (abs >= 1e18) return String.format(Locale.ROOT, "%s%.2f E EU", sign, abs / 1e18);
        if (abs >= 1e15) return String.format(Locale.ROOT, "%s%.2f P EU", sign, abs / 1e15);
        if (abs >= 1e12) return String.format(Locale.ROOT, "%s%.2f T EU", sign, abs / 1e12);
        if (abs >= 1e9)  return String.format(Locale.ROOT, "%s%.2f G EU", sign, abs / 1e9);
        if (abs >= 1e6)  return String.format(Locale.ROOT, "%s%.2f M EU", sign, abs / 1e6);
        if (abs >= 1e3)  return String.format(Locale.ROOT, "%s%.1f k EU", sign, abs / 1e3);
        return sign + Math.abs(eu) + " EU";
    }
}
