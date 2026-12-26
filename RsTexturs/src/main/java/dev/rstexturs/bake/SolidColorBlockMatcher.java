package dev.rstexturs.bake;

import java.util.List;
import org.bukkit.Material;

public final class SolidColorBlockMatcher {
    private static final List<SolidColorBlockMatcher.Entry> PALETTE = List.of(
        new SolidColorBlockMatcher.Entry(Material.WHITE_CONCRETE, 207, 213, 214),
        new SolidColorBlockMatcher.Entry(Material.ORANGE_CONCRETE, 224, 97, 1),
        new SolidColorBlockMatcher.Entry(Material.MAGENTA_CONCRETE, 169, 48, 159),
        new SolidColorBlockMatcher.Entry(Material.LIGHT_BLUE_CONCRETE, 36, 137, 199),
        new SolidColorBlockMatcher.Entry(Material.YELLOW_CONCRETE, 241, 175, 21),
        new SolidColorBlockMatcher.Entry(Material.LIME_CONCRETE, 94, 169, 24),
        new SolidColorBlockMatcher.Entry(Material.PINK_CONCRETE, 214, 101, 143),
        new SolidColorBlockMatcher.Entry(Material.GRAY_CONCRETE, 55, 58, 62),
        new SolidColorBlockMatcher.Entry(Material.LIGHT_GRAY_CONCRETE, 125, 125, 115),
        new SolidColorBlockMatcher.Entry(Material.CYAN_CONCRETE, 21, 119, 136),
        new SolidColorBlockMatcher.Entry(Material.PURPLE_CONCRETE, 100, 32, 156),
        new SolidColorBlockMatcher.Entry(Material.BLUE_CONCRETE, 45, 47, 143),
        new SolidColorBlockMatcher.Entry(Material.BROWN_CONCRETE, 96, 60, 32),
        new SolidColorBlockMatcher.Entry(Material.GREEN_CONCRETE, 73, 91, 36),
        new SolidColorBlockMatcher.Entry(Material.RED_CONCRETE, 142, 33, 33),
        new SolidColorBlockMatcher.Entry(Material.BLACK_CONCRETE, 8, 10, 15),
        new SolidColorBlockMatcher.Entry(Material.SNOW_BLOCK, 249, 254, 254),
        new SolidColorBlockMatcher.Entry(Material.GOLD_BLOCK, 246, 208, 61),
        new SolidColorBlockMatcher.Entry(Material.DIAMOND_BLOCK, 98, 237, 228),
        new SolidColorBlockMatcher.Entry(Material.EMERALD_BLOCK, 42, 203, 88),
        new SolidColorBlockMatcher.Entry(Material.REDSTONE_BLOCK, 175, 24, 5)
    );

    private SolidColorBlockMatcher() {
    }

    public static Material match(int rgb, double maxDistance) {
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int b = rgb & 0xFF;
        Material best = null;
        double bestDistSq = maxDistance * maxDistance;

        for (SolidColorBlockMatcher.Entry entry : PALETTE) {
            double dr = r - entry.r();
            double dg = g - entry.g();
            double db = b - entry.b();
            double distSq = dr * dr + dg * dg + db * db;
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                best = entry.material();
            }
        }

        return best;
    }

    private record Entry(Material material, int r, int g, int b) {
    }
}
