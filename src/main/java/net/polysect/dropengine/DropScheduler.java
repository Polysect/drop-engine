package net.polysect.dropengine;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Game-tick queue driven by the host mod's loader hooks. */
public final class DropScheduler {
    private final List<DelayedAction> pending = new ArrayList<>();
    private final Logger logger;

    public DropScheduler(Logger logger) {
        this.logger = logger;
    }

    public void schedule(ServerLevel level, long executeAtGameTime, Runnable action) {
        synchronized (pending) {
            pending.add(new DelayedAction(level.dimension(), executeAtGameTime, action));
        }
    }

    public void tick(MinecraftServer server) {
        List<DelayedAction> ready = new ArrayList<>();
        synchronized (pending) {
            Iterator<DelayedAction> iterator = pending.iterator();
            while (iterator.hasNext()) {
                DelayedAction delayed = iterator.next();
                ServerLevel level = server.getLevel(delayed.dimension());
                if (level != null && level.getGameTime() >= delayed.executeAtGameTime()) {
                    iterator.remove();
                    ready.add(delayed);
                }
            }
        }

        for (DelayedAction delayed : ready) {
            try {
                delayed.action().run();
            } catch (RuntimeException exception) {
                logger.warn("Delayed action failed in {}", delayed.dimension(), exception);
            }
        }
    }

    private record DelayedAction(ResourceKey<Level> dimension, long executeAtGameTime, Runnable action) {
    }
}
