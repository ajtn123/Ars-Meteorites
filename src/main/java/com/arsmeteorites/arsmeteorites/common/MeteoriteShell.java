// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

/** Integer lattice shells. The center is shell zero and the outer radius is inclusive. */
final class MeteoriteShell {
    static final int MAX_RADIUS = 50;
    static final int MAX_SITES = 64;
    static final int MAX_CANDIDATES = 512;
    static final int MAX_SOURCE = 2500;

    private static final int[] SITES = new int[MAX_RADIUS + 1];

    static {
        int previous = 0;
        for (int radius = 0; radius <= MAX_RADIUS; radius++) {
            int count = 0;
            for (int x = 0; x <= radius; x++) {
                int extent = radius * radius - x * x;
                for (int y = 0; y * y <= extent; y++) {
                    int z = (int) Math.sqrt(extent - y * y);
                    count += (x == 0 ? 1 : 2) * (y == 0 ? 1 : 2) * (2 * z + 1);
                }
            }
            SITES[radius] = count - previous;
            previous = count;
        }
    }

    private MeteoriteShell() {}

    static long price(double source, int radius) {
        return (long) Math.ceil(SITES[radius] * source);
    }

    @FunctionalInterface
    interface Site {
        /** Return false to pause and retry this site, for example at an unloaded chunk boundary. */
        boolean visit(int x, int y, int z);
    }

    /** The next cube index, or -1 once all the sites of the shell have been visited. */
    static int advance(int radius, int cursor, Site site) {
        int width = 2 * radius + 1;
        int end = width * width * width;
        int limit = Math.min(end, cursor + MAX_CANDIDATES);
        int sites = 0;
        for (; cursor < limit && sites < MAX_SITES; cursor++) {
            int x = cursor / (width * width) - radius;
            int y = cursor / width % width - radius;
            int z = cursor % width - radius;
            if (!contains(radius, x, y, z)) continue;
            sites++;
            if (!site.visit(x, y, z)) return cursor;
        }
        return cursor >= end ? -1 : cursor;
    }

    private static boolean contains(int radius, int x, int y, int z) {
        int squared = x * x + y * y + z * z;
        return squared <= radius * radius && (radius == 0 || squared > (radius - 1) * (radius - 1));
    }

    static int layer(int[] layers, int shell, int radius) {
        int count = layers[layers.length - 2];
        int total = layers[layers.length - 1];
        int cumulative = 0;
        for (int i = 0; i < count; i++) {
            cumulative += layers[count + i];
            if ((long) shell * total <= (long) cumulative * radius) return i;
        }
        return count - 1;
    }
}
