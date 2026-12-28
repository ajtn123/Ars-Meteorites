// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Shape;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Size;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Tier;
import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.*;

class MeteoriteShellTest {
    @Test
    void everyRadiusBelongsToExactlyOneBucketAndEveryTierRetainsSmallerBuckets() {
        int next = 4;
        for (var size : Size.values()) {
            assertEquals(next, size.min);
            int[] outcomes = new int[size.max - size.min + 1];
            for (int ticket = 0; ticket < size.tickets(4, 32); ticket++) {
                int r = size.radius(4, 32, ticket);
                assertSame(size, Size.forRadius(r));
                outcomes[r - size.min]++;
            }
            for (int i = 0; i < outcomes.length; i++) {
                assertTrue(outcomes[i] > 0);
                assertEquals(outcomes[i], outcomes[outcomes.length - i - 1]);
            }
            if (size == Size.MEDIUM) assertArrayEquals(new int[]{1, 2, 4, 2, 1}, outcomes);
            next = size.max + 1;
        }
        assertEquals(33, next);
        assertEquals(1, Size.SMALL.tickets(10, 10));
        assertEquals(0, Size.COLOSSAL.tickets(4, 26));
        assertThrows(IllegalArgumentException.class, () -> Size.SMALL.radius(11, 32, 0));
        assertSame(Tier.BASIC, Tier.weakest(Tier.ZPM, Tier.BASIC, Tier.LV, Tier.HV));
        assertSame(Tier.HV, Tier.weakest(Tier.ZPM, Tier.HV, Tier.IV, Tier.EV));
        int[] limits = {7, 10, 10, 15, 20, 20, 26, 32};
        for (var tier : Tier.values()) for (var size : Size.values()) {
            assertEquals(size.max <= limits[tier.ordinal()], tier.supports(size));
        }
        int[] shapes = new int[Shape.values().length];
        for (int i = 0; i < 100; i++) shapes[Shape.select(i).ordinal()]++;
        assertArrayEquals(new int[]{40, 30, 15, 10, 5}, shapes);
    }

    @Test
    void shapeCountsPricesAndCoreRollsAgreeWithEveryVisitForEveryRadius() {
        for (var size : Size.values()) {
            var range = MeteoriteArray.range(size, 4, 32);
            for (int radius = size.min; radius <= size.max; radius++) {
                for (var shape : Shape.values()) checkBody(shape, radius, range);
            }
        }
    }

    private static void checkBody(Shape shape, int r, MeteoriteArray.Range range) {
        var job = new MeteoriteJob(r, shape, 1999L + r, 47, true);
        int width = 2 * r + 1;
        var visited = new BitSet(width * width * width);
        int[] rolls = {0}, count = {0};
        int batches = 0;
        while (!job.done()) {
            int old = job.visited();
            int layer = job.shell;
            long due = job.due();
            if (job.cursor != 0) assertEquals(0, due);
            assertTrue(due >= 0);
            if (due > 0) job.pay(Math.toIntExact(due));
            job.advance(64, 512, (x, y, z) -> {
                if (Math.abs(x) > r || Math.abs(y) > r || Math.abs(z) > r) fail("Outside work envelope");
                int key = ((x + r) * width + y + r) * width + z + r;
                if (visited.get(key)) fail("Duplicate position");
                if (shape == Shape.ROUND && x * x + y * y + z * z > r * r) fail("Outside sphere");
                visited.set(key);
                if (job.oreRoll()) {
                    if (x == 0 && y == 0 && z == 0) fail("Replaced the plain centre");
                    rolls[0]++;
                }
                count[0]++;
                return true;
            });
            assertTrue(job.visited() - old <= 64);
            assertTrue(job.paid * job.body.totalRolls() >= job.cost() * rolls[0],
                    "An early stop must never buy cheaper ore rolls");
            assertTrue(job.paid >= job.body.volume(layer) * 47L);
            assertEquals(count[0], job.visited());
            assertTrue(++batches < 10_000);
        }
        assertEquals(visited.cardinality(), job.body.volume());
        assertTrue(job.body.volume() >= range.minSites() && job.body.volume() <= range.maxSites());
        assertEquals(job.body.volume() * 47L, job.paid);
        assertEquals(job.cost(), job.paid);
        assertEquals(job.body.volume() * 256.0 / 515, rolls[0], 0.5000001);
        if (shape == Shape.FRAGMENTS) {
            int split = r / 2;
            for (int bit = visited.nextSetBit(0); bit >= 0; bit = visited.nextSetBit(bit + 1)) {
                int axis = (job.seed & 4) == 0 ? bit / (width * width) : bit % width;
                if (Math.abs(axis - r) == split) fail("Fragments joined");
            }
        }
    }

    @Test
    void referencePriceIsStableAndEveryLargerSphereHasMoreOreRolls() {
        int previous = 0;
        for (int r = 4; r <= 32; r++) {
            var body = MeteoriteShell.of(Shape.ROUND, r);
            int rolls = 0;
            for (int s = 0; s <= r; s++) rolls += body.rolls(s);
            assertTrue(rolls > previous);
            previous = rolls;
            if (r == 4) assertEquals(257, body.volume());
            if (r == 5) {
                assertEquals(515, body.volume());
                assertEquals(256, rolls);
                assertEquals(6180, new MeteoriteJob(5, Shape.ROUND, 0, 12, true).cost());
            }
            if (r == 6) assertEquals(460, rolls);
            if (r == 32) assertEquals(137065, body.volume());
        }
    }

    @Test
    void failedVisitsAndRestartsRepeatTheSameUnpaidOrUnloadedPosition() {
        var job = new MeteoriteJob(23, Shape.ROUGH, -924510, 17.25, false);
        job.pay(1);
        job.advance(64, 512, (x, y, z) -> fail("Unpaid shell"));
        assertEquals(0, job.visited());
        assertEquals(17, job.due());
        assertThrows(IllegalArgumentException.class, () -> job.pay(18));
        job.pay(17);
        while (job.shell == 0) job.advance(64, 512, (x, y, z) -> true);
        job.pay((int) job.due());
        int[] blocked = {-1};
        while (blocked[0] < 0) {
            job.advance(64, 512, (x, y, z) -> {
                blocked[0] = (x + 23) * 4096 + (y + 23) * 64 + z + 23;
                return false;
            });
        }
        var copy = new MeteoriteJob(job.radius, job.shape, job.seed, job.rate, job.industrial);
        copy.shell = job.shell;
        copy.rank = job.rank;
        copy.cursor = job.cursor;
        copy.paid = job.paid;
        assertEquals(0, copy.due());
        assertEquals(1, copy.visited());
        copy.advance(1, 512, (x, y, z) -> {
            assertEquals(blocked[0], (x + 23) * 4096 + (y + 23) * 64 + z + 23);
            assertEquals(job.pick(job.visited(), 10000), copy.pick(copy.visited(), 10000));
            assertEquals(job.oreRoll(), copy.oreRoll());
            return true;
        });
        assertEquals(2, copy.visited());
        while (!copy.done()) {
            if (copy.due() > 0) copy.pay((int) copy.due());
            copy.advance(48, 512, (x, y, z) -> true);
        }
        assertEquals(copy.cost(), copy.paid);
        assertEquals(Math.ceil(copy.body.volume() * 17.25), (double) copy.paid);
    }

    @Test
    void partialPaymentsResumeWithoutDiscountingTheInteriorOrChargingTwiceForTheCrust() {
        for (boolean industrial : new boolean[]{false, true}) {
            var job = new MeteoriteJob(5, Shape.ROUND, 37L, 12, industrial);
            while (job.shell < 4) {
                job.pay((int) job.due());
                job.advance(515, 512, (x, y, z) -> true);
            }
            long remaining = job.due();
            job.pay(1);
            var saved = new MeteoriteJob(job.radius, job.shape, job.seed, job.rate, job.industrial);
            saved.shell = job.shell;
            saved.paid = job.paid;
            assertEquals(remaining - 1, saved.due());
            saved.pay((int) saved.due());
            assertEquals(industrial ? 6180 : 257 * 12, saved.paid);
            saved.advance(515, 512, (x, y, z) -> true);
            assertEquals(industrial ? 0 : (515 - 257) * 12, saved.due());
            if (saved.due() > 0) saved.pay((int) saved.due());
            saved.advance(515, 512, (x, y, z) -> true);
            assertTrue(saved.done());
            assertEquals(6180, saved.paid);
        }
    }

    @Test
    void globalBudgetsRotateEvenWhenHeavilyOversubscribed() {
        for (boolean charging : new boolean[]{true, false}) {
            var budget = new FormationBudget();
            int[] turns = new int[193];
            for (int now = 0; now <= turns.length; now++) {
                int edits = 0, scans = 0, draws = 0;
                for (int i = 0; i < turns.length; i++) {
                    var share = budget.take(now, 64, charging);
                    edits += share.sites();
                    scans += share.columns();
                    if (share.draw()) draws++;
                    if (now > 0) turns[i] += charging ? share.draw() ? 1 : 0 : share.sites();
                }
                assertTrue(edits <= FormationBudget.SITES && scans <= FormationBudget.COLUMNS &&
                        draws <= FormationBudget.DRAWS);
            }
            for (int n : turns) assertEquals(charging ? FormationBudget.DRAWS : FormationBudget.SITES, n);
        }
    }

    @Test
    void utilityLayersRetainTheirOwnBoundaries() {
        int[] layers = {3, 1, 4, 1, 10000, 1, 2, 5};
        assertEquals(0, MeteoriteShell.layer(layers, 4, 5));
        assertEquals(1, MeteoriteShell.layer(layers, 5, 5));
        assertEquals(1, MeteoriteShell.layer(layers, 5, 6));
        assertEquals(0, MeteoriteShell.layer(layers, 8, 10));
        assertEquals(1, MeteoriteShell.layer(layers, 9, 10));
    }
}
