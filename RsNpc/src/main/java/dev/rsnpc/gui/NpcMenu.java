package dev.rsnpc.gui;

import dev.rsnpc.RsNpcPlugin;
import dev.rsnpc.config.Messages;
import dev.rsnpc.npc.NpcInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Editor de un NPC. Casi todos los botones ejecutan el subcomando equivalente de /rsnpc. */
public final class NpcMenu extends Menu {
    private static final double[] TURN_RADII = {0.0, 5.0, 10.0, 20.0};
    private String id;
    private final Menu parent;

    public NpcMenu(RsNpcPlugin plugin, Player viewer, String id, Menu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected String title() {
        return "<dark_gray>NPC » <gold>" + Items.esc(this.id);
    }

    NpcInstance npc() {
        return this.plugin.getNpcManager().getNpc(this.id);
    }

    @Override
    public void open() {
        if (this.npc() == null) {
            Messages.send(this.viewer, "<red>Ese NPC ya no existe.</red>");
            this.parent.open();
            return;
        }
        super.open();
    }

    @Override
    protected void build() {
        NpcInstance npc = this.npc();
        if (npc == null) {
            this.parent.open();
            return;
        }

        for (int i = 0; i < 9; i++) {
            this.set(i, Items.filler());
        }
        this.set(4, this.infoItem(npc));

        // Posición y orientación
        this.set(10, Items.item(Material.ENDER_PEARL, "<aqua>Ir al NPC", "<gray>Te teletransporta a su posición."), e -> {
            this.viewer.closeInventory();
            this.plugin.runSubcommand(this.viewer, "teleport", this.id);
        });
        this.set(11, Items.item(Material.COMPASS, "<aqua>Traer aquí", "<gray>Mueve el NPC a tu posición", "<gray>y le pone tu misma rotación."),
            e -> this.run("move_here", this.id));
        this.set(12, Items.item(Material.TARGET, "<aqua>Centrar en el bloque", "<gray>Lo coloca en el centro del bloque."),
            e -> this.run("center", this.id));
        this.set(13, Items.item(Material.SPYGLASS, "<aqua>Mirar hacia mí", "<gray>Gira el NPC para que te mire."), e -> this.faceViewer());

        double radius = npc.getTurnToPlayerRadius();
        this.set(14, Items.glow(Items.item(Material.ENDER_EYE, "<aqua>Seguir con la mirada",
            "<gray>Actual: " + (radius <= 0 ? "<red>desactivado" : "<green>" + fmt(radius) + " bloques"),
            "",
            "<yellow>Clic</yellow> <gray>para cambiar: off → 5 → 10 → 20"), radius > 0), e -> this.cycleTurnRadius(radius));
        this.set(15, Items.glow(Items.item(Material.GLOWSTONE_DUST, "<aqua>Brillo (glow)",
            "<gray>Actual: " + (npc.isGlowing() ? "<green>activado" : "<red>desactivado"),
            "",
            "<yellow>Clic</yellow> <gray>para alternar"), npc.isGlowing()), e -> {
            NpcInstance current = this.npc();
            if (current != null) {
                current.setGlow(!current.isGlowing(), current.getGlowColorRgb());
                this.plugin.getNpcManager().saveChanges();
            }
            this.refresh();
        });

        // Apariencia y datos
        String display = npc.getDisplayName();
        this.set(19, Items.item(Material.NAME_TAG, "<yellow>Nombre visible",
            "<gray>Actual: <white>" + (display == null || display.equals("@none") ? "<dark_gray>sin nombre" : Items.esc(display)),
            "",
            "<yellow>Clic</yellow> <gray>para escribir uno nuevo",
            "<yellow>Clic derecho</yellow> <gray>para quitarlo"), e -> {
            if (e.isRightClick()) {
                this.run("displayname", this.id, "@none");
            } else {
                this.ask("<yellow>Escribe el nombre visible del NPC.</yellow>", text -> this.plugin.runSubcommand(this.viewer, "displayname", this.id, text));
            }
        });
        this.set(20, Items.item(Material.WRITABLE_BOOK, "<yellow>Cambiar id", "<gray>Id actual: <white>" + Items.esc(this.id),
            "<gray>También cambia el nombre visible."), e -> this.ask("<yellow>Escribe el nuevo id del NPC.</yellow>", this::rename));
        this.set(21, Items.item(Material.SLIME_BALL, "<yellow>Escala: <white>" + fmt(npc.getScale()),
            "<yellow>Clic</yellow> <gray>+0.1",
            "<yellow>Clic derecho</yellow> <gray>-0.1",
            "<yellow>Shift + clic</yellow> <gray>escribir un valor"), e -> {
            if (e.isShiftClick()) {
                this.ask("<yellow>Escribe la escala</yellow> <gray>(por ejemplo 1.5).", text -> this.setScale(text));
            } else {
                float next = npc.getScale() + (e.isRightClick() ? -0.1F : 0.1F);
                this.setScale(String.format(Locale.ROOT, "%.2f", Math.max(0.1F, Math.min(10.0F, next))));
                this.refresh();
            }
        });
        this.set(22, Items.item(Material.REDSTONE_TORCH, "<yellow>Atributos", "<gray>Invisible, en llamas, silencioso" + (npc.isPlayerNpc() ? ", pose..." : ".")),
            e -> new AttributesMenu(this.plugin, this.viewer, this.id, this).open());
        this.set(23, Items.item(Material.COMMAND_BLOCK, "<yellow>Acciones al hacer clic",
            "<gray>Acciones configuradas: <white>" + npc.getActions().size()),
            e -> new ActionsMenu(this.plugin, this.viewer, this.id, this).open());
        if (npc.isPlayerNpc()) {
            this.set(24, Items.head(npc.getSkinName(), "<yellow>Skin",
                List.of("<gray>Actual: <white>" + (npc.getSkinName() == null ? "<dark_gray>Steve" : Items.esc(npc.getSkinName())), "",
                    "<yellow>Clic</yellow> <gray>para usar la skin de un jugador")),
                e -> this.ask("<yellow>Escribe el nombre del jugador cuya skin quieres usar.</yellow>", text -> this.plugin.runSubcommand(this.viewer, "skin", this.id, text)));
            this.set(25, Items.item(Material.IRON_CHESTPLATE, "<yellow>Equipo", "<gray>Armadura y objetos en las manos."),
                e -> new EquipmentMenu(this.plugin, this.viewer, this.id, this).open());
        } else {
            this.set(24, Items.item(Material.ARMOR_STAND, "<yellow>Animaciones",
                "<gray>Disponibles: <white>" + npc.getAnimationNames().size(),
                "<gray>En reposo: <white>" + (npc.getIdleAnimationName() == null ? "<dark_gray>ninguna" : Items.esc(npc.getIdleAnimationName()))),
                e -> new AnimationMenu(this.plugin, this.viewer, this.id, this).open());
        }

        for (int i = 36; i < 45; i++) {
            this.set(i, Items.filler());
        }
        this.backButton(36, this.parent);
        this.set(40, Items.item(Material.LAVA_BUCKET, "<red><bold>Eliminar NPC", "<gray>Pide confirmación."),
            e -> new ConfirmMenu(this.plugin, this.viewer, "Eliminar " + this.id, () -> {
                this.plugin.runSubcommand(this.viewer, "remove", this.id);
                this.parent.open();
            }, this).open());
        this.closeButton(44);
    }

    private org.bukkit.inventory.ItemStack infoItem(NpcInstance npc) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Tipo: <white>" + (npc.isPlayerNpc() ? "jugador" : "modelo " + Items.esc(npc.getModelName())));
        Location loc = npc.getLocation();
        if (loc.getWorld() != null) {
            lore.add(String.format(Locale.ROOT, "<gray>Mundo: <white>%s", Items.esc(loc.getWorld().getName())));
            lore.add(String.format(Locale.ROOT, "<gray>X/Y/Z: <white>%.2f %.2f %.2f", loc.getX(), loc.getY(), loc.getZ()));
        } else {
            lore.add("<red>Mundo no cargado");
        }
        lore.add("<gray>Rotación: <white>" + fmt(npc.getYaw()) + "°");
        lore.add("<gray>Escala: <white>" + fmt(npc.getScale()));
        String name = "<gold><bold>" + Items.esc(npc.getId());
        return npc.isPlayerNpc() ? Items.head(npc.getSkinName(), name, lore) : Items.item(Material.ARMOR_STAND, name, lore);
    }

    private void faceViewer() {
        NpcInstance npc = this.npc();
        if (npc == null || npc.getLocation().getWorld() == null || !npc.getLocation().getWorld().equals(this.viewer.getWorld())) {
            Messages.send(this.viewer, "<red>Tienes que estar en el mismo mundo que el NPC.</red>");
            return;
        }
        double dx = this.viewer.getLocation().getX() - npc.getLocation().getX();
        double dz = this.viewer.getLocation().getZ() - npc.getLocation().getZ();
        if (dx * dx + dz * dz < 1.0E-6) {
            Messages.send(this.viewer, "<red>Estás justo encima del NPC; aléjate un poco.</red>");
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        this.run("rotate", this.id, String.format(Locale.ROOT, "%.1f", yaw));
    }

    private void cycleTurnRadius(double current) {
        double next = TURN_RADII[0];
        for (int i = 0; i < TURN_RADII.length; i++) {
            if (Math.abs(TURN_RADII[i] - current) < 0.01) {
                next = TURN_RADII[(i + 1) % TURN_RADII.length];
                break;
            }
        }
        this.run("turn_to_player", this.id, next <= 0 ? "off" : fmt(next));
    }

    private void setScale(String value) {
        try {
            float scale = Float.parseFloat(value.replace(',', '.'));
            if (scale < 0.1F || scale > 10.0F) {
                Messages.send(this.viewer, "<red>La escala debe estar entre 0.1 y 10.</red>");
            } else {
                this.plugin.runSubcommand(this.viewer, "scale", this.id, String.format(Locale.ROOT, "%.2f", scale));
            }
        } catch (NumberFormatException ex) {
            Messages.send(this.viewer, "<red>Eso no es un número.</red>");
        }
    }

    private void rename(String newId) {
        if (!MainMenu.ID_PATTERN.matcher(newId).matches()) {
            Messages.send(this.viewer, "<red>Id no válido. Usa solo letras, números, - y _ (máx. 32).</red>");
        } else {
            this.plugin.runSubcommand(this.viewer, "rename", this.id, newId);
            if (this.plugin.getNpcManager().getNpc(newId) != null) {
                this.id = newId;
            }
        }
    }

    /** Pide texto por chat y vuelve a este menú al terminar o cancelar. */
    void ask(String question, java.util.function.Consumer<String> onInput) {
        this.plugin.getChatPrompt().ask(this.viewer, question, text -> {
            onInput.accept(text);
            this.open();
        }, this::open);
    }

    static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.2f", value);
    }
}
