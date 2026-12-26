package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.boss.BossDefinition;
import dev.rstexturs.boss.BossManager;
import dev.rstexturs.boss.BossSpawner;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Spawners de jefes: lista, teletransporte, borrado y creación con un diálogo. */
@SuppressWarnings("UnstableApiUsage")
public final class SpawnerMenu extends Menu {
    static final String SECTION = "SPAWNERS";
    private final Menu parent;

    public SpawnerMenu(RsTextursPlugin plugin, Player viewer, Menu parent) {
        super(plugin, viewer);
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String brand() {
        return BossListMenu.BRAND;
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
        List<BossSpawner> spawners = new ArrayList<>(bosses.getSpawners());
        for (int i = 0; i < Math.min(slots.length, spawners.size()); i++) {
            BossSpawner s = spawners.get(i);
            Location l = s.location();
            this.set(slots[i], Items.glow(Items.item(Material.SPAWNER, Style.name(Style.BLUE, Style.BLUE_L, null, "Spawner", Items.esc(s.id())),
                lore(
                    Style.stat("Jefe", Style.BLUE, Items.esc(s.bossId()) + (bosses.getDefinition(s.bossId()) == null ? " <" + Style.RED + ">(no existe)" : "")),
                    Style.stat("Mundo", Style.BLUE, Items.esc(l.getWorld().getName())),
                    Style.stat("X Y Z", Style.BLUE, l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()),
                    Style.stat("Reaparece", Style.BLUE, s.respawnSeconds() + "s"),
                    Style.stat("Activación", Style.BLUE, NpcMenu.fmt(s.activationRange()) + " bloques"),
                    Style.stat("Estado", Style.BLUE, bosses.describe(s)),
                    "",
                    Style.click(Style.BLUE_D, "Click para ir"),
                    Style.click(Style.RED, "Shift + click derecho para eliminar"))), s.hasLiveBoss()), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    Dialogs.confirm(this.viewer, Style.sprite("barrier") + " " + Style.title(BossListMenu.BRAND, "ELIMINAR"),
                        Style.click(Style.RED, "¿Eliminar el spawner <" + Style.RED_L + ">" + Items.esc(s.id())
                            + "<white>? Si su jefe está vivo, también se quita."), () -> {
                            this.plugin.runSubcommand(this.viewer, "boss", "spawner", "remove", s.id());
                            this.open();
                        }, this::open);
                } else {
                    this.viewer.closeInventory();
                    this.viewer.teleport(s.location());
                }
            });
        }

        if (spawners.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, Style.name(Style.BLUE, Style.BLUE_L, null, "No hay", "SPAWNERS"),
                lore(Style.click(Style.GREEN, "Usa Crear spawner en tu posición"))));
        }

        this.backButton(45, this.parent);
        this.set(49, Items.item(Material.EMERALD, Style.label(Style.GREEN, Style.GREEN_L, Style.sprite("emerald"), "Crear spawner"),
            Style.click(Style.GREEN_L, "Se crea en tu posición actual")), e -> this.openCreateDialog("", null, 300, 48));
        this.closeButton(53);
    }

    private void openCreateDialog(String id, String boss, float respawn, float range) {
        BossManager bosses = this.plugin.getBossManager();
        if (bosses.getDefinitions().isEmpty()) {
            Messages.error(this.viewer, "Primero crea un jefe en plugins/RsTexturs/bosses/.");
            return;
        }
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        boolean first = true;
        for (BossDefinition def : bosses.getDefinitions()) {
            boolean initial = boss == null ? first : def.id().equals(boss);
            options.add(Dialogs.option(def.id(), "<white>" + Items.esc(def.id()) + " <gray>(" + (int) def.health() + "❤)", initial));
            first = false;
        }
        List<DialogInput> inputs = List.of(
            DialogInput.text("id", Items.text("<white>Id del spawner")).initial(id).maxLength(32).width(300).build(),
            DialogInput.singleOption("boss", Items.text("<white>Jefe"), options).width(300).build(),
            DialogInput.numberRange("respawn", Items.text("<white>Reaparición (segundos)"), 10, 3600).step(10F).initial(respawn).width(300).build(),
            DialogInput.numberRange("range", Items.text("<white>Rango de activación (bloques)"), 8, 128).step(4F).initial(range).width(300).build()
        );
        Dialogs.show(this.viewer, Style.sprite("emerald") + " " + Style.title(BossListMenu.BRAND, "SPAWNER"),
            Style.click(Style.BLUE, "El jefe aparece aquí cuando hay un jugador en el rango.") + "<newline>"
                + Style.click(Style.BLUE, "Al morir, vuelve tras el tiempo de reaparición."),
            inputs, "Crear", (view, p) -> {
                String newId = view.getText("id") == null ? "" : view.getText("id").trim().toLowerCase(Locale.ROOT);
                String bossId = view.getText("boss");
                Float rs = view.getFloat("respawn");
                Float rg = view.getFloat("range");
                int respawnSeconds = rs == null ? 300 : Math.round(rs);
                double activation = rg == null ? 48 : rg;
                try {
                    BossSpawner s = bosses.createSpawner(newId, bossId, p.getLocation(), respawnSeconds, activation);
                    Messages.success(p, "Spawner <white>" + Items.esc(s.id()) + "</white> creado para <white>" + Items.esc(s.bossId()) + "</white>.");
                    this.open();
                } catch (IllegalArgumentException ex) {
                    Messages.error(p, Items.esc(ex.getMessage()));
                    this.openCreateDialog(newId, bossId, respawnSeconds, (float) activation);
                }
            }, this::open);
    }

    private static List<String> lore(String... lines) {
        List<String> out = new ArrayList<>(lines.length + 2);
        out.add(Style.header(BossListMenu.BRAND, SECTION));
        out.add("");
        out.addAll(List.of(lines));
        return out;
    }
}
