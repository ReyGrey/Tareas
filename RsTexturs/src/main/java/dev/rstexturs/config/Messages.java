package dev.rstexturs.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Messages {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();

    private Messages() {
    }

    public static Component parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        } else {
            return (Component)(raw.indexOf(38) >= 0 && raw.indexOf(60) < 0 ? LEGACY.deserialize(raw) : MM.deserialize(raw));
        }
    }

    /** Mensaje con el prefijo de RsTexturs. El texto es MiniMessage. */
    public static void send(CommandSender sender, String miniMessage) {
        if (sender != null) {
            String text = Style.prefix() + "<white>" + miniMessage;
            sender.sendMessage(MM.deserialize(sender instanceof Player ? text : Style.stripSprites(text)));
        }
    }

    public static void success(CommandSender sender, String miniMessage) {
        send(sender, Style.sprite("emerald") + " <" + Style.GREEN_L + ">" + miniMessage);
    }

    public static void error(CommandSender sender, String miniMessage) {
        send(sender, Style.sprite("barrier") + " <" + Style.RED_L + ">" + miniMessage);
    }

    public static void info(CommandSender sender, String miniMessage) {
        send(sender, Style.sprite("paper") + " <" + Style.GOLD_L + ">" + miniMessage);
    }

    public static void sendRaw(CommandSender sender, String miniMessage) {
        if (sender != null) {
            sender.sendMessage(parse(miniMessage));
        }
    }

    /**
     * Respuestas de los comandos, escritas con códigos § (§a éxito, §c error, el resto información).
     * Se muestran con el prefijo, el sprite y la paleta de RsTexturs; los colores § internos se respetan.
     */
    public static void legacy(CommandSender sender, String text) {
        if (sender == null || text == null) {
            return;
        }

        String body = text;
        String sprite = Style.sprite("paper");
        String color = Style.GOLD_L;
        if (body.startsWith("§a")) {
            sprite = Style.sprite("emerald");
            color = Style.GREEN_L;
            body = body.substring(2);
        } else if (body.startsWith("§c")) {
            sprite = Style.sprite("barrier");
            color = Style.RED_L;
            body = body.substring(2);
        } else if (body.startsWith("§e") || body.startsWith("§6") || body.startsWith("§7")) {
            body = body.substring(2);
        }

        String head = Style.prefix() + sprite + " ";
        Component prefix = MM.deserialize(sender instanceof Player ? head : Style.stripSprites(head));
        Component message = SECTION.deserialize(body).colorIfAbsent(TextColor.fromHexString(color));
        sender.sendMessage(prefix.append(message));
    }
}
