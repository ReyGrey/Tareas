package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.config.Style;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Menú principal. Distribución, textos y sonidos de rs_npc_edit.yml. */
public final class HomeMenu extends Menu {
    static final String SECTION = "EDIT";

    public HomeMenu(RsTextursPlugin plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected String section() {
        return SECTION;
    }

    @Override
    protected void build() {
        this.decor(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 17, 18, 26, 27, 35, 36, 39, 41, 43, 44);

        int npcCount = this.plugin.getNpcManager().getNpcs().size();
        this.set(20, Items.item(Material.ARMOR_STAND,
            Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("armor_stand"), "Todos los", "NPC"),
            Items.lore(SECTION,
                Style.stat("NPC registrados", Style.ORANGE, npcCount),
                Style.click(Style.ORANGE, "Click para ver y editar"))),
            e -> new NpcListMenu(this.plugin, this.viewer, this).open());

        int models = 0;
        int animations = 0;
        for (String name : this.plugin.getModelRegistry().getLoadedModelNames()) {
            BakedModel model = this.plugin.getModelRegistry().getLoadedModel(name);
            if (model != null) {
                models++;
                animations += model.getAnimations().size();
            }
        }
        this.set(22, Items.item(Material.JUKEBOX,
            Style.name(Style.RED, Style.RED_L, Style.sprite("music_disc_cat"), "Todas las", "ANIMACIONES"),
            Items.lore(SECTION,
                "<white>  Modelos <" + Style.RED + ">" + models + "<white>  Animaciones <" + Style.RED + ">" + animations + " ",
                Style.click(Style.RED, "Click para explorar"))),
            e -> new AnimationBrowserMenu(this.plugin, this.viewer, this).open());

        this.set(24, Items.item(Material.EMERALD,
            Style.label(Style.GREEN, Style.GREEN_L, Style.sprite("emerald"), "Crear NPC"),
            Style.click(Style.GREEN_L, "Click para crear un NPC")),
            e -> CreateDialog.open(this.plugin, this.viewer, this));

        int bosses = this.plugin.getBossManager().getDefinitions().size();
        long alive = this.plugin.getBossManager().getInstances().stream().filter(b -> b.isActive()).count();
        this.set(31, Items.item(Material.WITHER_SKELETON_SKULL,
            Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("nether_star"), "Todos los", "JEFES"),
            Items.lore(SECTION,
                "<white>  Jefes <" + Style.PURPLE + ">" + bosses + "<white>  Vivos <" + Style.PURPLE + ">" + alive + " ",
                Style.click(Style.PURPLE, "Click para ver, invocar y crear spawners"))),
            e -> new BossListMenu(this.plugin, this.viewer, this).open());

        this.set(37, Items.item(Material.ANVIL,
            Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("blaze_powder"), "Bake de modelos"),
            Style.click(Style.GOLD_L, "Click para hacer bake de todos")), e -> {
            this.plugin.runSubcommand(this.viewer, "bake", "all");
            this.viewer.closeInventory();
        });

        this.set(38, Items.item(Material.COMPARATOR,
            Style.label(Style.BLUE, Style.BLUE_L, Style.sprite("redstone"), "Recargar plugin"),
            Style.click(Style.BLUE_D, "/rstexturs reload")), e -> {
            this.plugin.runSubcommand(this.viewer, "reload");
            this.viewer.closeInventory();
        });

        this.closeButton(40);

        this.set(42, Items.head(this.viewer.getName(),
            Style.grad(Style.BLUE, Style.BLUE_L, " Tu información "),
            List.of(
                Style.click(Style.BLUE_D, "Jugador <" + Style.BLUE_D + ">" + Items.esc(this.viewer.getName())),
                Style.click(Style.BLUE_D, "Ping <" + Style.BLUE_D + ">" + this.viewer.getPing() + "ms"))),
            e -> { });
    }
}
