package dev.rstexturs.config;

import java.util.regex.Pattern;
import org.bukkit.entity.Player;

/**
 * Estilo visual de RsTexturs (menús, diálogos y chat), basado en rs_npc_edit.yml:
 * separadores "<st>  </st>ʚ", degradados de tres paradas y sprites de MiniMessage.
 */
public final class Style {
    private static final Pattern ATLAS = Pattern.compile("[a-z0-9_.\\-:/]+");

    // Paleta (pares color / color claro) tomada de rs_npc_edit.yml
    public static final String ORANGE = "#FF9A3C";
    public static final String ORANGE_L = "#FFD85A";
    public static final String RED = "#FF6262";
    public static final String RED_L = "#FF9D9D";
    public static final String GREEN = "#7EFF62";
    public static final String GREEN_L = "#9EFF9D";
    public static final String GOLD = "#FFBB32";
    public static final String GOLD_L = "#FFD85A";
    public static final String BLUE = "#68AFFF";
    public static final String BLUE_L = "#99C9FF";
    public static final String BLUE_D = "#7294DE";
    public static final String PURPLE = "#B57CFF";
    public static final String PURPLE_L = "#D7B8FF";

    public static final String SEP = "<st>  </st>ʚ";
    public static final String SEP_END = "ɞ<st>  </st>";

    public static final String SOUND_OPEN = "block.bamboo_wood_trapdoor.close";
    public static final String SOUND_CLICK = "block.lever.click";

    private static String spriteAtlas = "items";

    private Style() {
    }

    /** Atlas de los sprites de ítems: "items" en 1.21.11+, "blocks" en 1.21.9-1.21.10. */
    public static void setSpriteAtlas(String atlas) {
        String value = atlas == null ? "" : atlas.trim().toLowerCase(java.util.Locale.ROOT);
        spriteAtlas = ATLAS.matcher(value).matches() ? value : "items";
    }

    /** Sprite de una textura de ítem vanilla, por ejemplo sprite("emerald"). */
    public static String sprite(String itemTexture) {
        return "<sprite:\"" + spriteAtlas + "\":\"item/" + itemTexture + "\">";
    }

    public static String grad(String color, String light, String text) {
        return "<gradient:" + color + ":" + light + ":" + color + ">" + text + "</gradient>";
    }

    /** Título de inventario o diálogo: "  ──ʚ RS NPC EDIT ɞ──". */
    public static String title(String section) {
        return title("RS NPC", section);
    }

    /** Título con otra marca, por ejemplo title("RS BOSS", "LISTA"). */
    public static String title(String brand, String section) {
        return "<dark_gray>  " + SEP + " " + brand + " " + section + " <dark_gray>" + SEP_END + " ";
    }

    /** Nombre de botón con separador y sprite: "──ʚ [sprite] Texto NEGRITA". */
    public static String name(String color, String light, String sprite, String white, String bold) {
        String icon = sprite == null ? "" : sprite + " ";
        String strong = bold == null || bold.isEmpty() ? "" : " " + grad(color, light, "<b>" + bold + "</b>");
        return "<" + color + "> " + SEP + " " + icon + "<white>" + white + strong + " ";
    }

    /** Nombre corto en degradado, como "Crear NPC" o "Recargar plugin" en el yml. */
    public static String label(String color, String light, String sprite, String text) {
        String icon = sprite == null ? "" : sprite + " ";
        return icon + grad(color, light, " " + text + " ");
    }

    /** Primera línea del lore: "  @ RS NPC EDIT". */
    public static String header(String section) {
        return header("RS NPC", section);
    }

    public static String header(String brand, String section) {
        return "<dark_gray>  @ " + brand + " " + section + " ";
    }

    /** Línea de dato: "  Clave valor". */
    public static String stat(String key, String color, Object value) {
        return "<white>  " + key + " <" + color + ">" + value + " ";
    }

    /** Línea de acción: "──ʚ Click para ...". */
    public static String click(String color, String text) {
        return "<" + color + "> " + SEP + " <white>" + text + " ";
    }

    public static String prefix() {
        return sprite("armor_stand") + " " + grad(GOLD, GOLD_L, "<b>RS TEXTURS</b>") + " <dark_gray>" + SEP_END + "</dark_gray> ";
    }

    /** Quita los sprites y cabezas (para la consola, que no los puede dibujar). */
    public static String stripSprites(String miniMessage) {
        return miniMessage.replaceAll("<(sprite|head):[^>]*> ?", "");
    }

    public static void openSound(Player player) {
        player.playSound(player.getLocation(), SOUND_OPEN, 0.8F, 1.0F);
    }

    public static void clickSound(Player player) {
        player.playSound(player.getLocation(), SOUND_CLICK, 0.6F, 1.0F);
    }
}
