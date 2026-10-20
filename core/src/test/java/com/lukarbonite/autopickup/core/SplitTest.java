package com.lukarbonite.autopickup.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SplitTest {

    @Test
    void remainderGoesToKiller() {
        assertArrayEquals(new int[] {4, 3, 3}, Split.shares(10, 3));
    }

    @Test
    void singleParticipantGetsEverything() {
        assertArrayEquals(new int[] {7}, Split.shares(7, 1));
    }

    @Test
    void zeroParticipantsIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Split.shares(5, 0));
    }
}
