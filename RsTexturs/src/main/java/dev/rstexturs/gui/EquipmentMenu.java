package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Equipo de un NPC de jugador: se pone el objeto que tengas en la mano. */
public final class EquipmentMenu extends Menu {
    static final String SECTION = "EQUIPO";
    private static final String[][] SLOTS = {
        {"head", "Cabeza", "LEATHER_HELMET"},
        {"chest", "Pecho", "LEATHER_CHESTPLATE"},
        {"legs", "Piernas", "LEATHER_LEGGINGS"},
        {"feet", "Pies", "LEATHER_BOOTS"},
        {"main_hand", "Mano principal", "WOODEN_SWORD"},
        {"off_hand", "Mano secundaria", "SHIELD"},
    };
    private static final int[] POSITIONS = {10, 11, 12, 13, 15, 16};
    private final String id;
    private final NpcMenu parent;

    public EquipmentMenu(RsTextursPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected String section() {
        return SECTION;
    }

    @Override
    protected void build() {
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }

        this.frame();
        Map<String, ItemStack> equipment = npc.getEquipmentSnapshot();
        for (int i = 0; i < SLOTS.length; i++) {
            String slot = SLOTS[i][0];
            ItemStack current = equipment.get(slot);
            String name = Style.name(Style.ORANGE, Style.ORANGE_L, null, SLOTS[i][1], "");
            List<String> lore = Items.lore(SECTION,
                Style.stat("Actual", Style.ORANGE, current == null ? "<dark_gray>vacío" : current.getType().getKey().getKey()),
                Style.click(Style.ORANGE, "Click para poner el objeto de tu mano"),
                Style.click(Style.ORANGE, "Click derecho para quitarlo"));
            ItemStack icon;
            if (current != null) {
                icon = current.clone();
                icon.setAmount(1);
                ItemMeta meta = icon.getItemMeta();
                meta.displayName(Items.text(name));
                meta.lore(lore.stream().map(Items::text).toList());
                icon.setItemMeta(meta);
            } else {
                icon = Items.item(Material.valueOf(SLOTS[i][2]), name, lore);
            }
            this.set(POSITIONS[i], icon, e -> {
                if (e.isRightClick()) {
                    this.run("equipment", this.id, "clear", slot);
                } else {
                    this.run("equipment", this.id, "set", slot, "@hand");
                }
            });
        }
        this.backButton(27, this.parent);
        this.closeButton(35);
    }
}
