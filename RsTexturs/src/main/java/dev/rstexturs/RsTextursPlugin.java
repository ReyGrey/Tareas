package dev.rstexturs;

import com.github.retrooper.packetevents.PacketEvents;
import dev.rstexturs.anim.AnimationTicker;
import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.boss.BossCommand;
import dev.rstexturs.boss.BossListener;
import dev.rstexturs.boss.BossManager;
import dev.rstexturs.bake.MineSkinClient;
import dev.rstexturs.bake.SkinCache;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.PluginConfig;
import dev.rstexturs.config.ServerVersion;
import dev.rstexturs.gui.Dialogs;
import dev.rstexturs.gui.HomeMenu;
import dev.rstexturs.gui.MenuListener;
import dev.rstexturs.model.ModelRegistry;
import dev.rstexturs.npc.NpcAction;
import dev.rstexturs.npc.NpcInstance;
import dev.rstexturs.npc.NpcInteractListener;
import dev.rstexturs.npc.NpcManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class RsTextursPlugin extends JavaPlugin implements TabCompleter {
    private PluginConfig pluginConfig;
    private SkinCache skinCache;
    private MineSkinClient mineSkinClient;
    private ModelRegistry modelRegistry;
    private NpcManager npcManager;
    private AnimationTicker animationTicker;
    private NpcInteractListener interactListener;
    private BossManager bossManager;
    private BossCommand bossCommand;

    public void onEnable() {
        if (this.getServer().getPluginManager().getPlugin("packetevents") == null) {
            this.getLogger().severe("PacketEvents is required. Install it before enabling RsTexturs.");
            this.getServer().getPluginManager().disablePlugin(this);
        } else {
            ServerVersion.warnIfUnsupported(this.getLogger());
            this.migrateOldDataFolder();
            this.pluginConfig = new PluginConfig(this);
            BakedModel.setSendSignature(this.pluginConfig.isSendHeadSignature());
            this.skinCache = new SkinCache(this.getDataFolder(), this.getLogger());
            this.mineSkinClient = new MineSkinClient(this.pluginConfig, this.getLogger());
            this.modelRegistry = new ModelRegistry(this, this.pluginConfig, this.skinCache, this.mineSkinClient);
            this.npcManager = new NpcManager(this, this.pluginConfig, this.modelRegistry);
            this.modelRegistry.setModelUpdatedListener(this.npcManager::refreshModelNpcs);
            this.getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
            this.interactListener = new NpcInteractListener(this, this.pluginConfig, this.npcManager);
            PacketEvents.getAPI().getEventManager().registerListener(this.interactListener);
            this.getServer().getPluginManager().registerEvents(this.interactListener, this);
            Dialogs.init(this);
            this.getServer().getPluginManager().registerEvents(new MenuListener(this), this);
            this.modelRegistry.loadAllFromDisk();
            this.npcManager.loadAll();
            this.animationTicker = new AnimationTicker(this, this.pluginConfig, this.npcManager);
            this.animationTicker.start();
            this.bossManager = new BossManager(this, this.pluginConfig, this.modelRegistry);
            this.bossManager.loadDefinitions();
            this.bossManager.loadSpawners();
            this.bossCommand = new BossCommand(this.bossManager);
            this.getServer().getPluginManager().registerEvents(new BossListener(this.bossManager), this);
            this.bossManager.start();
            this.autoBakeMissingTextures();
            if (this.getCommand("rstexturs") != null) {
                this.getCommand("rstexturs").setTabCompleter(this);
            }

            if (this.getCommand("npc") != null) {
                this.getCommand("npc").setTabCompleter(this);
            }

            this.getLogger().info("RsTexturs enabled. Models folder: " + this.modelRegistry.getModelsDir());
        }
    }

    private void autoBakeMissingTextures() {
        if (this.pluginConfig.isAutoBakeOnStart()) {
            boolean anyMissing = false;

            for (String name : this.modelRegistry.getLoadedModelNames()) {
                BakedModel model = this.modelRegistry.getLoadedModel(name);
                if (model != null && !model.isFullyBaked()) {
                    anyMissing = true;
                    break;
                }
            }

            if (anyMissing) {
                if (!this.pluginConfig.hasMineSkinApiKey()) {
                    this.getLogger().warning("[Bake] Some models have missing head textures but no MineSkin API key is set. Run /rstexturs setkey <key>.");
                } else {
                    this.getLogger().info("[Bake] Some models have missing textures; uploading only the missing ones...");
                    this.modelRegistry
                        .bakeAllAndUploadAsync(namex -> this.getLogger().info("[Bake] Procesando " + namex + "..."))
                        .whenComplete(
                            (progress, error) -> {
                                if (error != null) {
                                    this.getLogger().warning("[Bake] Automatic bake failed: " + rootMessage(error));
                                } else {
                                    this.getLogger()
                                        .info(
                                            "[Bake] Automatic bake finished: "
                                                + progress.uploaded()
                                                + " uploaded, "
                                                + progress.cached()
                                                + " reused, "
                                                + progress.failedTextures()
                                                + " failed."
                                        );
                                }
                            }
                        );
                }
            }
        }
    }

    public void onDisable() {
        this.getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        if (this.bossManager != null) {
            this.bossManager.shutdown();
        }
        if (this.animationTicker != null) {
            this.animationTicker.stop();
        }

        if (this.interactListener != null && PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(this.interactListener);
        }

        if (this.npcManager != null) {
            this.npcManager.saveAll();
            this.npcManager.destroyAll();
        }

        if (this.modelRegistry != null) {
            this.modelRegistry.setModelUpdatedListener(null);
            this.modelRegistry.shutdown();
        }
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 && sender instanceof Player && sender.hasPermission("rstexturs.admin")) {
            return this.onCommand(sender, command, label, new String[]{"gui"});
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            Messages.legacy(sender, 
                "§6RsTexturs §7commands: §e/rst gui, boss, create <id> <player|model> [modelo] [displayname|@none], displayname <id> <nombre|@none>, teleport <id>, move_here <id>, center <id>, turn_to_player <id> [radio|off], bake <modelo|all>, list, skin, action, scale, remove"
            );
            return true;
        }

        if (!sender.hasPermission("rstexturs.admin")) {
            Messages.legacy(sender, "§cNo tienes permiso para eso.");
            return true;
        }

        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "gui":
                case "menu":
                    if (sender instanceof Player player) {
                        new HomeMenu(this, player).open();
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "boss":
                case "bosses":
                case "jefe":
                case "jefes":
                    this.bossCommand.handle(sender, args);
                    break;
                case "models":
                    Messages.legacy(sender, "§eModelos: §f" + String.join(", ", this.modelRegistry.listModelFiles()));
                    break;
                case "setkey":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /rstexturs setkey <key>");
                    } else {
                        this.pluginConfig.setMineSkinApiKey(args[1]);
                        Messages.legacy(sender, "§aClave de MineSkin guardada.");
                    }
                    break;
                case "bake":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc bake <modelo|all>");
                    } else {
                        String model = args[1];
                        if (model.equalsIgnoreCase("all")) {
                            List<String> models = this.modelRegistry.listModelFiles();
                            if (models.isEmpty()) {
                                Messages.legacy(sender, "§eNo hay archivos .bbmodel en la carpeta models.");
                            } else {
                                Messages.legacy(sender, "§eBakeando " + models.size() + " modelos. Las texturas ya guardadas se reutilizan...");
                                this.modelRegistry
                                    .bakeAllAndUploadAsync(name -> this.getLogger().info("[Bake] Procesando " + name + "..."))
                                    .whenComplete(
                                        (progress, error) -> this.getServer()
                                            .getScheduler()
                                            .runTask(
                                                this,
                                                () -> {
                                                    if (error != null) {
                                                        String message = rootMessage(error);
                                                        Messages.legacy(sender, "§cBake de todos los modelos falló: " + message);
                                                        this.getLogger().warning("Bake all failed: " + message);
                                                    } else {
                                                        this.npcManager.refreshAllModelNpcs();
                                                        Messages.legacy(sender, 
                                                            "§aBake terminado: "
                                                                + progress.doneModels()
                                                                + "/"
                                                                + progress.totalModels()
                                                                + " modelos, "
                                                                + progress.uploaded()
                                                                + " texturas subidas, "
                                                                + progress.cached()
                                                                + " reutilizadas, "
                                                                + progress.failedModels()
                                                                + " modelos con errores."
                                                        );
                                                    }
                                                }
                                            )
                                    );
                            }
                        } else {
                            Messages.legacy(sender, "§eProcesando modelo " + model + "...");
                            this.modelRegistry
                                .bakeAndUploadAsync(model, false, null, null)
                                .whenComplete(
                                    (progress, error) -> this.getServer()
                                        .getScheduler()
                                        .runTask(
                                            this,
                                            () -> {
                                                if (error != null) {
                                                    String message = rootMessage(error);
                                                    Messages.legacy(sender, "§cBake falló: " + message);
                                                    this.getLogger().warning("Bake failed: " + message);
                                                } else {
                                                    this.npcManager.refreshModelNpcs(model);
                                                    Messages.legacy(sender, 
                                                        "§aBake terminado: "
                                                            + progress.done()
                                                            + "/"
                                                            + progress.total()
                                                            + " texturas, "
                                                            + progress.uploaded()
                                                            + " subidas, "
                                                            + progress.cached()
                                                            + " reutilizadas, "
                                                            + progress.failed()
                                                            + " errores."
                                                    );
                                                }
                                            }
                                        )
                                );
                        }
                    }
                    break;
                case "create":
                    if (sender instanceof Player player) {
                        if (args.length >= 2 && args.length <= 5) {
                            String choice = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "player";
                            if (choice.equals("player") && args.length <= 4) {
                                this.npcManager.createPlayerNpc(args[1], player.getLocation());
                                if (args.length == 4) {
                                    NpcInstance created = this.npcManager.getNpc(args[1]);
                                    created.setDisplayName(args[3]);
                                    this.npcManager.saveChanges();
                                }

                                Messages.legacy(sender, "§aNPC Steve creado: " + args[1] + ". Cambia la skin con /npc skin " + args[1] + " <jugador>.");
                            } else if (!choice.equals("model") || args.length != 4 && args.length != 5) {
                                if (!choice.equals("model") && !choice.equals("player") && args.length == 3) {
                                    this.npcManager.createNpc(args[1], args[2], player.getLocation());
                                    Messages.legacy(sender, "§aNPC con modelo creado: " + args[1]);
                                } else {
                                    Messages.legacy(sender, "§cUso: /npc create <id> player | /npc create <id> model <modelo>");
                                }
                            } else {
                                this.npcManager.createNpc(args[1], args[3], player.getLocation());
                                if (args.length == 5) {
                                    NpcInstance created = this.npcManager.getNpc(args[1]);
                                    created.setDisplayName(args[4]);
                                    this.npcManager.saveChanges();
                                }

                                Messages.legacy(sender, "§aNPC con modelo creado: " + args[1]);
                            }
                        } else {
                            Messages.legacy(sender, "§cUso: /npc create <id> player [displayname] | /npc create <id> model <modelo> [displayname]");
                        }
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "list":
                    Messages.legacy(sender, "§eNPCs: §f" + String.join(", ", this.npcManager.getNpcIds()));
                    break;
                case "nearby":
                    if (sender instanceof Player player) {
                        Messages.legacy(sender, 
                            "§eNPCs cercanos: §f"
                                + this.npcManager
                                    .getNpcs()
                                    .stream()
                                    .filter(
                                        n -> n.getLocation().getWorld().equals(player.getWorld())
                                            && n.getLocation().distanceSquared(player.getLocation()) <= 100.0
                                    )
                                    .map(NpcInstance::getId)
                                    .sorted()
                                    .collect(Collectors.joining(", "))
                        );
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "info":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc info <id>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            Messages.legacy(sender, 
                                "§6NPC §e"
                                    + npc.getId()
                                    + " §7| tipo: "
                                    + (npc.isPlayerNpc() ? "Steve/jugador" : "Blockbench")
                                    + " | nombre: "
                                    + npc.getDisplayName()
                                    + " | escala: "
                                    + npc.getScale()
                                    + (npc.getSkinName() != null ? " | skin: " + npc.getSkinName() : "")
                            );
                        }
                    }
                    break;
                case "animations":
                case "anims":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc animations <id>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else if (!npc.isPlayerNpc() && !npc.getAnimationNames().isEmpty()) {
                            Messages.legacy(sender, "§eAnimaciones de " + npc.getId() + ": §f" + String.join(", ", npc.getAnimationNames()));
                        } else {
                            Messages.legacy(sender, "§7Este NPC no tiene animaciones Blockbench.");
                        }
                    }
                    break;
                case "attribute":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc attribute <id> <list|set>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else if (args[2].equalsIgnoreCase("list")) {
                            Map<String, String> listed = npc.getAttributes();
                            if (!npc.isPlayerNpc()) {
                                listed.entrySet()
                                    .stream()
                                    .filter(e -> List.of("invisible", "on_fire", "silent").contains(e.getKey()))
                                    .forEach(e -> Messages.legacy(sender, "§e" + e.getKey() + ": §f" + e.getValue()));
                            } else {
                                listed.forEach((name, valuex) -> Messages.legacy(sender, "§e" + name + ": §f" + valuex));
                            }
                        } else if (args[2].equalsIgnoreCase("set") && args.length >= 5) {
                            String attribute = args[3].toLowerCase(Locale.ROOT);
                            String value = args[4].toLowerCase(Locale.ROOT);
                            switch (attribute) {
                                case "invisible":
                                case "on_fire":
                                case "on_ground":
                                case "shaking":
                                case "silent":
                                    if (!value.equals("true") && !value.equals("false")) {
                                        throw new IllegalArgumentException("El valor debe ser true o false.");
                                    }
                                    break;
                                case "pose":
                                    if (!List.of("crouching", "sitting", "sleeping", "standing", "swimming").contains(value)) {
                                        throw new IllegalArgumentException("Pose válida: crouching, sitting, sleeping, standing o swimming.");
                                    }
                                    break;
                                case "use_item":
                                    if (!List.of("none", "main_hand", "off_hand").contains(value)) {
                                        throw new IllegalArgumentException("Usa none, main_hand u off_hand.");
                                    }
                                    break;
                                default:
                                    throw new IllegalArgumentException("Atributo válido: invisible, on_fire, on_ground, pose, shaking, silent, use_item.");
                            }

                            npc.setAttribute(attribute, value);
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, "§aAtributo " + attribute + " = " + value + ".");
                        } else {
                            Messages.legacy(sender, "§cUso: /npc attribute <id> set <atributo> <valor>");
                        }
                    }
                    break;
                case "equipment":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc equipment <id> <clear|list|set>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else if (!npc.isPlayerNpc()) {
                            Messages.legacy(sender, "§cEl equipo se puede configurar en NPCs tipo player.");
                        } else {
                            String operation = args[2].toLowerCase(Locale.ROOT);
                            if (operation.equals("list")) {
                                Map<String, ItemStack> items = npc.getEquipmentSnapshot();

                                for (String slot : List.of("main_hand", "off_hand", "head", "chest", "legs", "feet")) {
                                    ItemStack item = items.get(slot);
                                    Messages.legacy(sender, "§e" + slot + ": §f" + (item == null ? "@none" : item.getType().getKey()));
                                }
                            } else if (operation.equals("clear")) {
                                for (String slot : args.length >= 4
                                    ? List.of(normalizeEquipmentSlot(args[3]))
                                    : List.of("main_hand", "off_hand", "head", "chest", "legs", "feet")) {
                                    npc.setEquipmentItem(slot, null);
                                }

                                this.npcManager.saveChanges();
                                Messages.legacy(sender, "§aEquipo limpiado.");
                            } else if (operation.equals("set") && args.length >= 5) {
                                String slot = normalizeEquipmentSlot(args[3]);
                                String itemArg = args[4];
                                ItemStack item;
                                if (itemArg.equalsIgnoreCase("@none")) {
                                    item = null;
                                } else if (itemArg.equalsIgnoreCase("@hand")) {
                                    if (!(sender instanceof Player player)) {
                                        throw new IllegalArgumentException("@hand solo se puede usar dentro del juego.");
                                    }

                                    item = player.getInventory().getItemInMainHand();
                                    if (item.getType().isAir()) {
                                        throw new IllegalArgumentException("Tienes la mano vacía.");
                                    }
                                } else {
                                    Material material = Material.matchMaterial(itemArg);
                                    if (material == null || material.isAir()) {
                                        throw new IllegalArgumentException("Material desconocido: " + itemArg);
                                    }

                                    int amount = args.length >= 6 ? Integer.parseInt(args[5]) : 1;
                                    item = new ItemStack(material, Math.max(1, Math.min(material.getMaxStackSize(), amount)));
                                }

                                npc.setEquipmentItem(slot, item);
                                this.npcManager.saveChanges();
                                Messages.legacy(sender, "§aEquipo actualizado: " + slot + " = " + (item == null ? "@none" : item.getType().getKey()) + ".");
                            } else {
                                Messages.legacy(sender, "§cUso: /npc equipment <id> set <ranura> <material|@hand|@none>");
                            }
                        }
                    }
                    break;
                case "displayname":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc displayname <id> <nombre...|@none>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            npc.setDisplayName(String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, "§aNombre visible guardado como: " + npc.getDisplayName());
                        }
                    }
                    break;
                case "rename":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc rename <id> <nuevo-id>");
                    } else {
                        Messages.legacy(sender, this.npcManager.renameNpc(args[1], args[2]) ? "§aNPC renombrado." : "§cNo existe ese NPC.");
                    }
                    break;
                case "scale":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc scale <id> <factor>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            npc.setScale(Float.parseFloat(args[2]));
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, "§aEscala actualizada.");
                        }
                    }
                    break;
                case "movehere":
                case "move_here":
                    if (sender instanceof Player player) {
                        if (args.length < 2) {
                            Messages.legacy(sender, "§cUso: /npc movehere <id>");
                        } else {
                            NpcInstance npc = this.npcManager.getNpc(args[1]);
                            if (npc == null) {
                                Messages.legacy(sender, "§cNo existe ese NPC.");
                            } else {
                                npc.teleport(player.getLocation(), true);
                                this.npcManager.saveChanges();
                                Messages.legacy(sender, "§aNPC movido a tu ubicación.");
                            }
                        }
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "teleport":
                    if (sender instanceof Player player) {
                        if (args.length < 2) {
                            Messages.legacy(sender, "§cUso: /npc teleport <id>");
                        } else {
                            NpcInstance npc = this.npcManager.getNpc(args[1]);
                            if (npc == null) {
                                Messages.legacy(sender, "§cNo existe ese NPC.");
                            } else if (npc.getLocation().getWorld() == null) {
                                Messages.legacy(sender, "§cEl mundo del NPC no está disponible.");
                            } else {
                                player.teleport(npc.getLocation());
                                Messages.legacy(sender, "§aTe teletransportaste al NPC " + npc.getId() + ".");
                            }
                        }
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "move":
                case "move_to":
                    if (sender instanceof Player player) {
                        if (args.length < 5) {
                            Messages.legacy(sender, "§cUso: /npc move <id> <x> <y> <z>");
                        } else {
                            NpcInstance npc = this.npcManager.getNpc(args[1]);
                            if (npc == null) {
                                Messages.legacy(sender, "§cNo existe ese NPC.");
                            } else {
                                Location loc = npc.getLocation();
                                loc.setX(parseCoordinate(args[2], loc.getX()));
                                loc.setY(parseCoordinate(args[3], loc.getY()));
                                loc.setZ(parseCoordinate(args[4], loc.getZ()));
                                npc.teleport(loc, false);
                                this.npcManager.saveChanges();
                                Messages.legacy(sender, "§aNPC movido.");
                            }
                        }
                    } else {
                        Messages.legacy(sender, "§cEste comando requiere un jugador.");
                    }
                    break;
                case "center":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc center <id>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            Location loc = npc.getLocation();
                            loc.setX(Math.floor(loc.getX()) + 0.5);
                            loc.setZ(Math.floor(loc.getZ()) + 0.5);
                            npc.teleport(loc, false);
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, "§aNPC centrado en el bloque donde está.");
                        }
                    }
                    break;
                case "rotate":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc rotate <id> <yaw>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            npc.setYaw(Float.parseFloat(args[2]));
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, "§aRotación actualizada.");
                        }
                    }
                    break;
                case "turn_to_player":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc turn_to_player <id> [radio|off]");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            double radius = 5.0;
                            if (args.length >= 3) {
                                if (args[2].equalsIgnoreCase("off") || args[2].equalsIgnoreCase("false")) {
                                    radius = 0.0;
                                } else if (!args[2].equalsIgnoreCase("on") && !args[2].equalsIgnoreCase("true")) {
                                    radius = Double.parseDouble(args[2]);
                                    if (radius < 0.0 || radius > 64.0) {
                                        throw new IllegalArgumentException("El radio debe estar entre 0 y 64 bloques.");
                                    }
                                } else {
                                    radius = 5.0;
                                }
                            }

                            npc.setTurnToPlayerRadius(radius);
                            this.npcManager.saveChanges();
                            Messages.legacy(sender, 
                                radius == 0.0 ? "§aSeguimiento de mirada desactivado." : "§aSeguimiento de mirada activado en " + radius + " bloques."
                            );
                        }
                    }
                    break;
                case "skin":
                    if (args.length < 3) {
                        Messages.legacy(sender, "§cUso: /npc skin <id> <nombre-de-jugador>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            this.npcManager
                                .applySkinProfile(
                                    npc, args[2], error -> Messages.legacy(sender, error == null ? "§aSkin actualizada desde " + args[2] + "." : "§c" + error)
                                );
                            Messages.legacy(sender, "§eBuscando skin de " + args[2] + "...");
                        }
                    }
                    break;
                case "type":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /npc type <id>");
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        Messages.legacy(sender, npc == null ? "§cNo existe ese NPC." : "§eTipo: §f" + (npc.isPlayerNpc() ? "player" : "blockbench"));
                    }
                    break;
                case "action":
                    if (args.length < 3) {
                        Messages.legacy(sender, 
                            "§cUso: /npc action <id> <any_click|left_click|right_click> <add|list|clear|remove|set|add_before|add_after|move_up|move_down>"
                        );
                    } else {
                        NpcInstance npc = this.npcManager.getNpc(args[1]);
                        if (npc == null) {
                            Messages.legacy(sender, "§cNo existe ese NPC.");
                        } else {
                            String filter = parseClickFilter(args[2]);
                            if (args.length < 5 || !args[3].equalsIgnoreCase("player") && !args[3].equalsIgnoreCase("console")) {
                                if (args.length != 3 && !args[3].equalsIgnoreCase("list")) {
                                    String operation = args[3].toLowerCase(Locale.ROOT);
                                    if (operation.equals("clear")) {
                                        int before = npc.getActions().size();
                                        npc.getActions().removeIf(a -> actionMatchesFilter(a, filter));
                                        this.npcManager.saveChanges();
                                        Messages.legacy(sender, "§aSe quitaron " + (before - npc.getActions().size()) + " acciones.");
                                    } else if (!operation.equals("remove") && !operation.equals("move_up") && !operation.equals("move_down")) {
                                        boolean indexed = operation.equals("set") || operation.equals("add_before") || operation.equals("add_after");
                                        if (!operation.equals("add") && !indexed) {
                                            throw new IllegalArgumentException(
                                                "Operación válida: add, list, clear, remove, set, add_before, add_after, move_up, move_down."
                                            );
                                        }

                                        int index = -1;
                                        int typeAt = 4;
                                        if (indexed) {
                                            if (args.length < 6) {
                                                Messages.legacy(sender, "§cUso: /npc action <id> <click> " + operation + " <número> <tipo> <valor>");
                                                break;
                                            }

                                            index = Integer.parseInt(args[4]) - 1;
                                            typeAt = 5;
                                            if (operation.equals("set") && (index < 0 || index >= npc.getActions().size())) {
                                                throw new IllegalArgumentException("Ese número de acción no existe.");
                                            }

                                            if (!operation.equals("set") && (index < 0 || index >= npc.getActions().size())) {
                                                throw new IllegalArgumentException("Ese número de acción no existe.");
                                            }
                                        }

                                        if (args.length <= typeAt) {
                                            Messages.legacy(sender, 
                                                "§cTipos: player_command, console_command, message, play_animation, sound_action, send_to_server."
                                            );
                                        } else {
                                            String type = args[typeAt].toLowerCase(Locale.ROOT);
                                            String value = String.join(" ", Arrays.copyOfRange(args, typeAt + 1, args.length)).trim();
                                            String raw = buildNpcAction(npc, filter, type, value);
                                            switch (operation) {
                                                case "add":
                                                    npc.getActions().add(raw);
                                                    break;
                                                case "set":
                                                    npc.getActions().set(index, raw);
                                                    break;
                                                case "add_before":
                                                    npc.getActions().add(index, raw);
                                                    break;
                                                case "add_after":
                                                    npc.getActions().add(index + 1, raw);
                                                    break;
                                                default:
                                                    throw new IllegalStateException("Operación no manejada.");
                                            }

                                            this.npcManager.saveChanges();
                                            Messages.legacy(sender, "§aAcción guardada: " + raw);
                                        }
                                    } else if (args.length < 5) {
                                        Messages.legacy(sender, "§cIndica el número de acción.");
                                    } else {
                                        int index = Integer.parseInt(args[4]) - 1;
                                        if (index >= 0 && index < npc.getActions().size()) {
                                            if (operation.equals("remove")) {
                                                npc.getActions().remove(index);
                                            } else {
                                                int target = index + (operation.equals("move_up") ? -1 : 1);
                                                if (target < 0 || target >= npc.getActions().size()) {
                                                    throw new IllegalArgumentException("La acción ya está en ese extremo de la lista.");
                                                }

                                                Collections.swap(npc.getActions(), index, target);
                                            }

                                            this.npcManager.saveChanges();
                                            Messages.legacy(sender, "§aLista de acciones actualizada.");
                                            break;
                                        }

                                        throw new IllegalArgumentException("Ese número de acción no existe.");
                                    }
                                } else if (npc.getActions().isEmpty()) {
                                    Messages.legacy(sender, "§7Este NPC no tiene acciones.");
                                } else {
                                    for (int i = 0; i < npc.getActions().size(); i++) {
                                        Messages.legacy(sender, "§e" + (i + 1) + ". §f" + npc.getActions().get(i));
                                    }
                                }
                            } else {
                                String executor = args[3].equalsIgnoreCase("player") ? "[player]" : "[console]";
                                String legacy = filter + ":" + executor + " " + String.join(" ", Arrays.copyOfRange(args, 4, args.length));
                                npc.getActions().add(legacy);
                                this.npcManager.saveChanges();
                                Messages.legacy(sender, "§aAcción agregada: " + legacy);
                            }
                        }
                    }
                    break;
                case "remove":
                case "delete":
                    if (args.length < 2) {
                        Messages.legacy(sender, "§cUso: /rstexturs remove <id>");
                    } else {
                        Messages.legacy(sender, this.npcManager.deleteNpc(args[1]) ? "§aNPC eliminado." : "§cNo existe ese NPC.");
                    }
                    break;
                case "reload":
                    this.pluginConfig.reload();
                    BakedModel.setSendSignature(this.pluginConfig.isSendHeadSignature());
                    this.modelRegistry.loadAllFromDisk();
                    this.npcManager.reloadAllNpcs();
                    this.autoBakeMissingTextures();
                    this.bossManager.loadDefinitions();
                    Messages.legacy(sender, "§aRsTexturs recargado.");
                    break;
                case "cleancache":
                    int removed = this.modelRegistry.cleanUnusedCache();
                    Messages.legacy(sender, 
                        removed < 0
                            ? "§cNo se limpió: hay modelos .bbmodel que no cargaron. Arréglalos primero para no perder texturas."
                            : "§aCaché limpiada: " + removed + " texturas sin uso eliminadas."
                    );
                    break;
                default:
                    Messages.legacy(sender, "§cSubcomando desconocido. Usa /rstexturs help.");
            }
        } catch (Exception ex) {
            Messages.legacy(sender, "§cError: " + rootMessage(ex));
            this.getLogger().warning("Command failed: " + rootMessage(ex));
        }

        return true;
    }

    /** Ejecuta un subcomando de /rstexturs como si lo hubiera escrito el jugador (lo usan los menús). */
    public void runSubcommand(CommandSender sender, String... args) {
        this.onCommand(sender, this.getCommand("rstexturs"), "rstexturs", args);
    }

    public BossManager getBossManager() {
        return this.bossManager;
    }

    /** Si existe plugins/RsNpc y todavía no plugins/RsTexturs, copia los datos (no borra la carpeta antigua). */
    private void migrateOldDataFolder() {
        java.io.File target = this.getDataFolder();
        java.io.File old = new java.io.File(target.getParentFile(), "RsNpc");
        if (target.exists() || !old.isDirectory()) {
            return;
        }
        java.nio.file.Path from = old.toPath();
        java.nio.file.Path to = target.toPath();
        try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.walk(from)) {
            for (java.nio.file.Path path : (Iterable<java.nio.file.Path>) paths::iterator) {
                java.nio.file.Path dest = to.resolve(from.relativize(path).toString());
                if (java.nio.file.Files.isDirectory(path)) {
                    java.nio.file.Files.createDirectories(dest);
                } else {
                    java.nio.file.Files.copy(path, dest);
                }
            }
            this.getLogger().info("Datos copiados de plugins/RsNpc a plugins/RsTexturs. La carpeta antigua no se ha tocado.");
        } catch (java.io.IOException ex) {
            this.getLogger().warning("No se pudieron copiar los datos de plugins/RsNpc: " + ex.getMessage());
        }
    }

    public NpcManager getNpcManager() {
        return this.npcManager;
    }

    public ModelRegistry getModelRegistry() {
        return this.modelRegistry;
    }

    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("rstexturs.admin")) {
            return List.of();
        }

        if (args.length == 1) {
            return filter(
                List.of(
                    "action",
                    "animations",
                    "attribute",
                    "boss",
                    "center",
                    "create",
                    "displayname",
                    "equipment",
                    "gui",
                    "help",
                    "info",
                    "list",
                    "move_here",
                    "move_to",
                    "nearby",
                    "remove",
                    "rotate",
                    "scale",
                    "skin",
                    "teleport",
                    "turn_to_player",
                    "type",
                    "models",
                    "bake",
                    "rename",
                    "setkey",
                    "reload",
                    "cleancache"
                ),
                args[0]
            );
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (List.of("boss", "bosses", "jefe", "jefes").contains(sub)) {
            return this.bossCommand.complete(args);
        }
        if (List.of(
                    "remove",
                    "delete",
                    "displayname",
                    "rename",
                    "scale",
                    "move",
                    "movehere",
                    "move_here",
                    "move_to",
                    "center",
                    "teleport",
                    "turn_to_player",
                    "action",
                    "info",
                    "rotate",
                    "skin",
                    "type",
                    "animations",
                    "anims",
                    "attribute",
                    "equipment"
                )
                .contains(sub)
            && args.length == 2) {
            return filter(this.npcManager.getNpcIds(), args[1]);
        }

        if (sub.equals("turn_to_player") && args.length == 3) {
            return filter(List.of("5", "on", "off"), args[2]);
        }

        if (List.of("animations", "anims").contains(sub) && args.length == 3) {
            NpcInstance npc = this.npcManager.getNpc(args[1]);
            return filter(npc != null ? npc.getAnimationNames() : List.of(), args[2]);
        }

        if (sub.equals("attribute") && args.length == 3) {
            return filter(List.of("list", "set"), args[2]);
        }

        if (sub.equals("attribute") && args.length == 4 && args[2].equalsIgnoreCase("set")) {
            return filter(List.of("invisible", "on_fire", "on_ground", "pose", "shaking", "silent", "use_item"), args[3]);
        }

        if (sub.equals("attribute") && args.length == 5 && args[2].equalsIgnoreCase("set")) {
            return switch (args[3].toLowerCase(Locale.ROOT)) {
                case "invisible", "on_fire", "on_ground", "shaking", "silent" -> filter(List.of("false", "true"), args[4]);
                case "pose" -> filter(List.of("crouching", "sitting", "sleeping", "standing", "swimming"), args[4]);
                case "use_item" -> filter(List.of("main_hand", "none", "off_hand"), args[4]);
                default -> List.of();
            };
        } else {
            if (sub.equals("equipment") && args.length == 3) {
                return filter(List.of("clear", "list", "set"), args[2]);
            }

            if (!sub.equals("equipment") || args.length != 4 || !args[2].equalsIgnoreCase("set") && !args[2].equalsIgnoreCase("clear")) {
                if (sub.equals("equipment") && args.length == 5 && args[2].equalsIgnoreCase("set")) {
                    List<String> choices = new ArrayList<>(List.of("@hand", "@none"));

                    for (Material material : Material.values()) {
                        if (material.isItem() && !material.isAir()) {
                            choices.add("minecraft:" + material.name().toLowerCase(Locale.ROOT));
                        }
                    }

                    return filter(choices, args[4]);
                } else {
                    if (sub.equals("create") && args.length == 3) {
                        return filter(List.of("player", "model"), args[2]);
                    }

                    if (sub.equals("create") && args.length == 4 && args[2].equalsIgnoreCase("model")) {
                        return filter(this.modelRegistry.listModelFiles(), args[3]);
                    }

                    if (sub.equals("create") && args.length == 4 && args[2].equalsIgnoreCase("player")) {
                        return filter(List.of("@none"), args[3]);
                    }

                    if (sub.equals("create") && args.length == 5 && args[2].equalsIgnoreCase("model")) {
                        return filter(List.of("@none"), args[4]);
                    }

                    if (sub.equals("displayname") && args.length == 3) {
                        return filter(List.of("@none"), args[2]);
                    }

                    if (sub.equals("bake") && args.length == 2) {
                        List<String> choices = new ArrayList<>(this.modelRegistry.listModelFiles());
                        choices.add("all");
                        return filter(choices, args[1]);
                    }

                    if (sub.equals("action") && args.length == 3) {
                        return filter(List.of("any_click", "left_click", "right_click"), args[2]);
                    }

                    if (sub.equals("action") && args.length == 4) {
                        return filter(List.of("add", "add_after", "add_before", "clear", "list", "move_down", "move_up", "remove", "set"), args[3]);
                    }

                    if (sub.equals("action")
                        && args.length == 5
                        && List.of("set", "add_before", "add_after", "remove", "move_up", "move_down").contains(args[3].toLowerCase(Locale.ROOT))) {
                        return actionIndexes(this.npcManager.getNpc(args[1]), args[4]);
                    }

                    if (!sub.equals("action")
                        || (args.length != 5 || !args[3].equalsIgnoreCase("add"))
                            && (args.length != 6 || !List.of("set", "add_before", "add_after").contains(args[3].toLowerCase(Locale.ROOT)))) {
                        if (sub.equals("action") && args.length == 6 && args[3].equalsIgnoreCase("add") && args[4].equalsIgnoreCase("play_animation")) {
                            return filter(this.npcManager.getNpc(args[1]) != null ? this.npcManager.getNpc(args[1]).getAnimationNames() : List.of(), args[5]);
                        } else if (sub.equals("action") && args.length == 6 && args[3].equalsIgnoreCase("add") && args[4].equalsIgnoreCase("sound_action")) {
                            return filter(NpcAction.soundKeys(), args[5]);
                        } else if (sub.equals("action")
                            && args.length == 7
                            && List.of("set", "add_before", "add_after").contains(args[3].toLowerCase(Locale.ROOT))
                            && args[5].equalsIgnoreCase("play_animation")) {
                            return filter(this.npcManager.getNpc(args[1]) != null ? this.npcManager.getNpc(args[1]).getAnimationNames() : List.of(), args[6]);
                        } else if (sub.equals("action")
                            && args.length == 7
                            && List.of("set", "add_before", "add_after").contains(args[3].toLowerCase(Locale.ROOT))
                            && args[5].equalsIgnoreCase("sound_action")) {
                            return filter(NpcAction.soundKeys(), args[6]);
                        } else {
                            return sub.equals("skin") && args.length == 3
                                ? filter(Bukkit.getOnlinePlayers().stream().<String>map(Player::getName).toList(), args[2])
                                : List.of();
                        }
                    } else {
                        return filter(
                            List.of("console_command", "message", "play_animation", "player_command", "send_to_server", "sound_action"), args[args.length - 1]
                        );
                    }
                }
            } else {
                return filter(List.of("main_hand", "off_hand", "head", "chest", "legs", "feet"), args[3]);
            }
        }
    }

    private static List<String> filter(List<String> candidates, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();

        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(candidate);
            }
        }

        return out;
    }

    private static String parseClickFilter(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "any", "click", "any_click" -> "any";
            case "left", "leftclick", "left_click" -> "left";
            case "right", "rightclick", "right_click" -> "right";
            default -> throw new IllegalArgumentException("Usa any_click, left_click o right_click.");
        };
    }

    private static boolean actionMatchesFilter(String action, String filter) {
        return !filter.equals("any")
            ? action.startsWith(filter + ":")
            : action.startsWith("any:") || !action.startsWith("left:") && !action.startsWith("right:");
    }

    private static List<String> actionIndexes(NpcInstance npc, String prefix) {
        if (npc == null) {
            return List.of();
        }

        List<String> indexes = new ArrayList<>();

        for (int i = 1; i <= npc.getActions().size(); i++) {
            indexes.add(String.valueOf(i));
        }

        return filter(indexes, prefix);
    }

    private static String buildNpcAction(NpcInstance npc, String click, String type, String value) {
        if (value.isBlank()) {
            throw new IllegalArgumentException("Falta el valor de la acción.");
        }

        String action = switch (type) {
            case "player_command" -> "[player] " + value;
            case "console_command" -> "[console] " + value;
            case "message" -> "[message] " + value;
            case "actionbar" -> "[actionbar] " + value;
            case "send_to_server" -> "[connect] " + value;
            case "sound_action", "play_sound" -> "[sound_action] " + value;
            case "play_animation" -> {
                if (npc.isPlayerNpc()) {
                    throw new IllegalArgumentException("Las animaciones solo están disponibles en NPCs con modelo Blockbench.");
                }

                String animation = value.trim();
                if (npc.getAnimationNames().stream().noneMatch(name -> name.equalsIgnoreCase(animation))) {
                    throw new IllegalArgumentException("No existe esa animación. Disponibles: " + String.join(", ", npc.getAnimationNames()));
                }

                yield "[anim] " + animation;
            }
            default -> throw new IllegalArgumentException(
                "Tipo no válido. Usa player_command, console_command, message, actionbar, send_to_server, sound_action o play_animation."
            );
        };
        return click + ":" + action;
    }

    private static double parseCoordinate(String input, double current) {
        return input.startsWith("~") ? current + (input.length() == 1 ? 0.0 : Double.parseDouble(input.substring(1))) : Double.parseDouble(input);
    }

    private static String normalizeEquipmentSlot(String slot) {
        return switch (slot.toLowerCase(Locale.ROOT)) {
            case "main_hand", "mainhand", "hand" -> "main_hand";
            case "off_hand", "offhand" -> "off_hand";
            case "head", "helmet" -> "head";
            case "chest", "chestplate", "chest_plate" -> "chest";
            case "legs", "leggings" -> "legs";
            case "feet", "boots" -> "feet";
            default -> throw new IllegalArgumentException("Ranura válida: main_hand, offhand, head, chest, legs o feet.");
        };
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;

        while ((root instanceof CompletionException || root.getCause() != null) && root.getCause() != null) {
            root = root.getCause();
        }

        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
