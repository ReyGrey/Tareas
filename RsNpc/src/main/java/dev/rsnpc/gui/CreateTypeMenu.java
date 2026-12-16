package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Segundo paso de "Crear NPC": elegir entre NPC de jugador o de modelo. */
public final class CreateTypeMenu extends Menu {
    private final String id;
    private final MainMenu parent;

    public CreateTypeMenu(RsNpcPlugin plugin, Player viewer, String id, MainMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 3;
    }

    @Override
    protected String title() {
        return "<dark_gray>Crear NPC » <gold>" + Items.esc(this.id);
    }

    @Override
    protected void build() {
        this.set(11, Items.head(this.viewer.getName(), "<green><bold>NPC de jugador",
            List.of("<gray>Un jugador con skin y equipo.", "<gray>La skin se cambia después.")), e -> this.create("player"));
        this.set(15, Items.item(Material.ARMOR_STAND, "<aqua><bold>NPC con modelo",
            "<gray>Usa un modelo .bbmodel de la", "<gray>carpeta models."), e -> new ModelMenu(this.plugin, this.viewer, ModelMenu.Mode.PICK, model -> this.create("model", model), this).open());
        this.backButton(18, this.parent);
    }

    private void create(String... type) {
        String[] args = new String[type.length + 2];
        args[0] = "create";
        args[1] = this.id;
        System.arraycopy(type, 0, args, 2, type.length);
        this.plugin.runSubcommand(this.viewer, args);
        if (this.plugin.getNpcManager().getNpc(this.id) != null) {
            new NpcMenu(this.plugin, this.viewer, this.id, this.parent).open();
        } else {
            this.parent.open();
        }
    }
}
