package dev.bapp.core;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** A single render pass owns a lazily allocated batch. Never replay abandoned work. */
public final class FrameBatch<T extends FrameBatch.Batch> {
    public interface Batch extends AutoCloseable {
        @Override
        void close();
    }

    private Object owner;
    private T pending;

    public void begin(Object world) {
        end();
        owner = world;
    }

    public T acquire(Object world, Supplier<T> create) {
        if (world == null || world != owner) {
            return null;
        }
        if (pending == null) {
            pending = create.get();
        }
        return pending;
    }

    public boolean pending() {
        return pending != null;
    }

    public void flush(Object world, Consumer<T> draw) {
        try (T batch = pending) {
            pending = null;
            if (world != null && world == owner && batch != null) {
                draw.accept(batch);
            }
        }
    }

    public void end() {
        owner = null;
        if (pending != null) {
            T stale = pending;
            pending = null;
            stale.close();
        }
    }
}
