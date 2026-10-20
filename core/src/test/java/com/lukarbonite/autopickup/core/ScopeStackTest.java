package com.lukarbonite.autopickup.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScopeStackTest {

    @Test
    void popsWhatEachPushRecordedInReverseOrder() {
        ScopeStack<String> s = new ScopeStack<>();
        s.push("outer");
        s.push(null);
        s.push("inner");

        assertEquals("inner", s.pop());
        assertNull(s.pop());
        assertEquals("outer", s.pop());
        assertTrue(s.isEmpty());
    }

    @Test
    void popOnEmptyReturnsNull() {
        assertNull(new ScopeStack<String>().pop());
    }

    @Test
    void clearCurrentThreadEmptiesEveryStack() {
        ScopeStack<String> a = new ScopeStack<>();
        ScopeStack<Integer> b = new ScopeStack<>();
        a.push("left over");
        b.push(1);

        ScopeStack.clearCurrentThread();

        assertTrue(a.isEmpty());
        assertTrue(b.isEmpty());
    }

    @Test
    void tickEndClearsScopes() {
        ScopeStack<String> s = new ScopeStack<>();
        s.push("left over");
        new SessionTracker<Object>(p -> 0, p -> false, (p, x, y, z) -> null).onServerTickEnd();

        assertTrue(s.isEmpty());
    }
}
