// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import java.util.Locale;

/** Shared by the server and the planning screen. A tier places a ceiling on size, never on composition. */
public final class MeteoriteArray {
    public static final int MIN_RADIUS = 4;
    public static final int MAX_RADIUS = 32;
    public static final int REACH = 32;
    public static final int PYLON_DISTANCE = 3;

    private MeteoriteArray() {}

    public enum Size {
        VERY_SMALL(4, 1, 2, 2, 1),
        SMALL(8, 1, 2, 1),
        MEDIUM(11, 1, 2, 4, 2, 1),
        LARGE(16, 1, 2, 4, 2, 1),
        VERY_LARGE(21, 1, 2, 3, 3, 2, 1),
        COLOSSAL(27, 1, 2, 3, 3, 2, 1);

        public final int min;
        public final int max;
        private final int[] weights;

        Size(int min, int... weights) {
            this.min = min;
            this.max = min + weights.length - 1;
            this.weights = weights;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public int tickets(int floor, int ceiling) {
            int total = 0;
            for (int r = Math.max(min, floor); r <= Math.min(max, ceiling); r++) total += weights[r - min];
            return total;
        }

        int radius(int floor, int ceiling, int ticket) {
            if (ticket < 0) throw new IllegalArgumentException("Negative ticket");
            for (int r = Math.max(min, floor); r <= Math.min(max, ceiling); r++) {
                ticket -= weights[r - min];
                if (ticket < 0) return r;
            }
            throw new IllegalArgumentException("No radius for ticket");
        }

        public static Size forRadius(int radius) {
            for (var size : values()) if (radius >= size.min && radius <= size.max) return size;
            throw new IllegalArgumentException("Radius out of range");
        }
    }

    public record Range(int minSites, int maxSites) {}

    /** Include all possible shapes. Only outer footprints are counted and each is cached. */
    public static Range range(Size size, int floor, int ceiling) {
        int min = Integer.MAX_VALUE, max = 0;
        for (int r = Math.max(floor, size.min); r <= Math.min(ceiling, size.max); r++) {
            for (var shape : Shape.values()) {
                int sites = MeteoriteShell.of(shape, r).volume();
                min = Math.min(min, sites);
                max = Math.max(max, sites);
            }
        }
        return new Range(max == 0 ? 0 : min, max);
    }

    public enum Tier {
        BASIC(Size.VERY_SMALL, 250, 4),
        LV(Size.SMALL, 500, 8),
        MV(Size.SMALL, 1_000, 12),
        HV(Size.MEDIUM, 2_500, 16),
        EV(Size.LARGE, 5_000, 24),
        IV(Size.LARGE, 10_000, 32),
        LuV(Size.VERY_LARGE, 25_000, 48),
        ZPM(Size.COLOSSAL, 50_000, 64);

        public final Size max;
        public final int source;
        public final int sites;

        Tier(Size max, int source, int sites) {
            this.max = max;
            this.source = source;
            this.sites = sites;
        }

        public boolean supports(Size size) {
            return size.ordinal() <= max.ordinal();
        }

        public static Tier weakest(Tier north, Tier east, Tier south, Tier west) {
            return values()[Math.min(Math.min(north.ordinal(), east.ordinal()), Math.min(south.ordinal(), west.ordinal()))];
        }
    }

    public enum Shape {
        ROUND, ROUGH, ELONGATED, FLAT, FRAGMENTS;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Shape select(int ticket) {
            if (ticket < 0 || ticket >= 100) throw new IllegalArgumentException("Invalid shape ticket");
            return ticket < 40 ? ROUND : ticket < 70 ? ROUGH : ticket < 85 ? ELONGATED :
                    ticket < 95 ? FLAT : FRAGMENTS;
        }
    }
}
