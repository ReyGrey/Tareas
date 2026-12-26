package dev.rstexturs.gui;

import dev.rstexturs.config.Style;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/** Construye los ítems de los menús. Los textos usan MiniMessage. */
public final class Items {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Items() {
    }

    public static Component text(String miniMessage) {
        return MM.deserialize(miniMessage).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Escapa texto que viene de datos (ids, nombres) para que no se interprete como MiniMessage. */
    public static String esc(String raw) {
        return raw == null ? "" : MM.escapeTags(raw);
    }

    public static ItemStack item(Material material, String name, String... lore) {
        return item(material, name, Arrays.asList(lore));
    }

    public static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(text(name));
        List<Component> lines = new ArrayList<>(lore.size());
        for (String line : lore) {
            lines.add(text(line));
        }
        meta.lore(lines);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack head(String ownerName, String name, List<String> lore) {
        ItemStack stack = item(Material.PLAYER_HEAD, name, lore);
        if (ownerName != null && !ownerName.isBlank() && stack.getItemMeta() instanceof SkullMeta skull) {
            skull.setPlayerProfile(Bukkit.createProfile(ownerName));
            stack.setItemMeta(skull);
        }
        return stack;
    }

    public static ItemStack glow(ItemStack stack, boolean glowing) {
        ItemMeta meta = stack.getItemMeta();
        meta.setEnchantmentGlintOverride(glowing ? Boolean.TRUE : null);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Cristal amarillo de decoración: " @ RS NPC <sección> ". */
    public static ItemStack decor(String section) {
        return decor("RS NPC", section);
    }

    public static ItemStack decor(String brand, String section) {
        return item(Material.YELLOW_STAINED_GLASS_PANE, Style.grad(Style.GOLD, Style.GOLD_L, " @ " + brand + " " + section + " "));
    }

    /** Lista de lore que empieza con la cabecera "  @ RS NPC <sección>" y una línea en blanco. */
    public static List<String> lore(String section, String... lines) {
        List<String> lore = new ArrayList<>(lines.length + 2);
        lore.add(Style.header(section));
        lore.add("");
        lore.addAll(Arrays.asList(lines));
        return lore;
    }
}
