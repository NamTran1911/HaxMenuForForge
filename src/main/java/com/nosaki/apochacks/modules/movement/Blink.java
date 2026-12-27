package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class Blink extends Module {
    public final NumberSetting maxPackets = addSetting(new NumberSetting(
            "Max Packets", "Maximum queued movement packets", 200.0, 20.0, 400.0, 10.0, ""
    ));
    public final BoolSetting autoFlush = addSetting(new BoolSetting(
            "Auto Flush", "Flush and disable when the queue reaches its limit", true
    ));

    private final ArrayDeque<ServerboundMovePlayerPacket> queue = new ArrayDeque<>(400);
    private volatile boolean flushing;
    private int cachedSuffixCount = -1;
    private String cachedSuffix = "";

    public Blink() {
        super("Blink", "Queues movement packets only and flushes them on disable", Category.MOVEMENT);
    }

    @Override
    public synchronized String getHudSuffix() {
        updateCachedSuffix();
        return cachedSuffix;
    }

    public boolean isFlushing() {
        return flushing;
    }

    public boolean queueMovementPacket(ServerboundMovePlayerPacket packet) {
        boolean queued = false;
        boolean disable = false;
        boolean flush = false;
        synchronized (this) {
            if (flushing || !isEnabled()) {
                return false;
            }

            int limit = Math.max(20, Math.min(400, maxPackets.getInt()));
            if (queue.size() >= limit) {
                disable = autoFlush.get();
                flush = !disable;
            } else {
                queue.addLast(packet);
                updateCachedSuffix();
                queued = true;
                disable = queue.size() >= limit && autoFlush.get();
            }
        }
        if (disable) {
            setEnabled(false);
        } else if (flush) {
            flushQueue();
        }
        return queued;
    }

    public void flushQueue() {
        Minecraft mc = Minecraft.getInstance();
        var connection = mc.getConnection();
        List<ServerboundMovePlayerPacket> queued;
        synchronized (this) {
            if (flushing) {
                return;
            }
            if (connection == null || mc.level == null) {
                queue.clear();
                updateCachedSuffix();
                return;
            }

            flushing = true;
            queued = new ArrayList<>(queue);
            queue.clear();
            updateCachedSuffix();
        }

        try {
            for (ServerboundMovePlayerPacket packet : queued) {
                if (mc.getConnection() != connection || mc.level == null) {
                    break;
                }
                connection.send(packet);
            }
        } finally {
            synchronized (this) {
                flushing = false;
            }
        }
    }

    public synchronized void clearQueue() {
        queue.clear();
        updateCachedSuffix();
    }

    @Override
    protected void onDisable() {
        flushQueue();
    }

    @Override
    public void onLevelReset() {
        clearQueue();
        setEnabled(false);
    }

    @Override
    public void onPanic() {
        flushQueue();
        super.onPanic();
    }

    private void updateCachedSuffix() {
        int count = queue.size();
        if (count != cachedSuffixCount) {
            cachedSuffixCount = count;
            cachedSuffix = count == 0 ? "" : Integer.toString(count);
        }
    }
}
