package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.config.Messages;
import dev.rsnpc.npc.NpcInstance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Acciones que ejecuta el NPC al hacer clic sobre él. */
public final class ActionsMenu extends Menu {
    private static final List<String> CLICKS = List.of("any", "left", "right");
    private final String id;
    private final NpcMenu parent;

    public ActionsMenu(RsNpcPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected String title() {
        return "<dark_gray>Acciones » <gold>" + Items.esc(this.id);
    }

    @Override
    protected void build() {
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }

        List<String> actions = npc.getActions();
        for (int i = 0; i < Math.min(45, actions.size()); i++) {
            String number = String.valueOf(i + 1);
            this.set(i, Items.item(Material.PAPER, "<yellow>#" + number,
                "<white>" + Items.esc(actions.get(i)),
                "",
                "<yellow>Clic</yellow> <gray>subir",
                "<yellow>Shift + clic</yellow> <gray>bajar",
                "<yellow>Clic derecho</yellow> <gray>eliminar"), e -> {
                if (e.isRightClick()) {
                    this.run("action", this.id, "any", "remove", number);
                } else if (e.isShiftClick()) {
                    this.run("action", this.id, "any", "move_down", number);
                } else {
                    this.run("action", this.id, "any", "move_up", number);
                }
            });
        }

        if (actions.isEmpty()) {
            this.set(22, Items.item(Material.PAPER, "<gray>Este NPC no tiene acciones"));
        }

        this.fillRow(5);
        this.backButton(45, this.parent);
        this.set(48, Items.item(Material.EMERALD, "<green><bold>Añadir acción",
            "<gray>Escribe en el chat:",
            "<white>[clic] [tipo] [valor]",
            "",
            "<gray>Clic: <white>any, left, right",
            "<gray>Tipos: <white>message, actionbar,",
            "<white>player_command, console_command,",
            "<white>send_to_server, sound_action,",
            "<white>play_animation",
            "",
            "<gray>Ejemplo: <white>right message ¡Hola %player%!"), e -> this.askNewAction());
        this.set(50, Items.item(Material.LAVA_BUCKET, "<red>Borrar todas", "<gray>Pide confirmación."), e -> {
            if (!npc.getActions().isEmpty()) {
                new ConfirmMenu(this.plugin, this.viewer, "Borrar todas las acciones", () -> {
                    this.plugin.runSubcommand(this.viewer, "action", this.id, "any", "clear");
                    this.open();
                }, this).open();
            }
        });
    }

    private void askNewAction() {
        this.plugin.getChatPrompt().ask(this.viewer,
            "<yellow>Escribe la acción:</yellow> <white>[clic] [tipo] [valor]</white> <gray>(ej.: right message Hola)", text -> {
                String[] parts = text.trim().split("\\s+");
                if (parts.length < 3 || !CLICKS.contains(parts[0].toLowerCase(Locale.ROOT))) {
                    Messages.send(this.viewer, "<red>Formato: [clic] [tipo] [valor]. El clic es any, left o right.</red>");
                } else {
                    List<String> args = new ArrayList<>(List.of("action", this.id, parts[0], "add"));
                    args.addAll(Arrays.asList(parts).subList(1, parts.length));
                    this.plugin.runSubcommand(this.viewer, args.toArray(String[]::new));
                }
                this.open();
            }, this::open);
    }
}
