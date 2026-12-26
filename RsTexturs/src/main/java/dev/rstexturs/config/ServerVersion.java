package dev.rstexturs.config;

import java.util.Arrays;
import java.util.logging.Logger;
import org.bukkit.Bukkit;

/** Versión de Minecraft del servidor ("1.21.9", "26.1.2", "26.3"...) y rango soportado. */
public final class ServerVersion {
    public static final int[] MIN_SUPPORTED = {1, 21, 9};
    public static final int[] MAX_SUPPORTED = {26, 3};
    private static final int[] ITEMS_ATLAS_SINCE = {1, 21, 11};

    private ServerVersion() {
    }

    public static int[] current() {
        return parse(Bukkit.getMinecraftVersion());
    }

    /** Convierte "26.1.2" en {26, 1, 2}. Ignora sufijos como "-pre1" o "-rc-2". */
    static int[] parse(String version) {
        String clean = version == null ? "" : version.split("[^0-9.]", 2)[0];
        return Arrays.stream(clean.split("\\.")).filter(s -> !s.isEmpty()).mapToInt(Integer::parseInt).toArray();
    }

    /** Compara versiones; las partes que faltan cuentan como 0. */
    static int compare(int[] a, int[] b) {
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    /** Atlas de los sprites de ítems: "items" desde 1.21.11, antes "blocks". */
    public static String itemSpriteAtlas() {
        return compare(current(), ITEMS_ATLAS_SINCE) >= 0 ? "items" : "blocks";
    }

    /** Avisa en consola si el servidor está fuera del rango probado (1.21.9 a 26.3). */
    public static void warnIfUnsupported(Logger logger) {
        int[] version = current();
        // 26.3.x sigue dentro del rango: solo se compara mayor y menor con el máximo.
        int[] majorMinor = Arrays.copyOf(version, Math.min(version.length, 2));
        if (compare(version, MIN_SUPPORTED) < 0 || compare(majorMinor, MAX_SUPPORTED) > 0) {
            logger.warning("RsTexturs está hecho para Paper 1.21.9 a 26.3; este servidor es " + Bukkit.getMinecraftVersion()
                + ". Puede que algo no funcione.");
        }
    }
}
