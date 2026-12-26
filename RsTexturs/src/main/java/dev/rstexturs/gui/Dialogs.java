package dev.rstexturs.gui;

import dev.rstexturs.config.Style;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Formularios con la Dialog API de Paper para todo lo que haya que escribir. */
@SuppressWarnings("UnstableApiUsage")
public final class Dialogs {
    private static final ClickCallback.Options CALLBACK_OPTIONS = ClickCallback.Options.builder()
        .uses(1)
        .lifetime(Duration.ofMinutes(10))
        .build();
    private static Plugin plugin;

    private Dialogs() {
    }

    public static void init(Plugin owner) {
        plugin = owner;
    }

    /** Pide un texto. onCancel se llama con el botón Cancelar. */
    public static void text(Player player, String title, String body, String label, String initial, int maxLength,
                            Consumer<String> onSubmit, Runnable onCancel) {
        DialogInput input = DialogInput.text("value", Items.text("<white>" + label))
            .initial(initial == null ? "" : initial)
            .maxLength(Math.max(1, maxLength))
            .width(300)
            .build();
        show(player, title, body, List.of(input), "Guardar", (view, p) -> onSubmit.accept(clean(view.getText("value"))), onCancel);
    }

    /** Pide un número con una barra deslizante. */
    public static void number(Player player, String title, String body, String label, float min, float max, float step, float initial,
                              Consumer<Float> onSubmit, Runnable onCancel) {
        DialogInput input = DialogInput.numberRange("value", Items.text("<white>" + label), min, max)
            .step(step)
            .initial(Math.max(min, Math.min(max, initial)))
            .width(300)
            .build();
        show(player, title, body, List.of(input), "Guardar", (view, p) -> {
            Float value = view.getFloat("value");
            if (value != null) {
                onSubmit.accept(value);
            }
        }, onCancel);
    }

    /** Pregunta de sí o no para acciones que no se pueden deshacer. */
    public static void confirm(Player player, String title, String body, Runnable onYes, Runnable onNo) {
        player.closeInventory();
        ActionButton yes = button(Style.label(Style.GREEN, Style.GREEN_L, null, "Sí, confirmar"), "<gray>No se puede deshacer.", (view, p) -> onYes.run());
        ActionButton no = button(Style.label(Style.RED, Style.RED_L, null, "No, volver"), "<gray>Vuelve al menú.", (view, p) -> onNo.run());
        player.showDialog(Dialog.create(b -> b.empty()
            .base(base(title, body, List.of()))
            .type(DialogType.confirmation(yes, no))));
    }

    /** Formulario genérico con entradas propias y botones Guardar / Cancelar. */
    public static void show(Player player, String title, String body, List<? extends DialogInput> inputs, String submitLabel,
                            BiConsumer<DialogResponseView, Player> onSubmit, Runnable onCancel) {
        player.closeInventory();
        ActionButton submit = button(Style.label(Style.GREEN, Style.GREEN_L, Style.sprite("emerald"), submitLabel), "<gray>Aplicar los cambios.", onSubmit);
        ActionButton cancel = button(Style.label(Style.RED, Style.RED_L, Style.sprite("barrier"), "Cancelar"), "<gray>Vuelve al menú sin cambios.", (view, p) -> onCancel.run());
        player.showDialog(Dialog.create(b -> b.empty()
            .base(base(title, body, inputs))
            .type(DialogType.confirmation(submit, cancel))));
    }

    public static SingleOptionDialogInput.OptionEntry option(String id, String display, boolean initial) {
        return SingleOptionDialogInput.OptionEntry.create(id, Items.text(display), initial);
    }

    private static DialogBase base(String title, String body, List<? extends DialogInput> inputs) {
        List<DialogBody> bodies = new ArrayList<>();
        if (body != null && !body.isEmpty()) {
            bodies.add(DialogBody.plainMessage(Items.text(body), 300));
        }
        return DialogBase.builder(Items.text(title))
            .canCloseWithEscape(true)
            .afterAction(DialogBase.DialogAfterAction.CLOSE)
            .body(bodies)
            .inputs(inputs)
            .build();
    }

    private static ActionButton button(String label, String tooltip, BiConsumer<DialogResponseView, Player> action) {
        return ActionButton.builder(Items.text(label))
            .tooltip(Items.text(tooltip))
            .width(140)
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) {
                    // Los callbacks pueden llegar fuera del hilo principal; la lógica del plugin corre en él.
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (p.isOnline()) {
                            Style.clickSound(p);
                            action.accept(view, p);
                        }
                    });
                }
            }, CALLBACK_OPTIONS))
            .build();
    }

    private static String clean(String text) {
        return text == null ? "" : text.trim();
    }
}
