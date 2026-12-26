package dev.rstexturs.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.plugin.Plugin;

/** Bloquea mover ítems dentro de los menús y reparte los clics. */
public final class MenuListener implements Listener {
    private final Plugin plugin;

    public MenuListener(Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) {
            return;
        }

        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }

        if (!(event.getWhoClicked() instanceof Player player) || !player.hasPermission("rstexturs.admin")) {
            Bukkit.getScheduler().runTask(this.plugin, () -> event.getWhoClicked().closeInventory());
            return;
        }

        // Bukkit recomienda no abrir ni cerrar inventarios dentro del propio evento de clic.
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (player.getOpenInventory().getTopInventory().getHolder() == menu) {
                menu.handle(event);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }
}
