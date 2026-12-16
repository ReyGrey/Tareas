package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.config.Messages;
import dev.rsnpc.npc.NpcInstance;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Animaciones de un NPC con modelo: elegir la de reposo o reproducir una vez. */
public final class AnimationMenu extends Menu {
    private final String id;
    private final NpcMenu parent;

    public AnimationMenu(RsNpcPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String title() {
        return "<dark_gray>Animaciones » <gold>" + Items.esc(this.id);
    }

    @Override
    protected void build() {
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }

        List<String> names = npc.getAnimationNames();
        String idle = npc.getIdleAnimationName();
        for (int i = 0; i < Math.min(45, names.size()); i++) {
            String name = names.get(i);
            boolean isIdle = name.equalsIgnoreCase(idle);
            this.set(i, Items.glow(Items.item(isIdle ? Material.LIME_DYE : Material.GRAY_DYE, "<aqua>" + Items.esc(name),
                isIdle ? "<green>Animación de reposo actual" : "<gray>",
                "",
                "<yellow>Clic</yellow> <gray>usar como animación de reposo",
                "<yellow>Clic derecho</yellow> <gray>reproducir una vez"), isIdle), e -> {
                NpcInstance current = this.plugin.getNpcManager().getNpc(this.id);
                if (current == null) {
                    return;
                }
                if (e.isRightClick()) {
                    current.playActionAnimation(name);
                    Messages.send(this.viewer, "<green>Reproduciendo " + Items.esc(name) + ".</green>");
                } else {
                    current.stopAnimation();
                    current.setIdleAnimationName(name);
                    this.plugin.getNpcManager().saveChanges();
                    Messages.send(this.viewer, "<green>Animación de reposo: " + Items.esc(name) + ".</green>");
                }
                this.refresh();
            });
        }

        if (names.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, "<gray>Este modelo no tiene animaciones"));
        }

        this.fillRow(5);
        this.backButton(45, this.parent);
        this.set(49, Items.item(Material.BARRIER, "<red>Sin animación de reposo", "<gray>Deja el NPC quieto en su pose base."), e -> {
            NpcInstance current = this.plugin.getNpcManager().getNpc(this.id);
            if (current != null) {
                current.setIdleAnimationName(null);
                current.stopAnimation();
                this.plugin.getNpcManager().saveChanges();
            }
            this.refresh();
        });
    }
}
