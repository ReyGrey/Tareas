package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.boss.BossDefinition;
import dev.rstexturs.boss.BossManager;
import dev.rstexturs.config.Style;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Lista de jefes definidos en bosses/*.yml. */
public final class BossListMenu extends Menu {
    static final String BRAND = "RS BOSS";
    static final String SECTION = "LISTA";
    private final Menu parent;
    private int page;

    public BossListMenu(RsTextursPlugin plugin, Player viewer, Menu parent) {
        super(plugin, viewer);
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String brand() {
        return BRAND;
    }

    @Override
    protected String section() {
        return SECTION;
    }

    @Override
    protected void build() {
        BossManager bosses = this.plugin.getBossManager();
        this.frame();
        int[] slots = this.innerSlots();
        List<BossDefinition> defs = new ArrayList<>(bosses.getDefinitions());
        int pages = Math.max(1, (defs.size() + slots.length - 1) / slots.length);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        int start = this.page * slots.length;
        for (int i = 0; i < slots.length && start + i < defs.size(); i++) {
            BossDefinition def = defs.get(start + i);
            long alive = bosses.countAlive(def.id());
            this.set(slots[i], Items.glow(Items.item(icon(def), Style.name(Style.PURPLE, Style.PURPLE_L, null, "Jefe", Items.esc(def.id())),
                lore(
                    "<white>  " + def.displayName() + " ",
                    "",
                    Style.stat("Vida", Style.PURPLE, (int) def.health() + " ❤"),
                    Style.stat("Daño", Style.PURPLE, NpcMenu.fmt(def.damage())),
                    Style.stat("Entidad", Style.PURPLE, def.entityType().getKey().getKey()),
                    Style.stat("Modelo", Style.PURPLE, def.model() == null ? "<dark_gray>ninguno" : Items.esc(def.model())),
                    Style.stat("Fases / habilidades", Style.PURPLE, def.phases().size() + " / " + def.skillCount()),
                    Style.stat("Vivos", Style.PURPLE, alive),
                    "",
                    Style.click(Style.GREEN, "Click para invocarlo aquí"),
                    Style.click(Style.RED, "Shift + click derecho para eliminar los vivos"))), alive > 0), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    if (bosses.countAlive(def.id()) == 0) {
                        return;
                    }
                    Dialogs.confirm(this.viewer, Style.sprite("barrier") + " " + Style.title(BRAND, "ELIMINAR"),
                        Style.click(Style.RED, "¿Eliminar los " + bosses.countAlive(def.id()) + " <" + Style.RED_L + ">" + Items.esc(def.id())
                            + "<white> vivos? No sueltan botín."), () -> {
                            this.plugin.runSubcommand(this.viewer, "boss", "killall", def.id());
                            this.open();
                        }, this::open);
                } else {
                    this.plugin.runSubcommand(this.viewer, "boss", "spawn", def.id());
                    this.viewer.closeInventory();
                }
            });
        }

        if (defs.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, Style.name(Style.PURPLE, Style.PURPLE_L, null, "No hay", "JEFES"),
                lore(Style.click(Style.PURPLE, "Crea un .yml en plugins/RsTexturs/bosses/"))));
        }

        this.backButton(45, this.parent);
        if (this.page > 0) {
            this.set(46, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página anterior")), e -> {
                this.page--;
                this.refresh();
            });
        }
        this.set(47, Items.item(Material.SPAWNER, Style.name(Style.BLUE, Style.BLUE_L, null, "Los", "SPAWNERS"),
            lore(Style.stat("Spawners", Style.BLUE, bosses.getSpawners().size()), Style.click(Style.BLUE_D, "Click para gestionarlos"))),
            e -> new SpawnerMenu(this.plugin, this.viewer, this).open());

        List<String> errors = bosses.getLoadErrors();
        this.set(49, Items.item(errors.isEmpty() ? Material.BOOK : Material.WRITABLE_BOOK,
            Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("book"), "Página", (this.page + 1) + "/" + pages),
            lore(
                Style.stat("Jefes", Style.ORANGE, defs.size()),
                errors.isEmpty() ? Style.stat("Avisos", Style.GREEN, "ninguno") : Style.stat("Avisos", Style.RED, errors.size() + " (click para verlos)"))),
            e -> {
                if (!errors.isEmpty()) {
                    this.viewer.closeInventory();
                    this.plugin.runSubcommand(this.viewer, "boss", "errors");
                }
            });
        this.set(50, Items.item(Material.COMPARATOR, Style.label(Style.BLUE, Style.BLUE_L, Style.sprite("redstone"), "Recargar jefes"),
            Style.click(Style.BLUE_D, "/rst boss reload")), e -> this.run("boss", "reload"));
        this.set(51, Items.item(Material.LAVA_BUCKET, Style.label(Style.RED, Style.RED_L, Style.sprite("lava_bucket"), "Eliminar todos"),
            Style.click(Style.RED_L, "Quita todos los jefes vivos (pide confirmación)")), e ->
            Dialogs.confirm(this.viewer, Style.sprite("barrier") + " " + Style.title(BRAND, "ELIMINAR"),
                Style.click(Style.RED, "¿Eliminar todos los jefes vivos? No sueltan botín."), () -> {
                    this.plugin.runSubcommand(this.viewer, "boss", "killall");
                    this.open();
                }, this::open));
        if (this.page < pages - 1) {
            this.set(52, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página siguiente")), e -> {
                this.page++;
                this.refresh();
            });
        }
        this.closeButton(53);
    }

    static List<String> lore(String... lines) {
        List<String> out = new ArrayList<>(lines.length + 2);
        out.add(Style.header(BRAND, SECTION));
        out.add("");
        out.addAll(List.of(lines));
        return out;
    }

    private static Material icon(BossDefinition def) {
        Material egg = Material.matchMaterial(def.entityType().getKey().getKey().toUpperCase(Locale.ROOT) + "_SPAWN_EGG");
        return egg != null ? egg : Material.WITHER_SKELETON_SKULL;
    }
}
