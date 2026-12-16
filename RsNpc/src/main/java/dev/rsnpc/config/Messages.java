package dev.rsnpc.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;

public final class Messages {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    public static final String PREFIX = "<gradient:#FFAA00:#FF5555><bold>RsNpc</bold></gradient> <dark_gray>»</dark_gray> ";

    private Messages() {
    }

    public static Component parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        } else {
            return (Component)(raw.indexOf(38) >= 0 && raw.indexOf(60) < 0 ? LEGACY.deserialize(raw) : MM.deserialize(raw));
        }
    }

    public static void send(CommandSender sender, String miniMessage) {
        if (sender != null) {
            sender.sendMessage(parse("<gradient:#FFAA00:#FF5555><bold>RsNpc</bold></gradient> <dark_gray>»</dark_gray> " + miniMessage));
        }
    }

    public static void sendRaw(CommandSender sender, String miniMessage) {
        if (sender != null) {
            sender.sendMessage(parse(miniMessage));
        }
    }
}
