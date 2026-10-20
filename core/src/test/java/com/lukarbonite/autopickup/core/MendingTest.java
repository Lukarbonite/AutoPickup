package com.lukarbonite.autopickup.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MendingTest {

    // An item is an int[1] holding its damage, so tests need no item stack type.
    private static int repair(int experience, List<int[]> mendable) {
        return Mending.repair(experience, mendable, bound -> 0, a -> a[0], (a, v) -> a[0] = v);
    }

    @Test
    void leftoverXpIsReturnedAndRepairedItemRemoved() {
        int[] item = {3};
        List<int[]> mendable = new ArrayList<>(Arrays.asList(new int[][] {item}));

        int left = repair(5, mendable);

        assertEquals(0, item[0]);
        assertEquals(3, left);
        assertTrue(mendable.isEmpty());
    }

    @Test
    void partialRepairKeepsItem() {
        int[] item = {10};
        List<int[]> mendable = new ArrayList<>(Arrays.asList(new int[][] {item}));

        int left = repair(2, mendable);

        assertEquals(6, item[0]);
        assertEquals(0, left);
        assertEquals(1, mendable.size());
    }

    @Test
    void noMendableItemsKeepsAllXp() {
        assertEquals(5, repair(5, new ArrayList<>()));
    }
}
