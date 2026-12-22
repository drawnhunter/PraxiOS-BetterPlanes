package de.praxios.planes.core.scheduler;

import java.util.concurrent.atomic.AtomicBoolean;

public final class ScheduledTaskHandle {
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final Runnable cancellation;

    public ScheduledTaskHandle(Runnable cancellation) {
        this.cancellation = cancellation;
    }

    public boolean cancel() {
        if (!cancelled.compareAndSet(false, true)) return false;
        cancellation.run();
        return true;
    }

    public boolean isCancelled() {
        return cancelled.get();
    }
}
