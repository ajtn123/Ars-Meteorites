// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.common;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MeteoriteShellTest {

    @Test
    void priceAndPlacementCountEveryPointOnceIncludingBothPoles() {
        for (var radius : new int[] { 0, 1, 5, 10 }) {
            var visited = new HashSet<Integer>();
            for (int shell = 0; shell <= radius; shell++) {
                int before = visited.size();
                int cursor = 0;
                do {
                    int start = cursor;
                    int count = visited.size();
                    cursor = MeteoriteShell.advance(shell, cursor, (x, y, z) -> {
                        assertTrue(x * x + y * y + z * z <= radius * radius);
                        assertTrue(visited.add((x * 32 + y) * 32 + z));
                        return true;
                    });
                    assertTrue(visited.size() - count <= 64);
                    assertTrue(cursor < 0 || (cursor > start && cursor - start <= 512));
                } while (cursor >= 0);
                assertEquals((visited.size() - before) * 47L, MeteoriteShell.price(47, shell));
            }
            int expected = switch (radius) {
                case 0 -> 1;
                case 1 -> 7;
                case 5 -> 515;
                default -> 4169;
            };
            assertEquals(expected, visited.size());
        }
    }

    @Test
    void unloadedSiteIsRetriedBeforeAnyMoreBlocksArePlaced() {
        int[] visited = { 0 };
        int paused = MeteoriteShell.advance(1, 0, (x, y, z) -> {
            if (visited[0] == 2) return false;
            visited[0]++;
            return true;
        });
        assertEquals(2, visited[0]);
        assertEquals(paused, MeteoriteShell.advance(1, paused, (x, y, z) -> false));
        assertEquals(-1, MeteoriteShell.advance(1, paused, (x, y, z) -> {
            visited[0]++;
            return true;
        }));
        assertEquals(6, visited[0]);
    }

    @Test
    void layerBoundariesIncludeTheExactInnerRadius() {
        int[] layers = { 3, 1, 4, 1, 10000, 1, 2, 5 };
        assertEquals(0, MeteoriteShell.layer(layers, 4, 5));
        assertEquals(1, MeteoriteShell.layer(layers, 5, 5));
        assertEquals(1, MeteoriteShell.layer(layers, 5, 6));
        assertEquals(0, MeteoriteShell.layer(layers, 8, 10));
        assertEquals(1, MeteoriteShell.layer(layers, 9, 10));
    }
}
