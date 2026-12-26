package dev.rstexturs.boss;

import dev.rstexturs.config.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Subcomandos de /rst boss. */
public final class BossCommand {
    private static final List<String> SUBS = List.of("list", "spawn", "killall", "info", "reload", "errors", "spawner");
    private static final List<String> SPAWNER_SUBS = List.of("create", "remove", "list", "tp");
    private final BossManager manager;

    public BossCommand(BossManager manager) {
        this.manager = manager;
    }

    /** args[0] es "boss". */
    public void handle(CommandSender sender, String[] args) {
        if (args.length < 2) {
            this.help(sender);
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> {
                if (this.manager.getDefinitions().isEmpty()) {
                    Messages.info(sender, "No hay jefes. Crea un .yml en <white>plugins/RsTexturs/bosses/</white>.");
                    return;
                }
                Messages.info(sender, "Jefes:");
                for (BossDefinition def : this.manager.getDefinitions()) {
                    Messages.sendRaw(sender, "<gray> - <gold>" + def.id() + "</gold> <dark_gray>(" + def.file() + ")</dark_gray> <white>"
                        + (int) def.health() + "❤</white> <gray>vivos: <white>" + this.manager.countAlive(def.id()));
                }
            }
            case "spawn" -> {
                if (args.length < 3) {
                    Messages.error(sender, "Uso: /rst boss spawn <jefe> [cantidad] [mundo x y z]");
                    return;
                }
                BossDefinition def = this.manager.getDefinition(args[2]);
                if (def == null) {
                    Messages.error(sender, "No existe el jefe '" + esc(args[2]) + "'.");
                    return;
                }
                int amount = args.length >= 4 ? parseInt(args[3], 1) : 1;
                amount = Math.max(1, Math.min(10, amount));
                org.bukkit.Location where;
                if (args.length >= 8) {
                    org.bukkit.World world = org.bukkit.Bukkit.getWorld(args[4]);
                    if (world == null) {
                        Messages.error(sender, "El mundo '" + esc(args[4]) + "' no está cargado.");
                        return;
                    }
                    try {
                        where = new org.bukkit.Location(world, Double.parseDouble(args[5]), Double.parseDouble(args[6]), Double.parseDouble(args[7]));
                    } catch (NumberFormatException ex) {
                        Messages.error(sender, "Las coordenadas deben ser números.");
                        return;
                    }
                } else if (sender instanceof Player player) {
                    where = player.getLocation();
                } else {
                    Messages.error(sender, "Desde la consola indica la posición: /rst boss spawn <jefe> <cantidad> <mundo> <x> <y> <z>");
                    return;
                }
                for (int i = 0; i < amount; i++) {
                    this.manager.spawn(def, where);
                }
                Messages.success(sender, "Apareció <white>" + amount + "x " + def.id() + "</white>.");
            }
            case "killall" -> {
                String id = args.length >= 3 ? args[2] : null;
                int removed = this.manager.killAll(id);
                Messages.success(sender, "Jefes eliminados: <white>" + removed + "</white>.");
            }
            case "info" -> {
                if (args.length < 3) {
                    Messages.error(sender, "Uso: /rst boss info <jefe>");
                    return;
                }
                BossDefinition def = this.manager.getDefinition(args[2]);
                if (def == null) {
                    Messages.error(sender, "No existe el jefe '" + esc(args[2]) + "'.");
                    return;
                }
                Messages.info(sender, "<gold>" + def.id() + "</gold> <dark_gray>(" + def.file() + ")");
                Messages.sendRaw(sender, "<gray> Entidad: <white>" + def.entityType().getKey().getKey()
                    + " <gray>Modelo: <white>" + (def.model() == null ? "ninguno" : esc(def.model())));
                Messages.sendRaw(sender, "<gray> Vida: <white>" + (int) def.health() + " <gray>Daño: <white>" + def.damage()
                    + " <gray>Armadura: <white>" + def.armor() + " <gray>Velocidad: <white>" + def.speed());
                Messages.sendRaw(sender, "<gray> Fases: <white>" + def.phases().size() + " <gray>Habilidades: <white>" + def.skillCount()
                    + " <gray>Drops: <white>" + def.drops().size() + " <gray>XP: <white>" + def.xp());
                for (BossInstance live : this.manager.getInstances()) {
                    if (live.getDefinition() == def && live.isActive()) {
                        Messages.sendRaw(sender, "<gray> Vivo en <white>" + live.describeLocation() + "</white> <gray>("
                            + (int) Math.ceil(live.healthPercent()) + "%, fase " + live.getPhaseName() + ")");
                    }
                }
            }
            case "reload" -> {
                this.manager.loadDefinitions();
                int errors = this.manager.getLoadErrors().size();
                Messages.success(sender, "Jefes recargados: <white>" + this.manager.getDefinitions().size() + "</white>"
                    + (errors > 0 ? " <" + "#FF9D9D" + ">(" + errors + " avisos, usa /rst boss errors)" : "") + ".");
            }
            case "errors" -> {
                List<String> errors = this.manager.getLoadErrors();
                if (errors.isEmpty()) {
                    Messages.success(sender, "Los jefes se cargaron sin avisos.");
                    return;
                }
                Messages.error(sender, errors.size() + " avisos al cargar los jefes:");
                errors.stream().limit(20).forEach(e -> Messages.sendRaw(sender, "<gray> - <white>" + esc(e)));
                if (errors.size() > 20) {
                    Messages.sendRaw(sender, "<gray> ... y " + (errors.size() - 20) + " más en la consola.");
                }
            }
            case "spawner" -> this.spawner(sender, args);
            default -> this.help(sender);
        }
    }

    private void spawner(CommandSender sender, String[] args) {
        if (args.length < 3) {
            Messages.error(sender, "Uso: /rst boss spawner <create|remove|list|tp>");
            return;
        }
        switch (args[2].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (!(sender instanceof Player player)) {
                    Messages.error(sender, "Este comando requiere un jugador.");
                    return;
                }
                if (args.length < 5) {
                    Messages.error(sender, "Uso: /rst boss spawner create <id> <jefe> [segundos-reaparición] [rango-activación]");
                    return;
                }
                int respawn = args.length >= 6 ? parseInt(args[5], 300) : 300;
                double range = args.length >= 7 ? parseInt(args[6], 48) : 48;
                try {
                    BossSpawner s = this.manager.createSpawner(args[3], args[4], player.getLocation(), respawn, range);
                    Messages.success(sender, "Spawner <white>" + s.id() + "</white> creado para <white>" + s.bossId()
                        + "</white>. Reaparece cada " + s.respawnSeconds() + "s.");
                } catch (IllegalArgumentException ex) {
                    Messages.error(sender, esc(ex.getMessage()));
                }
            }
            case "remove" -> {
                if (args.length < 4) {
                    Messages.error(sender, "Uso: /rst boss spawner remove <id>");
                    return;
                }
                if (this.manager.removeSpawner(args[3])) {
                    Messages.success(sender, "Spawner eliminado.");
                } else {
                    Messages.error(sender, "No existe ese spawner.");
                }
            }
            case "list" -> {
                if (this.manager.getSpawners().isEmpty()) {
                    Messages.info(sender, "No hay spawners.");
                    return;
                }
                Messages.info(sender, "Spawners:");
                for (BossSpawner s : this.manager.getSpawners()) {
                    var l = s.location();
                    Messages.sendRaw(sender, "<gray> - <gold>" + s.id() + "</gold> <white>" + s.bossId() + " <gray>en <white>"
                        + l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()
                        + " <gray>(" + this.manager.describe(s) + ")");
                }
            }
            case "tp" -> {
                if (!(sender instanceof Player player) || args.length < 4) {
                    Messages.error(sender, "Uso (en el juego): /rst boss spawner tp <id>");
                    return;
                }
                BossSpawner s = this.manager.getSpawner(args[3]);
                if (s == null) {
                    Messages.error(sender, "No existe ese spawner.");
                } else {
                    player.teleport(s.location());
                }
            }
            default -> Messages.error(sender, "Uso: /rst boss spawner <create|remove|list|tp>");
        }
    }

    private void help(CommandSender sender) {
        Messages.info(sender, "Jefes:");
        for (String line : List.of(
            "/rst boss list",
            "/rst boss spawn <jefe> [cantidad]",
            "/rst boss killall [jefe]",
            "/rst boss info <jefe>",
            "/rst boss reload",
            "/rst boss errors",
            "/rst boss spawner create <id> <jefe> [segundos] [rango]",
            "/rst boss spawner remove|tp <id>",
            "/rst boss spawner list")) {
            Messages.sendRaw(sender, "<gray> - <white>" + esc(line));
        }
    }

    /** Autocompletado; args[0] es "boss". */
    public List<String> complete(String[] args) {
        List<String> bosses = this.manager.getDefinitions().stream().map(BossDefinition::id).toList();
        List<String> spawners = this.manager.getSpawners().stream().map(BossSpawner::id).toList();
        List<String> options = new ArrayList<>();
        if (args.length == 2) {
            options.addAll(SUBS);
        } else if (args.length == 3) {
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "spawn", "killall", "info" -> options.addAll(bosses);
                case "spawner" -> options.addAll(SPAWNER_SUBS);
                default -> { }
            }
        } else if (args.length == 4 && args[1].equalsIgnoreCase("spawner")
            && List.of("remove", "tp").contains(args[2].toLowerCase(Locale.ROOT))) {
            options.addAll(spawners);
        } else if (args.length == 5 && args[1].equalsIgnoreCase("spawner") && args[2].equalsIgnoreCase("create")) {
            options.addAll(bosses);
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    private static int parseInt(String raw, int def) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    private static String esc(String raw) {
        return net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(raw == null ? "" : raw);
    }
}
