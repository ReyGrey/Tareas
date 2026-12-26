package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Style;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Menú de cofre con el estilo de RS NPC EDIT. Cada ranura puede tener un manejador de clic. */
public abstract class Menu implements InventoryHolder {
    protected final RsTextursPlugin plugin;
    protected final Player viewer;
    private final Map<Integer, Consumer<InventoryClickEvent>> handlers = new HashMap<>();
    private Inventory inventory;

    protected Menu(RsTextursPlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    protected abstract int rows();

    /** Sección que aparece en el título y en el lore: "RS NPC <sección>". */
    protected abstract String section();

    protected abstract void build();

    /** Marca del título y la decoración: "RS NPC" en los menús de NPC, "RS BOSS" en los de jefes. */
    protected String brand() {
        return "RS NPC";
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public void open() {
        this.handlers.clear();
        this.inventory = Bukkit.createInventory(this, this.rows() * 9, Items.text(Style.title(this.brand(), this.section())));
        this.build();
        this.viewer.openInventory(this.inventory);
        Style.openSound(this.viewer);
    }

    /** Redibuja el menú sin cerrarlo si sigue abierto; si no, lo vuelve a abrir. */
    public void refresh() {
        if (this.inventory != null && this.viewer.getOpenInventory().getTopInventory() == this.inventory) {
            this.handlers.clear();
            this.inventory.clear();
            this.build();
        } else {
            this.open();
        }
    }

    protected void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
        this.inventory.setItem(slot, item);
        if (handler != null) {
            this.handlers.put(slot, handler);
        } else {
            this.handlers.remove(slot);
        }
    }

    protected void set(int slot, ItemStack item) {
        this.set(slot, item, null);
    }

    protected void decor(int... slots) {
        ItemStack decor = Items.decor(this.brand(), this.section());
        for (int slot : slots) {
            this.set(slot, decor);
        }
    }

    /** Marco completo: primera y última fila, y los laterales. */
    protected void frame() {
        int size = this.rows() * 9;
        ItemStack decor = Items.decor(this.brand(), this.section());
        for (int i = 0; i < size; i++) {
            int col = i % 9;
            if (i < 9 || i >= size - 9 || col == 0 || col == 8) {
                this.set(i, decor);
            }
        }
    }

    /** Ranuras interiores de un menú con marco, de izquierda a derecha y de arriba abajo. */
    protected int[] innerSlots() {
        int rows = this.rows() - 2;
        int[] slots = new int[rows * 7];
        int n = 0;
        for (int r = 1; r <= rows; r++) {
            for (int c = 1; c <= 7; c++) {
                slots[n++] = r * 9 + c;
            }
        }
        return slots;
    }

    protected void backButton(int slot, Menu target) {
        this.set(slot, Items.item(Material.ARROW, Style.name(Style.GOLD, Style.GOLD_L, Style.sprite("arrow"), "Volver", ""),
            Style.click(Style.GOLD_L, "Click para regresar")), e -> target.open());
    }

    protected void closeButton(int slot) {
        this.set(slot, Items.item(Material.SPRUCE_DOOR, "<" + Style.RED + "> " + Style.SEP + " Cerrar Inventario " + Style.SEP_END + " "),
            e -> this.viewer.closeInventory());
    }

    /** Ejecuta un subcomando de /rstexturs como el jugador y redibuja el menú. */
    protected void run(String... args) {
        this.plugin.runSubcommand(this.viewer, args);
        this.refresh();
    }

    void handle(InventoryClickEvent event) {
        Consumer<InventoryClickEvent> handler = this.handlers.get(event.getRawSlot());
        if (handler != null) {
            Style.clickSound(this.viewer);
            handler.accept(event);
        }
    }
}
