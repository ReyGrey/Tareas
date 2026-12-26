package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * "Todas las animaciones": primero la lista de modelos y, al elegir uno, sus animaciones.
 * Al hacer clic en una animación se reproduce una vez en todos los NPC que usan ese modelo.
 */
public final class AnimationBrowserMenu extends Menu {
    static final String SECTION = "ANIMACIONES";
    private final Menu parent;
    private final String model;
    private int page;

    public AnimationBrowserMenu(RsTextursPlugin plugin, Player viewer, Menu parent) {
        this(plugin, viewer, parent, null);
    }

    private AnimationBrowserMenu(RsTextursPlugin plugin, Player viewer, Menu parent, String model) {
        super(plugin, viewer);
        this.parent = parent;
        this.model = model;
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
        this.frame();
        List<String> entries = this.model == null ? this.modelNames() : this.animationNames();
        int[] slots = this.innerSlots();
        int pages = Math.max(1, (entries.size() + slots.length - 1) / slots.length);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        int start = this.page * slots.length;
        for (int i = 0; i < slots.length && start + i < entries.size(); i++) {
            String entry = entries.get(start + i);
            if (this.model == null) {
                this.modelEntry(slots[i], entry);
            } else {
                this.animationEntry(slots[i], entry);
            }
        }

        if (entries.isEmpty()) {
            this.set(22, Items.item(Material.PAPER,
                Style.name(Style.RED, Style.RED_L, null, this.model == null ? "No hay modelos con" : "Este modelo no tiene", "ANIMACIONES"),
                Items.lore(SECTION)));
        }

        this.backButton(45, this.model == null ? this.parent : new AnimationBrowserMenu(this.plugin, this.viewer, this.parent));
        if (this.page > 0) {
            this.set(48, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página anterior")), e -> {
                this.page--;
                this.refresh();
            });
        }
        if (this.model != null) {
            this.set(49, Items.item(Material.ARMOR_STAND, Style.name(Style.RED, Style.RED_L, Style.sprite("armor_stand"), "Modelo", Items.esc(this.model)),
                Items.lore(SECTION, Style.stat("NPC que lo usan", Style.RED, this.npcsUsing(this.model).size()))));
        }
        if (this.page < pages - 1) {
            this.set(50, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página siguiente")), e -> {
                this.page++;
                this.refresh();
            });
        }
        this.closeButton(53);
    }

    private void modelEntry(int slot, String name) {
        BakedModel baked = this.plugin.getModelRegistry().getLoadedModel(name);
        int animations = baked == null ? 0 : baked.getAnimations().size();
        this.set(slot, Items.item(Material.JUKEBOX, Style.name(Style.RED, Style.RED_L, null, "Modelo", Items.esc(name)),
            Items.lore(SECTION,
                Style.stat("Animaciones", Style.RED, animations),
                Style.stat("NPC que lo usan", Style.RED, this.npcsUsing(name).size()),
                Style.click(Style.RED, "Click para ver sus animaciones"))),
            e -> new AnimationBrowserMenu(this.plugin, this.viewer, this.parent, name).open());
    }

    private void animationEntry(int slot, String animation) {
        List<NpcInstance> users = this.npcsUsing(this.model);
        this.set(slot, Items.item(Material.MUSIC_DISC_CAT, Style.name(Style.RED, Style.RED_L, Style.sprite("music_disc_cat"), "Animación", Items.esc(animation)),
            Items.lore(SECTION,
                Style.stat("Modelo", Style.RED, Items.esc(this.model)),
                Style.click(Style.RED, users.isEmpty() ? "Ningún NPC usa este modelo" : "Click para reproducirla en " + users.size() + " NPC"))),
            e -> {
                int played = 0;
                for (NpcInstance npc : users) {
                    if (npc.playActionAnimation(animation)) {
                        played++;
                    }
                }
                if (played == 0) {
                    Messages.error(this.viewer, "Ningún NPC con este modelo pudo reproducirla.");
                } else {
                    Messages.success(this.viewer, "Reproduciendo <white>" + Items.esc(animation) + "</white> en " + played + " NPC.");
                }
            });
    }

    private List<String> modelNames() {
        List<String> names = new ArrayList<>();
        for (String name : this.plugin.getModelRegistry().listModelFiles()) {
            BakedModel baked = this.plugin.getModelRegistry().getLoadedModel(name);
            if (baked != null && !baked.getAnimations().isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    private List<String> animationNames() {
        BakedModel baked = this.plugin.getModelRegistry().getLoadedModel(this.model);
        if (baked == null) {
            return List.of();
        }
        return baked.getAnimations().keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private List<NpcInstance> npcsUsing(String modelName) {
        List<NpcInstance> users = new ArrayList<>();
        for (NpcInstance npc : this.plugin.getNpcManager().getNpcs()) {
            if (!npc.isPlayerNpc() && npc.getModelName() != null
                && npc.getModelName().toLowerCase(Locale.ROOT).equals(modelName.toLowerCase(Locale.ROOT))) {
                users.add(npc);
            }
        }
        return users;
    }
}
