package com.lukarbonite.autopickup.core;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pairs a mixin's HEAD open with its RETURN close. HEAD pushes what it opened (or null when it opened
 * nothing) and RETURN pops it, so the close never re-evaluates the opening condition, which may have
 * changed during the call (an item broke, a block was removed). Every push is popped exactly once
 * when HEAD pushes on every path and RETURN pops on every path.
 *
 * <p>Per thread, like the injected calls themselves. {@link #clearCurrentThread()} drops anything an
 * exception left behind; {@link SessionTracker#onServerTickEnd()} calls it once per tick.
 */
public final class ScopeStack<T> {

    private static final List<ScopeStack<?>> ALL = new CopyOnWriteArrayList<>();
    // ArrayDeque rejects null, so "opened nothing" is stored as this marker.
    private static final Object NOTHING = new Object();

    private final ThreadLocal<ArrayDeque<Object>> stack = ThreadLocal.withInitial(ArrayDeque::new);

    public ScopeStack() {
        ALL.add(this);
    }

    /** Records what this call opened; null means nothing, which the matching pop returns. */
    public void push(T opened) {
        stack.get().push(opened == null ? NOTHING : opened);
    }

    /** Returns what the matching push recorded, or null if it opened nothing or was never pushed. */
    @SuppressWarnings("unchecked")
    public T pop() {
        ArrayDeque<Object> s = stack.get();
        if (s.isEmpty()) return null;
        Object o = s.pop();
        return o == NOTHING ? null : (T) o;
    }

    public boolean isEmpty() {
        return stack.get().isEmpty();
    }

    /** Empties every scope stack on the calling thread. */
    public static void clearCurrentThread() {
        for (ScopeStack<?> s : ALL) s.stack.get().clear();
    }
}
