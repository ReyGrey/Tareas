package dev.rstexturs.gui;

import dev.rstexturs.RsTextursPlugin;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.Style;
import dev.rstexturs.npc.NpcInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Editor de un NPC. Casi todos los botones ejecutan el subcomando equivalente de /rstexturs. */
public final class NpcMenu extends Menu {
    static final String SECTION = "EDITOR";
    private static final double[] TURN_RADII = {0.0, 5.0, 10.0, 20.0};
    private String id;
    private final Menu parent;

    public NpcMenu(RsTextursPlugin plugin, Player viewer, String id, Menu parent) {
        super(plugin, viewer);
        this.id = id;
        this.parent = parent;
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected String section() {
        return SECTION;
    }

    NpcInstance npc() {
        return this.plugin.getNpcManager().getNpc(this.id);
    }

    @Override
    public void open() {
        if (this.npc() == null) {
            Messages.error(this.viewer, "Ese NPC ya no existe.");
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

        this.frame();
        this.set(4, this.infoItem(npc));

        // Posición y orientación (azul)
        this.set(10, Items.item(Material.ENDER_PEARL, Style.name(Style.BLUE, Style.BLUE_L, Style.sprite("ender_pearl"), "Ir al", "NPC"),
            Items.lore(SECTION, Style.click(Style.BLUE_D, "Click para teletransportarte"))), e -> {
            this.viewer.closeInventory();
            this.plugin.runSubcommand(this.viewer, "teleport", this.id);
        });
        this.set(11, Items.item(Material.COMPASS, Style.name(Style.BLUE, Style.BLUE_L, null, "Traer", "AQUÍ"),
            Items.lore(SECTION, Style.click(Style.BLUE_D, "Lo mueve a tu posición y rotación"))), e -> this.run("move_here", this.id));
        this.set(12, Items.item(Material.TARGET, Style.name(Style.BLUE, Style.BLUE_L, null, "Centrar en el", "BLOQUE"),
            Items.lore(SECTION, Style.click(Style.BLUE_D, "Lo coloca en el centro del bloque"))), e -> this.run("center", this.id));
        this.set(13, Items.item(Material.SPYGLASS, Style.name(Style.BLUE, Style.BLUE_L, Style.sprite("spyglass"), "Mirar hacia", "MÍ"),
            Items.lore(SECTION, Style.click(Style.BLUE_D, "Gira el NPC para que te mire"))), e -> this.faceViewer());

        double radius = npc.getTurnToPlayerRadius();
        this.set(14, Items.glow(Items.item(Material.ENDER_EYE, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("ender_eye"), "Seguir con la", "MIRADA"),
            Items.lore(SECTION,
                Style.stat("Actual", Style.PURPLE, radius <= 0 ? "<" + Style.RED + ">desactivado" : NpcMenu.fmt(radius) + " bloques"),
                Style.click(Style.PURPLE, "Click: off → 5 → 10 → 20"),
                Style.click(Style.PURPLE, "Click derecho: elegir el radio"))), radius > 0), e -> {
            if (e.isRightClick()) {
                Dialogs.number(this.viewer, Style.sprite("ender_eye") + " " + Style.title("MIRADA"),
                    Style.click(Style.PURPLE, "Radio en bloques. 0 la desactiva."), "Radio",
                    0F, 64F, 1F, (float) radius, value -> {
                        this.plugin.runSubcommand(this.viewer, "turn_to_player", this.id, value <= 0 ? "off" : fmt(value));
                        this.open();
                    }, this::open);
            } else {
                this.cycleTurnRadius(radius);
            }
        });
        this.set(15, Items.glow(Items.item(Material.GLOWSTONE_DUST, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("glowstone_dust"), "Brillo", "GLOW"),
            Items.lore(SECTION,
                Style.stat("Actual", Style.PURPLE, npc.isGlowing() ? "<" + Style.GREEN + ">activado" : "<" + Style.RED + ">desactivado"),
                Style.click(Style.PURPLE, "Click para alternar"))), npc.isGlowing()), e -> {
            NpcInstance current = this.npc();
            if (current != null) {
                current.setGlow(!current.isGlowing(), current.getGlowColorRgb());
                this.plugin.getNpcManager().saveChanges();
            }
            this.refresh();
        });

        // Apariencia y datos (naranja)
        String display = npc.getDisplayName();
        boolean hasName = display != null && !display.equals("@none");
        this.set(16, Items.item(Material.NAME_TAG, Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("name_tag"), "Nombre", "VISIBLE"),
            Items.lore(SECTION,
                Style.stat("Actual", Style.ORANGE, hasName ? Items.esc(display) : "<dark_gray>sin nombre"),
                Style.click(Style.ORANGE, "Click para escribir uno nuevo"),
                Style.click(Style.ORANGE, "Click derecho para quitarlo"))), e -> {
            if (e.isRightClick()) {
                this.run("displayname", this.id, "@none");
            } else {
                Dialogs.text(this.viewer, Style.sprite("name_tag") + " " + Style.title("NOMBRE"),
                    Style.click(Style.ORANGE, "Admite MiniMessage, por ejemplo \\<gold>Tienda\\</gold>."),
                    "Nombre visible", hasName ? display : "", 64, text -> {
                        if (text.isEmpty()) {
                            Messages.error(this.viewer, "El nombre no puede estar vacío. Usa click derecho para quitarlo.");
                        } else {
                            this.plugin.runSubcommand(this.viewer, "displayname", this.id, text);
                        }
                        this.open();
                    }, this::open);
            }
        });

        this.set(20, Items.item(Material.WRITABLE_BOOK, Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("writable_book"), "Cambiar", "ID"),
            Items.lore(SECTION,
                Style.stat("Actual", Style.ORANGE, Items.esc(this.id)),
                Style.click(Style.ORANGE, "También cambia el nombre visible"))), e ->
            Dialogs.text(this.viewer, Style.sprite("writable_book") + " " + Style.title("ID"),
                Style.click(Style.ORANGE, "Letras, números, - y _ (máx. 32)."), "Nuevo id", this.id, 32, text -> {
                    this.rename(text);
                    this.open();
                }, this::open));

        this.set(21, Items.item(Material.SLIME_BALL, Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("slime_ball"), "Escala", fmt(npc.getScale())),
            Items.lore(SECTION,
                Style.click(Style.ORANGE, "Click +0.1"),
                Style.click(Style.ORANGE, "Click derecho -0.1"),
                Style.click(Style.ORANGE, "Shift + click para elegir el valor"))), e -> {
            if (e.isShiftClick()) {
                Dialogs.number(this.viewer, Style.sprite("slime_ball") + " " + Style.title("ESCALA"),
                    Style.click(Style.ORANGE, "Tamaño del NPC. 1 es el tamaño normal."), "Escala",
                    0.1F, 10F, 0.05F, npc.getScale(), value -> {
                        this.setScale(value);
                        this.open();
                    }, this::open);
            } else {
                this.setScale(npc.getScale() + (e.isRightClick() ? -0.1F : 0.1F));
                this.refresh();
            }
        });

        // Comportamiento (morado)
        this.set(22, Items.item(Material.REDSTONE_TORCH, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("redstone"), "Los", "ATRIBUTOS"),
            Items.lore(SECTION,
                Style.click(Style.PURPLE, npc.isPlayerNpc() ? "Invisible, llamas, silencio, pose..." : "Invisible, llamas y silencio"),
                Style.click(Style.PURPLE, "Click para editar"))),
            e -> new AttributesMenu(this.plugin, this.viewer, this.id, this).open());
        this.set(23, Items.item(Material.COMMAND_BLOCK, Style.name(Style.PURPLE, Style.PURPLE_L, Style.sprite("command_block_minecart"), "Las", "ACCIONES"),
            Items.lore(SECTION,
                Style.stat("Configuradas", Style.PURPLE, npc.getActions().size()),
                Style.click(Style.PURPLE, "Click para editar"))),
            e -> new ActionsMenu(this.plugin, this.viewer, this.id, this).open());

        if (npc.isPlayerNpc()) {
            String skin = npc.getSkinName();
            this.set(24, Items.head(skin, Style.name(Style.ORANGE, Style.ORANGE_L, null, "La", "SKIN"),
                Items.lore(SECTION,
                    Style.stat("Actual", Style.ORANGE, skin == null ? "Steve" : Items.esc(skin)),
                    Style.click(Style.ORANGE, "Click para usar la de un jugador"))), e ->
                Dialogs.text(this.viewer, headTag(skin) + " " + Style.title("SKIN"),
                    Style.click(Style.ORANGE, "Nombre del jugador cuya skin quieres usar."), "Jugador", skin == null ? "" : skin, 16, text -> {
                        if (!text.matches("[A-Za-z0-9_]{1,16}")) {
                            Messages.error(this.viewer, "Nombre de jugador no válido.");
                        } else {
                            this.plugin.runSubcommand(this.viewer, "skin", this.id, text);
                        }
                        this.open();
                    }, this::open));
            this.set(25, Items.item(Material.IRON_CHESTPLATE, Style.name(Style.ORANGE, Style.ORANGE_L, Style.sprite("iron_chestplate"), "El", "EQUIPO"),
                Items.lore(SECTION, Style.click(Style.ORANGE, "Armadura y objetos en las manos"))),
                e -> new EquipmentMenu(this.plugin, this.viewer, this.id, this).open());
        } else {
            String idle = npc.getIdleAnimationName();
            this.set(24, Items.item(Material.JUKEBOX, Style.name(Style.RED, Style.RED_L, Style.sprite("music_disc_cat"), "Las", "ANIMACIONES"),
                Items.lore(SECTION,
                    Style.stat("Disponibles", Style.RED, npc.getAnimationNames().size()),
                    Style.stat("En reposo", Style.RED, idle == null ? "<dark_gray>ninguna" : Items.esc(idle)),
                    Style.click(Style.RED, "Click para elegir"))),
                e -> new AnimationMenu(this.plugin, this.viewer, this.id, this).open());
        }

        this.backButton(36, this.parent);
        this.set(40, Items.item(Material.LAVA_BUCKET, Style.name(Style.RED, Style.RED_L, Style.sprite("lava_bucket"), "Eliminar", "NPC"),
            Items.lore(SECTION, Style.click(Style.RED, "Click para eliminar (pide confirmación)"))), e ->
            Dialogs.confirm(this.viewer, Style.sprite("barrier") + " " + Style.title("ELIMINAR"),
                Style.click(Style.RED, "¿Eliminar el NPC <" + Style.RED_L + ">" + Items.esc(this.id) + "<white>?"), () -> {
                    this.plugin.runSubcommand(this.viewer, "remove", this.id);
                    this.parent.open();
                }, this::open));
        this.closeButton(44);
    }

    private ItemStack infoItem(NpcInstance npc) {
        List<String> lore = new ArrayList<>();
        lore.add(Style.header(SECTION));
        lore.add("");
        lore.add(Style.stat("Tipo", Style.GOLD, npc.isPlayerNpc() ? "jugador" : "modelo " + Items.esc(npc.getModelName())));
        Location loc = npc.getLocation();
        if (loc.getWorld() != null) {
            lore.add(Style.stat("Mundo", Style.GOLD, Items.esc(loc.getWorld().getName())));
            lore.add(Style.stat("X Y Z", Style.GOLD, String.format(Locale.ROOT, "%.2f %.2f %.2f", loc.getX(), loc.getY(), loc.getZ())));
        } else {
            lore.add(Style.stat("Mundo", Style.RED, "no cargado"));
        }
        lore.add(Style.stat("Rotación", Style.GOLD, fmt(npc.getYaw()) + "°"));
        lore.add(Style.stat("Escala", Style.GOLD, fmt(npc.getScale())));
        String name = Style.name(Style.GOLD, Style.GOLD_L, null, "NPC", Items.esc(npc.getId()));
        return npc.isPlayerNpc() ? Items.head(npc.getSkinName(), name, lore) : Items.item(Material.ARMOR_STAND, name, lore);
    }

    private void faceViewer() {
        NpcInstance npc = this.npc();
        if (npc == null || npc.getLocation().getWorld() == null || !npc.getLocation().getWorld().equals(this.viewer.getWorld())) {
            Messages.error(this.viewer, "Tienes que estar en el mismo mundo que el NPC.");
            return;
        }
        double dx = this.viewer.getLocation().getX() - npc.getLocation().getX();
        double dz = this.viewer.getLocation().getZ() - npc.getLocation().getZ();
        if (dx * dx + dz * dz < 1.0E-6) {
            Messages.error(this.viewer, "Estás justo encima del NPC; aléjate un poco.");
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

    private void setScale(float value) {
        float scale = Math.max(0.1F, Math.min(10.0F, value));
        this.plugin.runSubcommand(this.viewer, "scale", this.id, String.format(Locale.ROOT, "%.2f", scale));
    }

    private void rename(String newId) {
        if (!CreateDialog.ID_PATTERN.matcher(newId).matches()) {
            Messages.error(this.viewer, "Id no válido. Usa solo letras, números, - y _ (máx. 32).");
        } else if (!newId.equals(this.id)) {
            this.plugin.runSubcommand(this.viewer, "rename", this.id, newId);
            if (this.plugin.getNpcManager().getNpc(newId) != null) {
                this.id = newId;
            }
        }
    }

    /** Cabeza de MiniMessage con la skin actual, o Steve si no hay una válida. */
    private static String headTag(String skin) {
        return skin != null && skin.matches("[A-Za-z0-9_]{1,16}") ? "<head:" + skin + ">" : "<head:entity/player/wide/steve>";
    }

    static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.2f", value);
    }
}
