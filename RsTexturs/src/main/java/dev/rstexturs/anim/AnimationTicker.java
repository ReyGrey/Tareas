package dev.rstexturs.anim;

import dev.rstexturs.config.PluginConfig;
import dev.rstexturs.npc.NpcInstance;
import dev.rstexturs.npc.NpcManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class AnimationTicker implements Runnable {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final NpcManager npcManager;
    private BukkitTask task;
    private long tickCounter = 0L;

    public AnimationTicker(JavaPlugin plugin, PluginConfig config, NpcManager npcManager) {
        this.plugin = plugin;
        this.config = config;
        this.npcManager = npcManager;
    }

    public void start() {
        this.stop();
        this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this, 1L, 1L);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    @Override
    public void run() {
        this.tickCounter++;
        int sampleTicks = this.config.getSampleIntervalTicks();
        boolean checkVisibility = this.tickCounter % 10L == 0L;
        boolean updateHolograms = this.tickCounter % this.config.getHologramUpdateIntervalTicks() == 0L;

        for (NpcInstance npc : this.npcManager.getNpcs()) {
            if (this.tickCounter % 3L == 0L) {
                npc.updateTurnToPlayer();
            }

            if (checkVisibility) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    boolean inRange = npc.isWithinViewDistance(player);
                    if (inRange && !npc.isViewer(player)) {
                        npc.showTo(player);
                    } else if (!inRange && npc.isViewer(player)) {
                        npc.hideFrom(player);
                    }
                }
            }

            npc.tickAnimation(sampleTicks);
            if (updateHolograms) {
                npc.updateHologramPlaceholders();
            }
        }
    }
}
