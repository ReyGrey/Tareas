package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Pide confirmación antes de una acción que no se puede deshacer. */
public final class ConfirmMenu extends Menu {
    private final String question;
    private final Runnable onConfirm;
    private final Menu parent;

    public ConfirmMenu(RsNpcPlugin plugin, Player viewer, String question, Runnable onConfirm, Menu parent) {
        super(plugin, viewer);
        this.question = question;
        this.onConfirm = onConfirm;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected String title() {
        return "<dark_red>¿" + Items.esc(this.question) + "?";
    }

    @Override
    protected void build() {
        this.set(11, Items.item(Material.LIME_CONCRETE, "<green><bold>Sí, confirmar", "<gray>No se puede deshacer."), e -> this.onConfirm.run());
        this.set(15, Items.item(Material.RED_CONCRETE, "<red><bold>No, volver"), e -> this.parent.open());
    }
}
