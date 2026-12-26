package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Lista paginada de NPCs. */
public final class NpcListMenu extends Menu {
    static final String SECTION = "LISTA";
    private final Menu parent;
    private int page;

    public NpcListMenu(RsTextursPlugin plugin, Player viewer, Menu parent) {
        super(plugin, viewer);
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
        this.frame();
        int[] slots = this.innerSlots();
        List<NpcInstance> npcs = new ArrayList<>(this.plugin.getNpcManager().getNpcs());
        npcs.sort(Comparator.comparing(n -> n.getId().toLowerCase(Locale.ROOT)));
        int pages = Math.max(1, (npcs.size() + slots.length - 1) / slots.length);
        this.page = Math.max(0, Math.min(this.page, pages - 1));

        int start = this.page * slots.length;
        for (int i = 0; i < slots.length && start + i < npcs.size(); i++) {
            NpcInstance npc = npcs.get(start + i);
            this.set(slots[i], this.icon(npc), e -> {
                if (e.isShiftClick() && e.isRightClick()) {
                    Dialogs.confirm(this.viewer,
                        Style.sprite("barrier") + " " + Style.title("ELIMINAR"),
                        Style.click(Style.RED, "¿Eliminar el NPC <" + Style.RED_L + ">" + Items.esc(npc.getId()) + "<white>?"),
                        () -> {
                            this.plugin.runSubcommand(this.viewer, "remove", npc.getId());
                            this.open();
                        }, this::open);
                } else {
                    new NpcMenu(this.plugin, this.viewer, npc.getId(), this).open();
                }
            });
        }

        if (npcs.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, Style.name(Style.ORANGE, Style.ORANGE_L, null, "Todavía no hay", "NPC"),
                Items.lore(SECTION, Style.click(Style.GREEN, "Usa Crear NPC para empezar"))));
        }

        this.backButton(45, this.parent);
        if (this.page > 0) {
            this.set(48, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página anterior")), e -> {
                this.page--;
                this.refresh();
            });
        }
        this.set(49, Items.item(Material.BOOK, Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("book"), "Página", (this.page + 1) + "/" + pages),
            Items.lore(SECTION,
                Style.stat("NPC registrados", Style.ORANGE, npcs.size()),
                Style.click(Style.ORANGE, "Click en un NPC para editar"),
                Style.click(Style.RED, "Shift + click derecho para eliminar"))));
        this.set(50, Items.item(Material.EMERALD, Style.label(Style.GREEN, Style.GREEN_L, Style.sprite("emerald"), "Crear NPC"),
            Style.click(Style.GREEN_L, "Click para crear un NPC")), e -> CreateDialog.open(this.plugin, this.viewer, this));
        if (this.page < pages - 1) {
            this.set(51, Items.item(Material.ARROW, Style.label(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Página siguiente")), e -> {
                this.page++;
                this.refresh();
            });
        }
        this.closeButton(53);
    }

    private ItemStack icon(NpcInstance npc) {
        List<String> lore = new ArrayList<>();
        lore.add(Style.header(SECTION));
        lore.add("");
        lore.add(Style.stat("Tipo", Style.ORANGE, npc.isPlayerNpc() ? "jugador" : "modelo " + Items.esc(npc.getModelName())));
        String display = npc.getDisplayName();
        lore.add(Style.stat("Nombre", Style.ORANGE, display == null || display.equals("@none") ? "<dark_gray>sin nombre" : Items.esc(display)));
        Location loc = npc.getLocation();
        if (loc.getWorld() != null) {
            lore.add(Style.stat("Mundo", Style.ORANGE, Items.esc(loc.getWorld().getName())));
            lore.add(Style.stat("Posición", Style.ORANGE, String.format(Locale.ROOT, "%.1f %.1f %.1f", loc.getX(), loc.getY(), loc.getZ())));
            if (loc.getWorld().equals(this.viewer.getWorld())) {
                lore.add(Style.stat("Distancia", Style.ORANGE, String.format(Locale.ROOT, "%.0f bloques", loc.distance(this.viewer.getLocation()))));
            }
        } else {
            lore.add(Style.stat("Mundo", Style.RED, "no cargado"));
        }
        lore.add("");
        lore.add(Style.click(Style.ORANGE, "Click para editar"));
        String name = Style.name(Style.ORANGE, Style.ORANGE_L, null, "NPC", Items.esc(npc.getId()));
        return npc.isPlayerNpc() ? Items.head(npc.getSkinName(), name, lore) : Items.item(Material.ARMOR_STAND, name, lore);
    }
}
