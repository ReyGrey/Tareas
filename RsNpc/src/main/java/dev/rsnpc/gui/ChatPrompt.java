package dev.rsnpc.gui;

import dev.rsnpc.config.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Pide un texto al jugador por el chat (para nombres, ids, escala, etc.). */
public final class ChatPrompt implements Listener {
    private static final long TIMEOUT_TICKS = 20L * 60L;

    private final Plugin plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public ChatPrompt(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Cierra el menú y espera una línea de chat. Si el jugador escribe "cancelar" o pasa un minuto, se llama a onCancel.
     */
    public void ask(Player player, String question, Consumer<String> onInput, Runnable onCancel) {
        Pending previous = this.pending.remove(player.getUniqueId());
        if (previous != null) {
            previous.timeout().cancel();
        }

        player.closeInventory();
        Messages.send(player, question);
        Messages.sendRaw(player, "<gray>Escribe en el chat, o <red>cancelar</red> para volver.</gray>");
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            Pending expired = this.pending.remove(player.getUniqueId());
            if (expired != null && player.isOnline()) {
                Messages.send(player, "<red>Se acabó el tiempo para responder.</red>");
                expired.onCancel().run();
            }
        }, TIMEOUT_TICKS);
        this.pending.put(player.getUniqueId(), new Pending(onInput, onCancel, timeout));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Pending p = this.pending.remove(event.getPlayer().getUniqueId());
        if (p == null) {
            return;
        }

        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            p.timeout().cancel();
            if (!event.getPlayer().isOnline()) {
                return;
            }
            if (text.isEmpty() || text.equalsIgnoreCase("cancelar") || text.equalsIgnoreCase("cancel")) {
                p.onCancel().run();
            } else {
                p.onInput().accept(text);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Pending p = this.pending.remove(event.getPlayer().getUniqueId());
        if (p != null) {
            p.timeout().cancel();
        }
    }

    public void cancelAll() {
        this.pending.values().forEach(p -> p.timeout().cancel());
        this.pending.clear();
    }

    private record Pending(Consumer<String> onInput, Runnable onCancel, BukkitTask timeout) {
    }
}
