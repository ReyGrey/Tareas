package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Animaciones de un NPC con modelo: elegir la de reposo o reproducir una vez. */
public final class AnimationMenu extends Menu {
    static final String SECTION = "ANIMACIONES";
    private final String id;
    private final NpcMenu parent;

    public AnimationMenu(RsTextursPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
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
        int[] slots = this.innerSlots();
        List<String> names = npc.getAnimationNames();
        String idle = npc.getIdleAnimationName();
        for (int i = 0; i < Math.min(slots.length, names.size()); i++) {
            String name = names.get(i);
            boolean isIdle = name.equalsIgnoreCase(idle);
            this.set(slots[i], Items.glow(Items.item(isIdle ? Material.MUSIC_DISC_CAT : Material.MUSIC_DISC_13,
                Style.name(Style.RED, Style.RED_L, Style.sprite(isIdle ? "music_disc_cat" : "music_disc_13"), "Animación", Items.esc(name)),
                Items.lore(SECTION,
                    Style.stat("Reposo", Style.RED, isIdle ? "<" + Style.GREEN + ">actual" : "no"),
                    Style.click(Style.RED, "Click para usarla en reposo"),
                    Style.click(Style.RED, "Click derecho para reproducirla"))), isIdle), e -> {
                NpcInstance current = this.plugin.getNpcManager().getNpc(this.id);
                if (current == null) {
                    return;
                }
                if (e.isRightClick()) {
                    current.playActionAnimation(name);
                    Messages.success(this.viewer, "Reproduciendo <white>" + Items.esc(name) + "</white>.");
                } else {
                    current.stopAnimation();
                    current.setIdleAnimationName(name);
                    this.plugin.getNpcManager().saveChanges();
                    Messages.success(this.viewer, "Animación de reposo: <white>" + Items.esc(name) + "</white>.");
                }
                this.refresh();
            });
        }

        if (names.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, Style.name(Style.RED, Style.RED_L, null, "Este modelo no tiene", "ANIMACIONES"),
                Items.lore(SECTION)));
        }

        this.backButton(45, this.parent);
        this.set(49, Items.item(Material.BARRIER, Style.name(Style.RED, Style.RED_L, Style.sprite("barrier"), "Sin animación de", "REPOSO"),
            Items.lore(SECTION, Style.click(Style.RED, "Deja el NPC quieto en su pose base"))), e -> {
            NpcInstance current = this.plugin.getNpcManager().getNpc(this.id);
            if (current != null) {
                current.setIdleAnimationName(null);
                current.stopAnimation();
                this.plugin.getNpcManager().saveChanges();
            }
            this.refresh();
        });
        this.closeButton(53);
    }
}
