package dev.rstexturs.npc;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType.Play.Client;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity.InteractAction;
import dev.rstexturs.config.PluginConfig;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class NpcInteractListener extends PacketListenerAbstract implements Listener {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final NpcManager npcManager;
    private final Map<UUID, Long> lastClickMs = new ConcurrentHashMap<>();

    public NpcInteractListener(JavaPlugin plugin, PluginConfig config, NpcManager npcManager) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.config = config;
        this.npcManager = npcManager;
    }

    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() == Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity wrapper = new WrapperPlayClientInteractEntity(event);
            int entityId = wrapper.getEntityId();
            NpcInstance npc = this.npcManager.findByEntityId(entityId);
            if (npc != null) {
                if (event.getPlayer() instanceof Player player && player.isOnline()) {
                    InteractAction action = wrapper.getAction();
                    boolean isRightClick = action != InteractAction.ATTACK;
                    long now = System.currentTimeMillis();
                    Long prev = this.lastClickMs.get(player.getUniqueId());
                    if (prev == null || now - prev >= this.config.getClickCooldownMs()) {
                        this.lastClickMs.put(player.getUniqueId(), now);
                        Bukkit.getScheduler().runTask(this.plugin, () -> {
                            if (player.isOnline()) {
                                NpcAction.executeAll(this.plugin, npc, player, npc.getActions(), isRightClick);
                            }
                        });
                    }
                }
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            if (player.isOnline()) {
                this.npcManager.refreshVisibilityForPlayer(player);
            }
        }, 10L);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            if (player.isOnline()) {
                this.npcManager.refreshVisibilityForPlayer(player);
            }
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        this.lastClickMs.remove(player.getUniqueId());
        this.npcManager.hideAllFromPlayer(player);
    }
}
