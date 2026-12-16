package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.config.Messages;
import dev.rsnpc.npc.NpcInstance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Lista de NPCs con paginación, y accesos a crear NPC, modelos y recargar. */
public final class MainMenu extends Menu {
    static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9_\\-]{1,32}");
    private static final int PER_PAGE = 45;
    private int page;

    public MainMenu(RsNpcPlugin plugin, Player viewer) {
        this(plugin, viewer, 0);
    }

    public MainMenu(RsNpcPlugin plugin, Player viewer, int page) {
        super(plugin, viewer);
        this.page = page;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String title() {
        return "<gradient:#FFAA00:#FF5555><bold>RsNpc</bold></gradient> <dark_gray>» NPCs";
    }

    @Override
    protected void build() {
        List<NpcInstance> npcs = new ArrayList<>(this.plugin.getNpcManager().getNpcs());
        npcs.sort(Comparator.comparing(n -> n.getId().toLowerCase(Locale.ROOT)));
        int pages = Math.max(1, (npcs.size() + PER_PAGE - 1) / PER_PAGE);
        this.page = Math.max(0, Math.min(this.page, pages - 1));

        int start = this.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < npcs.size(); i++) {
            NpcInstance npc = npcs.get(start + i);
            this.set(i, icon(npc), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    new ConfirmMenu(this.plugin, this.viewer, "Eliminar " + npc.getId(), () -> {
                        this.plugin.runSubcommand(this.viewer, "remove", npc.getId());
                        this.open();
                    }, this).open();
                } else {
                    new NpcMenu(this.plugin, this.viewer, npc.getId(), this).open();
                }
            });
        }

        if (npcs.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, "<gray>Todavía no hay NPCs", "<dark_gray>Usa el botón de crear NPC."));
        }

        this.fillRow(5);
        if (this.page > 0) {
            this.set(45, Items.item(Material.ARROW, "<yellow>Página anterior"), e -> {
                this.page--;
                this.refresh();
            });
        }
        this.set(47, Items.item(Material.EMERALD, "<green><bold>Crear NPC", "<gray>Se crea en tu posición actual."), e -> this.startCreate());
        this.set(48, Items.item(Material.ARMOR_STAND, "<aqua>Modelos",
                "<gray>Ver los modelos .bbmodel y bakear sus texturas."),
            e -> new ModelMenu(this.plugin, this.viewer, ModelMenu.Mode.BAKE, null, this).open());
        this.set(49, Items.item(Material.BOOK, "<gold>Página " + (this.page + 1) + "/" + pages,
            "<gray>NPCs: <white>" + npcs.size(),
            "",
            "<yellow>Clic</yellow> <gray>en un NPC: editar",
            "<yellow>Shift + clic derecho</yellow> <gray>: eliminar"));
        this.set(50, Items.item(Material.CLOCK, "<yellow>Recargar plugin", "<gray>Igual que /rsnpc reload."), e -> this.run("reload"));
        this.closeButton(51);
        if (this.page < pages - 1) {
            this.set(53, Items.item(Material.ARROW, "<yellow>Página siguiente"), e -> {
                this.page++;
                this.refresh();
            });
        }
    }

    private ItemStack icon(NpcInstance npc) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Tipo: <white>" + (npc.isPlayerNpc() ? "jugador" : "modelo " + Items.esc(npc.getModelName())));
        String display = npc.getDisplayName();
        lore.add("<gray>Nombre: <white>" + (display == null || display.equals("@none") ? "<dark_gray>sin nombre" : Items.esc(display)));
        Location loc = npc.getLocation();
        if (loc.getWorld() != null) {
            lore.add(String.format(Locale.ROOT, "<gray>Posición: <white>%s %.1f %.1f %.1f", Items.esc(loc.getWorld().getName()), loc.getX(), loc.getY(), loc.getZ()));
            if (loc.getWorld().equals(this.viewer.getWorld())) {
                lore.add(String.format(Locale.ROOT, "<gray>Distancia: <white>%.0f bloques", loc.distance(this.viewer.getLocation())));
            }
        } else {
            lore.add("<red>Mundo no cargado");
        }
        lore.add("");
        lore.add("<yellow>Clic</yellow> <gray>para editar");
        String name = "<gold>" + Items.esc(npc.getId());
        return npc.isPlayerNpc() ? Items.head(npc.getSkinName(), name, lore) : Items.item(Material.ARMOR_STAND, name, lore);
    }

    private void startCreate() {
        this.plugin.getChatPrompt().ask(this.viewer, "<yellow>Escribe el id del nuevo NPC</yellow> <gray>(letras, números, - y _).", id -> {
            if (!ID_PATTERN.matcher(id).matches()) {
                Messages.send(this.viewer, "<red>Id no válido. Usa solo letras, números, - y _ (máx. 32).</red>");
                this.open();
            } else if (this.plugin.getNpcManager().getNpc(id) != null) {
                Messages.send(this.viewer, "<red>Ya existe un NPC con ese id.</red>");
                this.open();
            } else {
                new CreateTypeMenu(this.plugin, this.viewer, id, this).open();
            }
        }, this::open);
    }
}
