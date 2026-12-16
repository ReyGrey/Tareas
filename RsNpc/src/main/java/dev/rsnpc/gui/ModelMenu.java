package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.bake.BakedModel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Lista de modelos: para elegir uno (crear o cambiar modelo) o para bakear texturas. */
public final class ModelMenu extends Menu {
    public enum Mode { PICK, BAKE }

    private static final int PER_PAGE = 45;
    private final Mode mode;
    private final Consumer<String> onPick;
    private final Menu parent;
    private int page;

    public ModelMenu(RsNpcPlugin plugin, Player viewer, Mode mode, Consumer<String> onPick, Menu parent) {
        super(plugin, viewer);
        this.mode = mode;
        this.onPick = onPick;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String title() {
        return this.mode == Mode.PICK ? "<dark_gray>Elige un modelo" : "<dark_gray>Modelos";
    }

    @Override
    protected void build() {
        List<String> models = this.plugin.getModelRegistry().listModelFiles();
        int pages = Math.max(1, (models.size() + PER_PAGE - 1) / PER_PAGE);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        int start = this.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < models.size(); i++) {
            String name = models.get(start + i);
            BakedModel loaded = this.plugin.getModelRegistry().getLoadedModel(name);
            List<String> lore = new ArrayList<>();
            if (loaded == null) {
                lore.add("<red>No cargado (revisa la consola)");
            } else {
                lore.add(loaded.isFullyBaked() ? "<green>Texturas listas" : "<yellow>Faltan texturas por bakear");
            }
            lore.add("");
            lore.add(this.mode == Mode.PICK ? "<yellow>Clic</yellow> <gray>para elegirlo" : "<yellow>Clic</yellow> <gray>para bakear este modelo");
            Material icon = loaded == null ? Material.RED_DYE : loaded.isFullyBaked() ? Material.ARMOR_STAND : Material.YELLOW_DYE;
            this.set(i, Items.item(icon, "<aqua>" + Items.esc(name), lore), e -> {
                if (this.mode == Mode.PICK) {
                    this.onPick.accept(name);
                } else {
                    this.run("bake", name);
                }
            });
        }

        if (models.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, "<gray>No hay modelos",
                "<dark_gray>Pon archivos .bbmodel en", "<dark_gray>plugins/RsNpc/models/"));
        }

        this.fillRow(5);
        this.backButton(45, this.parent);
        if (this.page > 0) {
            this.set(48, Items.item(Material.ARROW, "<yellow>Página anterior"), e -> {
                this.page--;
                this.refresh();
            });
        }
        if (this.mode == Mode.BAKE) {
            this.set(49, Items.item(Material.BLAZE_POWDER, "<gold><bold>Bakear todos",
                "<gray>Sube a MineSkin solo las texturas", "<gray>que falten. Puede tardar."), e -> this.run("bake", "all"));
        }
        if (this.page < pages - 1) {
            this.set(50, Items.item(Material.ARROW, "<yellow>Página siguiente"), e -> {
                this.page++;
                this.refresh();
            });
        }
        this.closeButton(53);
    }
}
