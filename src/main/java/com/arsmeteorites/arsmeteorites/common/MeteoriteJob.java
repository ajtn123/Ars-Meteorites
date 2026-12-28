// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Shape;

/** Everything that can change the outcome is chosen once. Save the cursor, never a list of blocks. */
final class MeteoriteJob {
    final int radius;
    final Shape shape;
    final long seed;
    final double rate;
    final boolean industrial;
    final MeteoriteShell body;
    int shell;
    int cursor;
    int rank;
    int placed;
    long paid;

    MeteoriteJob(int radius, Shape shape, long seed, double rate, boolean industrial) {
        this.radius = radius;
        this.shape = shape;
        this.seed = seed;
        this.rate = rate;
        this.industrial = industrial;
        body = MeteoriteShell.of(shape, radius);
    }

    long cost() {
        return (long) Math.ceil(body.volume() * rate);
    }

    int visited() {
        return body.volume(shell - 1) + rank;
    }

    boolean done() {
        return shell > radius;
    }

    long due() {
        if (done()) return 0;
        int volume = body.volume(shell);
        long target = (long) Math.ceil(volume * rate);
        if (industrial) {
            // The rich interior grows first. Stopping before the plain crust must not halve the ore price.
            int quota = body.totalRolls();
            int rolls = Math.min(volume - 1, quota);
            long share = rolls == quota ? cost() : (long) Math.ceil((double) cost() * rolls / quota);
            target = Math.max(target, share);
        }
        return target - paid;
    }

    void pay(int amount) {
        if (amount <= 0 || amount > due()) throw new IllegalArgumentException("Invalid Source payment");
        paid += amount;
    }

    // Stateless rolls keep the mineral sequence stable over saves, pauses and chunk retries.
    int pick(int index, int bound) {
        long bits = seed + 0x9e3779b97f4a7c15L * (index + 1L);
        bits = (bits ^ bits >>> 30) * 0xbf58476d1ce4e5b9L;
        bits = (bits ^ bits >>> 27) * 0x94d049bb133111ebL;
        return (int) (((bits ^ bits >>> 31) >>> 1) % bound);
    }

    boolean oreRoll() {
        int sites = body.sites(shell);
        return sites > 0 && MeteoriteShell.weighted(rank, sites, body.rolls(shell), pick(-shell - 1, sites));
    }

    void advance(int maxSites, int maxColumns, MeteoriteShell.Site site) {
        if (done() || due() != 0 || maxSites < 1 || maxColumns < 1) return;
        int next = body.advance(shell, cursor, maxSites, maxColumns, (x, y, z) -> {
            if ((seed & 1) != 0) x = -x;
            if ((seed & 2) != 0) z = -z;
            boolean visited = (seed & 4) == 0 ? site.visit(x, y, z) : site.visit(z, y, x);
            if (visited) rank++;
            return visited;
        });
        if (next < 0) {
            shell++;
            cursor = 0;
            rank = 0;
        } else {
            cursor = next;
        }
    }
}
