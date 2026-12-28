// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

/** Per server, shared across dimensions. Rotate the remainder among active braziers. */
final class FormationBudget {
    static final int SITES = 128;
    static final int COLUMNS = 2_048;
    static final int DRAWS = 8;
    private int tick = Integer.MIN_VALUE;
    private int requests, demand, sites, columns, draws;

    record Slice(int sites, int columns, boolean draw) {}

    Slice take(int now, int rate, boolean charging) {
        if (tick != now) {
            demand = tick + 1 == now ? Math.max(1, requests) : 1;
            tick = now;
            requests = 0;
            sites = SITES;
            columns = COLUMNS;
            draws = DRAWS;
        }
        int rank = Math.floorMod(now + requests++, demand);
        if (charging) {
            boolean draw = draws > 0 && share(DRAWS, rank) > 0;
            if (draw) draws--;
            return new Slice(0, 0, draw);
        }
        int edits = Math.min(sites, Math.min(rate, share(SITES, rank)));
        int scans = Math.min(columns, Math.min(512, share(COLUMNS, rank)));
        if (edits == 0 || scans == 0) return new Slice(0, 0, false);
        sites -= edits;
        columns -= scans;
        return new Slice(edits, scans, false);
    }

    private int share(int total, int rank) {
        return total / demand + (rank < total % demand ? 1 : 0);
    }
}
