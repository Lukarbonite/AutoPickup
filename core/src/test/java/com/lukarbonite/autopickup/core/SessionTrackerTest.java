package com.lukarbonite.autopickup.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SessionTrackerTest {

    private static final class FakePlayer {
        final int id;
        boolean spectator;

        FakePlayer(int id) { this.id = id; }
    }

    private static SessionTracker<FakePlayer> tracker() {
        return new SessionTracker<>(p -> p.id, p -> p.spectator, (p, x, y, z) -> "stone");
    }

    @Test
    void offStackBreakIsNotAttributed() {
        // Farm safety: a recent break alone must not make the player own nearby spawns.
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.addBreak(p, 0, 64, 0);

        assertNull(t.currentBreakOwner());
    }

    @Test
    void onStackSpawnIsAttributed() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.enterPlayerBreak(p);
        try {
            assertSame(p, t.currentBreakOwner());
        } finally {
            t.exitPlayerBreak();
        }
        assertNull(t.currentBreakOwner());
    }

    @Test
    void spectatorIsNeverAttributed() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        p.spectator = true;
        t.enterPlayerBreak(p);
        try {
            assertNull(t.currentBreakOwner());
        } finally {
            t.exitPlayerBreak();
        }
    }

    @Test
    void unclosedLinkedContextDoesNotOutliveTick() {
        // Leak guard: a mixin that opens a linked context and misses its close (early return, exception)
        // must not leave the player with a drop context into the next tick.
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.enterPlayerBreak(p);
        t.openLinkedDropContextStrict(0, 64, 0, "stone", false);
        t.exitPlayerBreak();
        t.onServerTickEnd();

        assertFalse(t.hasDropContext(p));
    }

    @Test
    void unclosedUseContextDoesNotOutliveTick() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.openUseContext(p, 0, 64, 0);
        t.onServerTickEnd();

        assertFalse(t.hasDropContext(p));
        assertNull(t.currentBreakOwner());
        assertNull(t.findOwnerInUseContext(0.5, 64.5, 0.5));
    }

    @Test
    void balancedLinkedContextClosesWithinTick() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.enterPlayerBreak(p);
        t.openLinkedDropContextStrict(0, 64, 0, "stone", false);
        assertSame(p, t.findOwnerInDropContext(0.5, 64.5, 0.5));
        t.closeLinkedDropContext();
        t.exitPlayerBreak();

        assertFalse(t.hasDropContext(p));
    }

    @Test
    void breakOwnershipIsForgottenWithEvictedAnchors() {
        // A session remembers 64 positions; ownership of older breaks goes with them.
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        for (int x = 0; x <= 64; x++) t.addBreak(p, x, 64, 0);

        assertNull(t.findOwnerByBreakPos(0.5, 64.5, 0.5));
        assertSame(p, t.findOwnerByBreakPos(1.5, 64.5, 0.5));
        assertSame(p, t.findOwnerByBreakPos(64.5, 64.5, 0.5));
    }

    @Test
    void rebrokenPositionKeepsOwnershipWhenOlderCopyIsEvicted() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.addBreak(p, 0, 64, 0);
        for (int x = 1; x < 64; x++) t.addBreak(p, x, 64, 0);
        t.addBreak(p, 0, 64, 0); // Evicts the first anchor at (0, 64, 0) but holds a newer one

        assertSame(p, t.findOwnerByBreakPos(0.5, 64.5, 0.5));
    }

    @Test
    void expiredSessionForgetsBreakOwnership() {
        SessionTracker<FakePlayer> t = tracker();
        FakePlayer p = new FakePlayer(1);
        t.addBreak(p, 0, 64, 0);
        for (int i = 0; i < 20; i++) t.onServerTickEnd();

        assertNull(t.findOwnerByBreakPos(0.5, 64.5, 0.5));
    }
}
