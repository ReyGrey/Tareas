package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Menú de cofre: cada ranura puede tener un manejador de clic. */
public abstract class Menu implements InventoryHolder {
    protected final RsNpcPlugin plugin;
    protected final Player viewer;
    private final Map<Integer, Consumer<InventoryClickEvent>> handlers = new HashMap<>();
    private Inventory inventory;

    protected Menu(RsNpcPlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    protected abstract int rows();

    protected abstract String title();

    protected abstract void build();

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public void open() {
        this.handlers.clear();
        this.inventory = Bukkit.createInventory(this, this.rows() * 9, Items.text(this.title()));
        this.build();
        this.viewer.openInventory(this.inventory);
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

    protected void fillRow(int row) {
        ItemStack filler = Items.filler();
        for (int i = row * 9; i < row * 9 + 9; i++) {
            this.set(i, filler);
        }
    }

    protected void backButton(int slot, Menu target) {
        this.set(slot, Items.item(Material.ARROW, "<yellow>Volver"), e -> target.open());
    }

    protected void closeButton(int slot) {
        this.set(slot, Items.item(Material.BARRIER, "<red>Cerrar"), e -> this.viewer.closeInventory());
    }

    /** Ejecuta un subcomando de /rsnpc como el jugador y redibuja el menú. */
    protected void run(String... args) {
        this.plugin.runSubcommand(this.viewer, args);
        this.refresh();
    }

    protected Component component(String miniMessage) {
        return Items.text(miniMessage);
    }

    void handle(InventoryClickEvent event) {
        Consumer<InventoryClickEvent> handler = this.handlers.get(event.getRawSlot());
        if (handler != null) {
            handler.accept(event);
        }
    }
}
