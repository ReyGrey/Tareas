package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.npc.NpcInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Equipo de un NPC de jugador: se pone el objeto que tengas en la mano. */
public final class EquipmentMenu extends Menu {
    private static final String[][] SLOTS = {
        {"head", "Cabeza", "LEATHER_HELMET"},
        {"chest", "Pecho", "LEATHER_CHESTPLATE"},
        {"legs", "Piernas", "LEATHER_LEGGINGS"},
        {"feet", "Pies", "LEATHER_BOOTS"},
        {"main_hand", "Mano principal", "WOODEN_SWORD"},
        {"off_hand", "Mano secundaria", "SHIELD"},
    };
    private final String id;
    private final NpcMenu parent;

    public EquipmentMenu(RsNpcPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected String title() {
        return "<dark_gray>Equipo » <gold>" + Items.esc(this.id);
    }

    @Override
    protected void build() {
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }

        Map<String, ItemStack> equipment = npc.getEquipmentSnapshot();
        for (int i = 0; i < SLOTS.length; i++) {
            String slot = SLOTS[i][0];
            ItemStack current = equipment.get(slot);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Actual: <white>" + (current == null ? "<dark_gray>vacío" : current.getType().getKey().getKey()));
            lore.add("");
            lore.add("<yellow>Clic</yellow> <gray>poner el objeto de tu mano");
            lore.add("<yellow>Clic derecho</yellow> <gray>quitar");
            ItemStack icon;
            if (current != null) {
                icon = current.clone();
                icon.setAmount(1);
                ItemMeta meta = icon.getItemMeta();
                meta.displayName(Items.text("<yellow>" + SLOTS[i][1]));
                meta.lore(lore.stream().map(Items::text).toList());
                icon.setItemMeta(meta);
            } else {
                icon = Items.item(Material.valueOf(SLOTS[i][2]), "<gray>" + SLOTS[i][1], lore);
            }
            this.set(10 + i + (i >= 4 ? 1 : 0), icon, e -> {
                if (e.isRightClick()) {
                    this.run("equipment", this.id, "clear", slot);
                } else {
                    this.run("equipment", this.id, "set", slot, "@hand");
                }
            });
        }
        this.backButton(18, this.parent);
    }
}
