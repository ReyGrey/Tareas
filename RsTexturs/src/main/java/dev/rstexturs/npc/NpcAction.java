package dev.rstexturs.npc;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import dev.rstexturs.config.Messages;
import java.util.List;
import java.util.Locale;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class NpcAction {
    private NpcAction() {
    }

    public static void executeAll(JavaPlugin plugin, NpcInstance npc, Player player, List<String> actions, boolean isRightClick) {
        if (actions != null && !actions.isEmpty() && player != null && player.isOnline()) {
            for (String raw : actions) {
                if (raw != null && !raw.isBlank()) {
                    executeOne(plugin, npc, player, raw.trim(), isRightClick);
                }
            }
        }
    }

    private static void executeOne(JavaPlugin plugin, NpcInstance npc, Player player, String raw, boolean isRightClick) {
        NpcAction.ClickFilter filter = NpcAction.ClickFilter.ANY;
        String spec = raw;
        String lower = spec.toLowerCase(Locale.ROOT);
        if (lower.startsWith("right:")) {
            filter = NpcAction.ClickFilter.RIGHT;
            spec = spec.substring("right:".length()).trim();
        } else if (lower.startsWith("left:")) {
            filter = NpcAction.ClickFilter.LEFT;
            spec = spec.substring("left:".length()).trim();
        } else if (lower.startsWith("any:")) {
            spec = spec.substring("any:".length()).trim();
        }

        if ((filter != NpcAction.ClickFilter.RIGHT || isRightClick) && (filter != NpcAction.ClickFilter.LEFT || !isRightClick)) {
            String expanded = applyPlaceholders(player, npc, spec);
            String expandedLower = expanded.toLowerCase(Locale.ROOT);
            if (expandedLower.startsWith("[console]")) {
                String cmd = stripLeadingSlash(expanded.substring("[console]".length()).trim());
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            } else if (expandedLower.startsWith("[player]")) {
                String cmd = stripLeadingSlash(expanded.substring("[player]".length()).trim());
                player.performCommand(cmd);
            } else if (expandedLower.startsWith("[message]")) {
                String msg = expanded.substring("[message]".length()).trim();
                player.sendMessage(Messages.parse(msg));
            } else if (expandedLower.startsWith("[actionbar]")) {
                String msg = expanded.substring("[actionbar]".length()).trim();
                player.sendActionBar(Messages.parse(msg));
            } else if (expandedLower.startsWith("[connect]")) {
                String server = expanded.substring("[connect]".length()).trim();
                if (!server.isEmpty()) {
                    ByteArrayDataOutput out = ByteStreams.newDataOutput();
                    out.writeUTF("Connect");
                    out.writeUTF(server);
                    player.sendPluginMessage(plugin, "BungeeCord", out.toByteArray());
                }
            } else if (expandedLower.startsWith("[anim]")) {
                String animName = expanded.substring("[anim]".length()).trim();
                if (!animName.isEmpty()) {
                    npc.playActionAnimation(animName);
                }
            } else if (expandedLower.startsWith("[sound_action]")) {
                playSound(player, expanded.substring("[sound_action]".length()).trim());
            } else if (!expandedLower.startsWith("[sound]") && !expandedLower.startsWith("[play_sound]")) {
                if (expandedLower.startsWith("[url]")) {
                    String payload = expanded.substring("[url]".length()).trim();
                    int sep = payload.indexOf(124);
                    if (sep > 0) {
                        String label = payload.substring(0, sep).trim();
                        String url = payload.substring(sep + 1).trim();
                        Component comp = Messages.parse(label).clickEvent(ClickEvent.openUrl(url));
                        player.sendMessage(comp);
                    } else {
                        Component comp = Messages.parse("<aqua><underlined>" + payload + "</underlined></aqua>").clickEvent(ClickEvent.openUrl(payload));
                        player.sendMessage(comp);
                    }
                } else {
                    player.performCommand(stripLeadingSlash(expanded));
                }
            } else {
                int prefixLength = expandedLower.startsWith("[play_sound]") ? "[play_sound]".length() : "[sound]".length();
                playSound(player, expanded.substring(prefixLength).trim());
            }
        }
    }

    private static void playSound(Player player, String argsStr) {
        if (!argsStr.isEmpty()) {
            String[] parts = argsStr.split("\\s+");
            String soundKey = parts[0];
            float vol = parts.length >= 2 ? parseFloatOr(parts[1], 1.0F) : 1.0F;
            float pitch = parts.length >= 3 ? parseFloatOr(parts[2], 1.0F) : 1.0F;

            player.playSound(player.getLocation(), resolveSoundKey(soundKey), vol, pitch);
        }
    }

    /** Todas las claves de sonido del servidor (minecraft:entity.player.levelup, ...). */
    public static java.util.List<String> soundKeys() {
        Registry<Sound> sounds = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
        return sounds.stream().map(sound -> sounds.getKeyOrThrow(sound).toString()).sorted().toList();
    }

    /**
     * Acepta claves ("entity.player.levelup", "minecraft:...", sonidos de resource packs) y también
     * el formato antiguo de enum ("ENTITY_PLAYER_LEVELUP"), que se busca en el registro de sonidos.
     */
    static String resolveSoundKey(String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        if (lower.indexOf('.') >= 0 || lower.indexOf(':') >= 0) {
            return lower;
        }

        Registry<Sound> sounds = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
        String wanted = input.toUpperCase(Locale.ROOT);
        return sounds.stream()
            .map(sounds::getKeyOrThrow)
            .filter(key -> key.getKey().toUpperCase(Locale.ROOT).replace('.', '_').equals(wanted))
            .map(NamespacedKey::toString)
            .findFirst()
            .orElse(lower);
    }

    public static String applyPlaceholders(Player player, NpcInstance npc, String input) {
        // Los marcadores de RsNpc siguen funcionando con el nombre nuevo.
        String text = input.replace("%rsnpc_online%", "%rstexturs_online%")
            .replace("%rsnpc_world_players%", "%rstexturs_world_players%")
            .replace("%player%", player.getName())
            .replace("%uuid%", player.getUniqueId().toString())
            .replace("%npc%", npc.getId())
            .replace("%rstexturs_online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
            .replace(
                "%rstexturs_world_players%",
                String.valueOf(npc.getLocation() != null && npc.getLocation().getWorld() != null ? npc.getLocation().getWorld().getPlayers().size() : 0)
            );
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            text = NpcAction.PlaceholderApiBridge.setPlaceholders(player, text);
        }

        return text;
    }

    private static String stripLeadingSlash(String s) {
        return s.startsWith("/") ? s.substring(1) : s;
    }

    private static float parseFloatOr(String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    public enum ClickFilter {
        ANY,
        LEFT,
        RIGHT;
    }

    private static final class PlaceholderApiBridge {
        private static String setPlaceholders(Player player, String text) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
    }
}
