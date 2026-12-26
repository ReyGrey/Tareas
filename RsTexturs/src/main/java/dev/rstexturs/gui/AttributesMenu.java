package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Atributos del NPC. Los NPC de modelo solo admiten invisible, on_fire y silent. */
public final class AttributesMenu extends Menu {
    static final String SECTION = "ATRIBUTOS";
    private static final List<String> POSES = List.of("standing", "crouching", "sitting", "sleeping", "swimming");
    private static final List<String> USE_ITEM = List.of("none", "main_hand", "off_hand");
    private final String id;
    private final NpcMenu parent;

    public AttributesMenu(RsTextursPlugin plugin, Player viewer, String id, NpcMenu parent) {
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
        Map<String, String> attrs = npc.getAttributes();

        this.frame();
        this.toggle(10, Material.GLASS, "glass_bottle", "Invisible", "invisible", attrs);
        this.toggle(11, Material.BLAZE_POWDER, "blaze_powder", "En llamas", "on_fire", attrs);
        this.toggle(12, Material.WHITE_WOOL, "feather", "Silencioso", "silent", attrs);
        if (npc.isPlayerNpc()) {
            this.toggle(13, Material.GRASS_BLOCK, "wheat_seeds", "En el suelo", "on_ground", attrs);
            this.toggle(14, Material.POWDER_SNOW_BUCKET, "powder_snow_bucket", "Temblando", "shaking", attrs);
            this.cycle(15, Material.RED_BED, "Pose", "pose", POSES, attrs);
            this.cycle(16, Material.SHIELD, "Usar objeto", "use_item", USE_ITEM, attrs);
        }
        this.backButton(27, this.parent);
        this.closeButton(35);
    }

    private void toggle(int slot, Material icon, String sprite, String label, String attr, Map<String, String> attrs) {
        boolean on = Boolean.parseBoolean(attrs.getOrDefault(attr, "false"));
        this.set(slot, Items.glow(Items.item(icon, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite(sprite), label, ""),
            Items.lore(SECTION,
                Style.stat("Actual", Style.PURPLE, on ? "<" + Style.GREEN + ">sí" : "<" + Style.RED + ">no"),
                Style.click(Style.PURPLE, "Click para alternar"))), on),
            e -> this.run("attribute", this.id, "set", attr, String.valueOf(!on)));
    }

    private void cycle(int slot, Material icon, String label, String attr, List<String> values, Map<String, String> attrs) {
        String current = attrs.getOrDefault(attr, values.get(0));
        int index = Math.max(0, values.indexOf(current));
        String next = values.get((index + 1) % values.size());
        this.set(slot, Items.item(icon, Style.name(Style.PURPLE, Style.PURPLE_L, null, label, ""),
            Items.lore(SECTION,
                Style.stat("Actual", Style.PURPLE, Items.esc(current)),
                Style.click(Style.PURPLE, "Click para cambiar a " + next))),
            e -> this.run("attribute", this.id, "set", attr, next));
    }
}
