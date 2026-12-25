package de.praxios.planes.core.scheduler;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class FoliaScheduler {
    private final Plugin plugin;
    private final boolean folia;
    private final java.util.concurrent.atomic.AtomicInteger taskErrors = new java.util.concurrent.atomic.AtomicInteger();

    public FoliaScheduler(Plugin plugin) {
        this.plugin = plugin;
        this.folia = detectFolia();
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public ScheduledTaskHandle runGlobal(Runnable task) {
        if (folia) {
            ScheduledTask handle = Bukkit.getGlobalRegionScheduler().run(plugin, ignored -> safe(task));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTask(plugin, () -> safe(task));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runGlobalLater(Runnable task, long delayTicks) {
        if (folia) {
            ScheduledTask handle = Bukkit.getGlobalRegionScheduler().runDelayed(plugin, ignored -> safe(task), Math.max(1, delayTicks));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskLater(plugin, () -> safe(task), Math.max(1, delayTicks));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runEntity(Entity entity, Runnable task, Runnable retired) {
        if (folia) {
            ScheduledTask handle = entity.getScheduler().run(plugin, ignored -> safe(task), retired);
            return new ScheduledTaskHandle(handle == null ? () -> { } : handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTask(plugin, () -> {
            if (entity.isValid()) safe(task); else retired.run();
        });
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runEntityLater(Entity entity, Runnable task, long delayTicks, Runnable retired) {
        if (folia) {
            ScheduledTask handle = entity.getScheduler().runDelayed(plugin, ignored -> safe(task), retired, Math.max(1, delayTicks));
            return new ScheduledTaskHandle(handle == null ? () -> { } : handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (entity.isValid()) safe(task); else retired.run();
        }, Math.max(1, delayTicks));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle repeatEntity(Entity entity, Runnable task, long periodTicks, Runnable retired) {
        if (folia) {
            ScheduledTask handle = entity.getScheduler().runAtFixedRate(plugin, ignored -> safe(task), retired, 1, Math.max(1, periodTicks));
            return new ScheduledTaskHandle(handle == null ? () -> { } : handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (entity.isValid()) safe(task); else retired.run();
        }, 1, Math.max(1, periodTicks));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle repeatGlobal(Runnable task, long delayTicks, long periodTicks) {
        if (folia) {
            ScheduledTask handle = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, ignored -> safe(task), Math.max(1, delayTicks), Math.max(1, periodTicks));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskTimer(plugin, () -> safe(task), Math.max(1, delayTicks), Math.max(1, periodTicks));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runRegion(Location location, Runnable task) {
        if (folia) {
            ScheduledTask handle = Bukkit.getRegionScheduler().run(plugin, location, ignored -> safe(task));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTask(plugin, () -> safe(task));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runRegionLater(Location location, Runnable task, long delayTicks) {
        if (folia) {
            ScheduledTask handle = Bukkit.getRegionScheduler().runDelayed(plugin, location, ignored -> safe(task), Math.max(1, delayTicks));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskLater(plugin, () -> safe(task), Math.max(1, delayTicks));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runAsync(Runnable task) {
        if (folia) {
            ScheduledTask handle = Bukkit.getAsyncScheduler().runNow(plugin, ignored -> safe(task));
            return new ScheduledTaskHandle(handle::cancel);
        }
        var handle = Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> safe(task));
        return new ScheduledTaskHandle(handle::cancel);
    }

    public ScheduledTaskHandle runAsyncLater(Runnable task, long delay, TimeUnit unit) {
        if (folia) {
            ScheduledTask handle = Bukkit.getAsyncScheduler().runDelayed(plugin, ignored -> safe(task), delay, unit);
            return new ScheduledTaskHandle(handle::cancel);
        }
        long ticks = Math.max(1, unit.toMillis(delay) / 50);
        var handle = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, () -> safe(task), ticks);
        return new ScheduledTaskHandle(handle::cancel);
    }

    public void shutdown() {
        if (folia) {
            Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
            Bukkit.getAsyncScheduler().cancelTasks(plugin);
        } else {
            Bukkit.getScheduler().cancelTasks(plugin);
        }
    }

    private void safe(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException exception) {
            int count = taskErrors.incrementAndGet();
            if (count <= 5 || count % 100 == 0) plugin.getLogger().severe("Better Planes task failed (error " + count + "): " + exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }
}
