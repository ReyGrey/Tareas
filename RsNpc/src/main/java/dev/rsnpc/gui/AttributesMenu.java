package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.npc.NpcInstance;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Atributos del NPC. Los NPC de modelo solo admiten invisible, on_fire y silent. */
public final class AttributesMenu extends Menu {
    private static final List<String> POSES = List.of("standing", "crouching", "sitting", "sleeping", "swimming");
    private static final List<String> USE_ITEM = List.of("none", "main_hand", "off_hand");
    private final String id;
    private final NpcMenu parent;

    public AttributesMenu(RsNpcPlugin plugin, Player viewer, String id, NpcMenu parent) {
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
        return "<dark_gray>Atributos » <gold>" + Items.esc(this.id);
    }

    @Override
    protected void build() {
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }
        Map<String, String> attrs = npc.getAttributes();

        this.toggle(10, Material.GLASS, "Invisible", "invisible", attrs);
        this.toggle(11, Material.BLAZE_POWDER, "En llamas", "on_fire", attrs);
        this.toggle(12, Material.WHITE_WOOL, "Silencioso", "silent", attrs);
        if (npc.isPlayerNpc()) {
            this.toggle(13, Material.GRASS_BLOCK, "En el suelo", "on_ground", attrs);
            this.toggle(14, Material.POWDER_SNOW_BUCKET, "Temblando", "shaking", attrs);
            this.cycle(15, Material.RED_BED, "Pose", "pose", POSES, attrs);
            this.cycle(16, Material.SHIELD, "Usar objeto", "use_item", USE_ITEM, attrs);
        }
        this.backButton(18, this.parent);
    }

    private void toggle(int slot, Material icon, String label, String attr, Map<String, String> attrs) {
        boolean on = Boolean.parseBoolean(attrs.getOrDefault(attr, "false"));
        this.set(slot, Items.glow(Items.item(icon, "<yellow>" + label,
            "<gray>Actual: " + (on ? "<green>sí" : "<red>no"), "", "<yellow>Clic</yellow> <gray>para alternar"), on),
            e -> this.run("attribute", this.id, "set", attr, String.valueOf(!on)));
    }

    private void cycle(int slot, Material icon, String label, String attr, List<String> values, Map<String, String> attrs) {
        String current = attrs.getOrDefault(attr, values.get(0));
        int index = Math.max(0, values.indexOf(current));
        String next = values.get((index + 1) % values.size());
        this.set(slot, Items.item(icon, "<yellow>" + label,
            "<gray>Actual: <white>" + current, "", "<yellow>Clic</yellow> <gray>para cambiar a <white>" + next),
            e -> this.run("attribute", this.id, "set", attr, next));
    }
}
