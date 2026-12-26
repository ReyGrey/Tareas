package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.bukkit.entity.Player;

/** Formulario "Crear NPC": id, tipo (jugador o un modelo) y nombre visible opcional. */
@SuppressWarnings("UnstableApiUsage")
final class CreateDialog {
    static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9_\\-]{1,32}");
    private static final String PLAYER = "player";
    private static final String MODEL_PREFIX = "model:";

    private CreateDialog() {
    }

    static void open(RsTextursPlugin plugin, Player viewer, Menu parent) {
        open(plugin, viewer, parent, "", PLAYER, "");
    }

    private static void open(RsTextursPlugin plugin, Player viewer, Menu parent, String id, String type, String displayName) {
        List<SingleOptionDialogInput.OptionEntry> types = new ArrayList<>();
        types.add(Dialogs.option(PLAYER, "<white>Jugador <gray>(skin y equipo)", type.equals(PLAYER)));
        for (String model : plugin.getModelRegistry().listModelFiles()) {
            String optionId = MODEL_PREFIX + model;
            types.add(Dialogs.option(optionId, "<white>Modelo <" + Style.ORANGE + ">" + Items.esc(model), type.equals(optionId)));
        }

        List<DialogInput> inputs = List.of(
            DialogInput.text("id", Items.text("<white>Id del NPC")).initial(id).maxLength(32).width(300).build(),
            DialogInput.singleOption("type", Items.text("<white>Tipo"), types).width(300).build(),
            DialogInput.text("name", Items.text("<white>Nombre visible <gray>(opcional)")).initial(displayName).maxLength(64).width(300).build()
        );

        Dialogs.show(viewer,
            Style.sprite("emerald") + " " + Style.title("CREAR"),
            Style.click(Style.GREEN, "El NPC aparece en tu posición actual.") + "<newline>"
                + Style.click(Style.GREEN, "Id: letras, números, - y _ (máx. 32)."),
            inputs, "Crear NPC", (view, p) -> {
                String newId = clean(view.getText("id"));
                String newType = clean(view.getText("type"));
                String name = clean(view.getText("name"));
                if (!ID_PATTERN.matcher(newId).matches()) {
                    Messages.error(p, "Id no válido. Usa solo letras, números, - y _ (máx. 32).");
                    open(plugin, p, parent, newId, newType, name);
                    return;
                }
                if (plugin.getNpcManager().getNpc(newId) != null) {
                    Messages.error(p, "Ya existe un NPC con ese id.");
                    open(plugin, p, parent, newId, newType, name);
                    return;
                }

                List<String> args = new ArrayList<>(List.of("create", newId));
                if (newType.startsWith(MODEL_PREFIX)) {
                    args.add("model");
                    args.add(newType.substring(MODEL_PREFIX.length()));
                } else {
                    args.add("player");
                }
                plugin.runSubcommand(p, args.toArray(String[]::new));

                if (plugin.getNpcManager().getNpc(newId) == null) {
                    parent.open();
                    return;
                }
                if (!name.isEmpty()) {
                    plugin.runSubcommand(p, "displayname", newId, name);
                }
                new NpcMenu(plugin, p, newId, new NpcListMenu(plugin, p, new HomeMenu(plugin, p))).open();
            }, parent::open);
    }

    private static String clean(String text) {
        return text == null ? "" : text.trim();
    }
}
