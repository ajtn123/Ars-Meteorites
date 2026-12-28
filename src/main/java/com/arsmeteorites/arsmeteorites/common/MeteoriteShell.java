// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Shape;

/**
 * A shape is a nested set of vertical spans. Counting and placement share the same boundary.
 * No chunk reads, voxel lists or per-block saved data are needed, even for a radius of 32.
 */
final class MeteoriteShell {
    private static final MeteoriteShell[][] CACHE =
            new MeteoriteShell[Shape.values().length][MeteoriteArray.MAX_RADIUS + 1];

    private final int radius;
    private final int width;
    private final Shape shape;
    private final int[] volumes;

    static synchronized MeteoriteShell of(Shape shape, int radius) {
        if (radius < MeteoriteArray.MIN_RADIUS || radius > MeteoriteArray.MAX_RADIUS)
            throw new IllegalArgumentException("Bad meteorite radius");
        var list = CACHE[shape.ordinal()];
        if (list[radius] == null) list[radius] = new MeteoriteShell(shape, radius);
        return list[radius];
    }

    private MeteoriteShell(Shape shape, int radius) {
        this.shape = shape;
        this.radius = radius;
        width = 2 * radius + 1;
        volumes = new int[radius + 1];
        volumes[0] = 1;
    }

    // The lower and upper endpoints are -height and +height. -1 describes an empty column.
    private int height(int x, int z, int shell) {
        if (shell <= 0) return shell == 0 && x == 0 && z == 0 ? 0 : -1;
        double remaining = shell * shell - x * x - z * z;
        double scale = 1;
        switch (shape) {
            case ROUND -> {}
            case ELONGATED -> {
                remaining -= 0.92 * z * z;
                scale = 0.76;
            }
            case FLAT -> scale = 0.58;
            case ROUGH -> {
                if (remaining < 0) return -1;
                scale = 0.82 + 0.09 * StrictMath.sin(0.82 * x + 0.31 * z)
                        + 0.06 * StrictMath.cos(0.73 * z - 0.41 * x) + 0.03 * StrictMath.sin(1.3 * z);
            }
            case FRAGMENTS -> {
                // Two full air gaps separate the main body from two smaller lobes.
                int split = radius / 2;
                int u = Math.abs(x);
                if (u == split) return -1;
                if (u < split) {
                    double dx = (double) u * radius / (split - 0.25);
                    remaining = shell * shell - dx * dx - z * z;
                } else {
                    double dx = (2.0 * u - radius - split - 1) * radius / (radius - split);
                    remaining = shell * shell - dx * dx - 2.5 * z * z;
                    scale = 0.6;
                }
            }
        }
        return remaining < 0 ? -1 : (int) (StrictMath.sqrt(remaining) * scale);
    }

    synchronized int volume(int shell) {
        if (shell < 0) return 0;
        if (volumes[shell] == 0) {
            int n = 0;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    int height = height(x, z, shell);
                    if (height >= 0) n += 2 * height + 1;
                }
            }
            volumes[shell] = n;
        }
        return volumes[shell];
    }

    int volume() {
        return volume(radius);
    }

    int sites(int shell) {
        return volume(shell) - volume(shell - 1);
    }

    /**
     * The reference industrial mix has 256 weighted sites per 515 blocks, with a plain centre.
     * Spread the fractional boundary across the last eligible shell. The number of rolls depends
     * only on the actual volume, so buying another size never buys a solid shell by itself.
     */
    int totalRolls() {
        return (int) Math.round(volume() * (256.0 / 515));
    }

    int rolls(int shell) {
        if (shell == 0) return 0;
        return Math.clamp(totalRolls() - (volume(shell - 1) - 1), 0, sites(shell));
    }

    static boolean weighted(int rank, int sites, int rolls, int offset) {
        if (rolls == 0) return false;
        if (rolls == sites) return true;
        long start = (long) rank * rolls + offset;
        return start / sites != (start + rolls) / sites;
    }

    @FunctionalInterface
    interface Site {
        /** False leaves this position next in line, for example when a chunk is unavailable. */
        boolean visit(int x, int y, int z);
    }

    /**
     * The cursor is a stable index into the bounding cube. Skip the entire inner volume by
     * column, charging separately for candidate columns and visits. -1 ends the shell.
     */
    int advance(int shell, int cursor, int maxSites, int maxColumns, Site site) {
        int columns = width * width;
        int column = cursor / width;
        int y = cursor % width - radius;
        while (column < columns && maxColumns-- > 0 && maxSites > 0) {
            int x = column / width - radius;
            int z = column % width - radius;
            int h = height(x, z, shell);
            if (h >= 0) {
                int inner = height(x, z, shell - 1);
                y = Math.max(y, -h);
                while (y <= h) {
                    if (y >= -inner && y <= inner) {
                        y = inner + 1;
                        continue;
                    }
                    if (maxSites == 0 || !site.visit(x, y, z)) return column * width + y + radius;
                    maxSites--;
                    y++;
                }
            }
            column++;
            y = -radius;
        }
        return column >= columns ? -1 : column * width + y + radius;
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
