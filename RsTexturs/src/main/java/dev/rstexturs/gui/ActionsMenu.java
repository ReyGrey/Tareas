package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Acciones que ejecuta el NPC al hacer clic sobre él. */
@SuppressWarnings("UnstableApiUsage")
public final class ActionsMenu extends Menu {
    static final String SECTION = "ACCIONES";
    private static final String[][] CLICKS = {
        {"any", "Cualquier click"},
        {"right", "Click derecho"},
        {"left", "Click izquierdo"},
    };
    private static final String[][] TYPES = {
        {"message", "Mensaje al jugador"},
        {"actionbar", "Mensaje en la actionbar"},
        {"player_command", "Comando como jugador"},
        {"console_command", "Comando de consola"},
        {"send_to_server", "Enviar a otro servidor"},
        {"sound_action", "Reproducir sonido"},
        {"play_animation", "Reproducir animación"},
    };
    private final String id;
    private final NpcMenu parent;

    public ActionsMenu(RsTextursPlugin plugin, Player viewer, String id, NpcMenu parent) {
        super(plugin, viewer);
        this.id = id;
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
        NpcInstance npc = this.plugin.getNpcManager().getNpc(this.id);
        if (npc == null) {
            this.parent.open();
            return;
        }

        this.frame();
        int[] slots = this.innerSlots();
        List<String> actions = npc.getActions();
        for (int i = 0; i < Math.min(slots.length, actions.size()); i++) {
            String number = String.valueOf(i + 1);
            this.set(slots[i], Items.item(Material.PAPER, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("paper"), "Acción", "#" + number),
                Items.lore(SECTION,
                    "<white>  " + Items.esc(actions.get(i)) + " ",
                    "",
                    Style.click(Style.PURPLE, "Click para subir"),
                    Style.click(Style.PURPLE, "Shift + click para bajar"),
                    Style.click(Style.RED, "Click derecho para eliminar"))), e -> {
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
            this.set(22, Items.item(Material.PAPER, Style.name(Style.PURPLE, Style.PURPLE_L, null, "Este NPC no tiene", "ACCIONES"),
                Items.lore(SECTION, Style.click(Style.GREEN, "Usa Añadir acción para crear una"))));
        }

        this.backButton(45, this.parent);
        this.set(48, Items.item(Material.EMERALD, Style.label(Style.GREEN, Style.GREEN_L, Style.sprite("emerald"), "Añadir acción"),
            Style.click(Style.GREEN_L, "Click para abrir el formulario")), e -> this.openAddDialog());
        this.set(50, Items.item(Material.LAVA_BUCKET, Style.label(Style.RED, Style.RED_L, Style.sprite("lava_bucket"), "Borrar todas"),
            Style.click(Style.RED_L, "Pide confirmación")), e -> {
            if (actions.isEmpty()) {
                return;
            }
            Dialogs.confirm(this.viewer, Style.sprite("barrier") + " " + Style.title("ACCIONES"),
                Style.click(Style.RED, "¿Borrar las " + actions.size() + " acciones de <" + Style.RED_L + ">" + Items.esc(this.id) + "<white>?"), () -> {
                    this.plugin.runSubcommand(this.viewer, "action", this.id, "any", "clear");
                    this.open();
                }, this::open);
        });
        this.closeButton(53);
    }

    private void openAddDialog() {
        List<io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry> clicks = new ArrayList<>();
        for (int i = 0; i < CLICKS.length; i++) {
            clicks.add(Dialogs.option(CLICKS[i][0], "<white>" + CLICKS[i][1], i == 0));
        }
        List<io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry> types = new ArrayList<>();
        for (int i = 0; i < TYPES.length; i++) {
            types.add(Dialogs.option(TYPES[i][0], "<white>" + TYPES[i][1], i == 0));
        }

        List<DialogInput> inputs = List.of(
            DialogInput.singleOption("click", Items.text("<white>Al hacer"), clicks).width(300).build(),
            DialogInput.singleOption("type", Items.text("<white>Tipo"), types).width(300).build(),
            DialogInput.text("value", Items.text("<white>Valor")).maxLength(256).width(300).build()
        );

        Dialogs.show(this.viewer, Style.sprite("command_block_minecart") + " " + Style.title("ACCIÓN"),
            Style.click(Style.PURPLE, "Mensaje: texto con MiniMessage y %player%.") + "<newline>"
                + Style.click(Style.PURPLE, "Comando: sin la barra /, por ejemplo spawn.") + "<newline>"
                + Style.click(Style.PURPLE, "Servidor: el nombre en BungeeCord/Velocity."),
            inputs, "Añadir", (view, p) -> {
                String click = view.getText("click");
                String type = view.getText("type");
                String value = view.getText("value") == null ? "" : view.getText("value").trim();
                if (click == null || type == null || value.isEmpty()) {
                    Messages.error(p, "Completa el tipo y el valor de la acción.");
                } else {
                    List<String> args = new ArrayList<>(List.of("action", this.id, click, "add", type));
                    args.addAll(Arrays.asList(value.split("\\s+")));
                    this.plugin.runSubcommand(p, args.toArray(String[]::new));
                }
                this.open();
            }, this::open);
    }
}
