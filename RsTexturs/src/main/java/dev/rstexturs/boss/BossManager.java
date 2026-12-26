package dev.rstexturs.boss;

import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.config.Messages;
import dev.rstexturs.config.PluginConfig;
import dev.rstexturs.model.ModelRegistry;
import dev.rstexturs.npc.NpcInstance;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Carga los jefes de bosses/*.yml, los hace aparecer, los actualiza cada tick y gestiona los spawners. */
public final class BossManager {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final ModelRegistry models;
    private final NamespacedKey keyBoss;
    private final NamespacedKey keyMinion;
    private final NamespacedKey keyProjectile;
    private final NamespacedKey keyProjectileDamage;
    private final Map<String, BossDefinition> definitions = new LinkedHashMap<>();
    private final Map<UUID, BossInstance> instances = new ConcurrentHashMap<>();
    private final Map<String, BossSpawner> spawners = new LinkedHashMap<>();
    private final List<String> loadErrors = new ArrayList<>();
    private BukkitTask task;
    private long tick;

    public BossManager(JavaPlugin plugin, PluginConfig config, ModelRegistry models) {
        this.plugin = plugin;
        this.config = config;
        this.models = models;
        this.keyBoss = new NamespacedKey(plugin, "boss");
        this.keyMinion = new NamespacedKey(plugin, "boss_minion");
        this.keyProjectile = new NamespacedKey(plugin, "boss_projectile");
        this.keyProjectileDamage = new NamespacedKey(plugin, "boss_projectile_damage");
    }

    JavaPlugin plugin() {
        return this.plugin;
    }

    int sampleTicks() {
        return this.config.getSampleIntervalTicks();
    }

    NamespacedKey keyProjectile() {
        return this.keyProjectile;
    }

    NamespacedKey keyProjectileDamage() {
        return this.keyProjectileDamage;
    }

    NamespacedKey keyMinion() {
        return this.keyMinion;
    }

    NamespacedKey keyBoss() {
        return this.keyBoss;
    }

    // ---------------------------------------------------------------- carga

    public File getBossesDir() {
        return new File(this.plugin.getDataFolder(), "bosses");
    }

    /** Lee todos los .yml de bosses/. Los jefes vivos siguen con su definición anterior. */
    public void loadDefinitions() {
        File dir = this.getBossesDir();
        if (!dir.exists()) {
            dir.mkdirs();
            this.plugin.saveResource("bosses/ejemplo.yml", false);
        }
        this.definitions.clear();
        this.loadErrors.clear();
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml") || name.toLowerCase(Locale.ROOT).endsWith(".yaml"));
        if (files != null) {
            java.util.Arrays.sort(files);
            for (File file : files) {
                YamlConfiguration yml = new YamlConfiguration();
                try {
                    yml.load(file);
                } catch (Exception ex) {
                    this.loadErrors.add(file.getName() + ": el yml no es válido: " + ex.getMessage());
                    continue;
                }
                for (String id : yml.getKeys(false)) {
                    ConfigurationSection section = yml.getConfigurationSection(id);
                    if (section == null) {
                        continue;
                    }
                    String key = id.toLowerCase(Locale.ROOT);
                    if (!key.matches("[a-z0-9_\\-]{1,48}")) {
                        this.loadErrors.add(file.getName() + "." + id + ": el id solo puede tener letras, números, - y _");
                        continue;
                    }
                    if (this.definitions.containsKey(key)) {
                        this.loadErrors.add(file.getName() + "." + id + ": ya existe un jefe con ese id en " + this.definitions.get(key).file());
                        continue;
                    }
                    BossDefinition def = BossDefinition.parse(key, file.getName(), Params.of(section, file.getName() + "." + id, this.loadErrors));
                    if (def != null) {
                        this.definitions.put(key, def);
                    }
                }
            }
        }
        for (BossDefinition def : this.definitions.values()) {
            if (def.model() != null && this.models.resolveModelFile(def.model()) == null) {
                this.loadErrors.add(def.file() + "." + def.id() + ": el modelo '" + def.model() + "' no está en models/; se verá como un mob normal");
            }
        }
        for (String error : this.loadErrors) {
            this.plugin.getLogger().warning("[Jefes] " + error);
        }
        this.plugin.getLogger().info("[Jefes] " + this.definitions.size() + " jefes cargados" + (this.loadErrors.isEmpty() ? "." : ", " + this.loadErrors.size() + " avisos."));
    }

    public Collection<BossDefinition> getDefinitions() {
        return this.definitions.values();
    }

    public BossDefinition getDefinition(String id) {
        return id == null ? null : this.definitions.get(id.toLowerCase(Locale.ROOT));
    }

    public List<String> getLoadErrors() {
        return List.copyOf(this.loadErrors);
    }

    public Collection<BossInstance> getInstances() {
        return List.copyOf(this.instances.values());
    }

    public long countAlive(String bossId) {
        return this.instances.values().stream().filter(i -> i.isActive() && i.getDefinition().id().equals(bossId)).count();
    }

    // ---------------------------------------------------------------- ciclo

    public void start() {
        this.stop();
        this.cleanupStray();
        this.task = Bukkit.getScheduler().runTaskTimer(this.plugin, this::tickAll, 1L, 1L);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    public void shutdown() {
        this.stop();
        this.killAll(null);
        this.saveSpawners();
    }

    private void tickAll() {
        this.tick++;
        for (BossInstance instance : List.copyOf(this.instances.values())) {
            try {
                instance.tick(this.tick);
            } catch (RuntimeException ex) {
                this.plugin.getLogger().warning("[Jefes] Error actualizando " + instance.getDefinition().id() + ": " + ex);
            }
        }
        if (this.tick % 20 == 0) {
            this.tickSpawners();
        }
    }

    // ---------------------------------------------------------------- aparición

    public BossInstance spawn(BossDefinition def, Location location) {
        return this.spawn(def, location, null, null);
    }

    BossInstance spawn(BossDefinition def, Location location, BossInstance owner, String spawnerId) {
        if (location.getWorld() == null) {
            throw new IllegalArgumentException("El mundo no está cargado.");
        }
        @SuppressWarnings("unchecked")
        Class<? extends Mob> type = (Class<? extends Mob>) def.entityType().getEntityClass();
        boolean[] hasModel = {false};
        BakedModel baked = null;
        if (def.model() != null) {
            try {
                baked = this.models.loadOrGetModel(def.model());
                hasModel[0] = true;
            } catch (Exception ex) {
                this.plugin.getLogger().warning("[Jefes] " + def.id() + ": no se pudo cargar el modelo '" + def.model() + "': " + ex.getMessage());
            }
        }

        Mob mob = location.getWorld().spawn(location, type, CreatureSpawnEvent.SpawnReason.CUSTOM, m -> this.configure(m, def, hasModel[0]));
        NpcInstance model = null;
        if (baked != null) {
            model = new NpcInstance("boss-" + mob.getUniqueId(), def.model(), baked, mob.getLocation(), mob.getLocation().getYaw(), def.modelScale(), def.viewDistance());
            model.setHitboxEnabled(false);
        }
        BossInstance instance = new BossInstance(this, def, mob, model, owner, spawnerId, this.tick);
        this.instances.put(mob.getUniqueId(), instance);
        if (owner != null) {
            mob.getPersistentDataContainer().set(this.keyMinion, PersistentDataType.STRING, owner.getEntity().getUniqueId().toString());
        }
        instance.onSpawned();
        return instance;
    }

    @SuppressWarnings("deprecation") // setRemoveWhenFarAway: obsoleto en 26.3 pero sin reemplazo que exista en 1.21.9
    private void configure(Mob mob, BossDefinition def, boolean hasModel) {
        BossAttributes.set(mob, Attribute.MAX_HEALTH, def.health());
        mob.setHealth(def.health());
        BossAttributes.set(mob, Attribute.ATTACK_DAMAGE, def.damage());
        BossAttributes.set(mob, Attribute.ARMOR, def.armor());
        BossAttributes.set(mob, Attribute.MOVEMENT_SPEED, def.speed());
        BossAttributes.set(mob, Attribute.FOLLOW_RANGE, def.followRange());
        BossAttributes.set(mob, Attribute.KNOCKBACK_RESISTANCE, def.knockbackResistance());
        BossAttributes.set(mob, Attribute.SCALE, def.hitboxScale());
        BossAttributes.set(mob, Attribute.SPAWN_REINFORCEMENTS, 0);
        // No se guardan en el mundo: si el chunk se descarga o el servidor se reinicia, desaparecen y los spawners los recrean.
        mob.setPersistent(false);
        mob.setRemoveWhenFarAway(false);
        mob.setCanPickupItems(false);
        mob.setSilent(def.silent());
        if (hasModel) {
            mob.setInvisible(true);
            EntityEquipment equipment = mob.getEquipment();
            if (equipment != null) {
                equipment.clear();
            }
        }
        if (mob instanceof Ageable ageable) {
            ageable.setAdult();
        }
        if (mob instanceof Zombie zombie) {
            zombie.setShouldBurnInDay(false);
        }
        if (mob instanceof AbstractSkeleton skeleton) {
            skeleton.setShouldBurnInDay(false);
        }
        if (mob instanceof Phantom phantom) {
            phantom.setShouldBurnInDay(false);
        }
        if (mob instanceof PiglinAbstract piglin) {
            piglin.setImmuneToZombification(true);
        }
        if (mob instanceof Hoglin hoglin) {
            hoglin.setImmuneToZombification(true);
        }
        mob.getPersistentDataContainer().set(this.keyBoss, PersistentDataType.STRING, def.id());
    }

    void spawnMinionBoss(String bossId, Location location, BossInstance owner) {
        BossDefinition def = this.getDefinition(bossId);
        if (def == null) {
            this.plugin.getLogger().warning("[Jefes] summon: el jefe '" + bossId + "' no existe.");
            return;
        }
        BossInstance minion = this.spawn(def, location, owner, null);
        owner.getMinions().add(minion.getEntity().getUniqueId());
    }

    void spawnMinion(EntityType type, Location location, BossInstance owner) {
        Entity entity = location.getWorld().spawnEntity(location, type, CreatureSpawnEvent.SpawnReason.CUSTOM);
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(this.keyMinion, PersistentDataType.STRING, owner.getEntity().getUniqueId().toString());
        if (entity instanceof Mob mob && owner.getEntity().getTarget() != null) {
            mob.setTarget(owner.getEntity().getTarget());
        }
        owner.getMinions().add(entity.getUniqueId());
    }

    void removeMinionsOf(BossInstance owner) {
        for (UUID id : List.copyOf(owner.getMinions())) {
            BossInstance boss = this.instances.get(id);
            if (boss != null) {
                this.remove(boss);
            } else {
                Entity entity = Bukkit.getEntity(id);
                if (entity != null) {
                    entity.remove();
                }
            }
        }
        owner.getMinions().clear();
    }

    /** Quita un jefe del mundo. Si estaba en un spawner, programa la reaparición. */
    void remove(BossInstance instance) {
        boolean killed = instance.wasKilled();
        instance.destroy();
        this.instances.remove(instance.getEntity().getUniqueId());
        if (instance.getOwner() != null) {
            instance.getOwner().getMinions().remove(instance.getEntity().getUniqueId());
        }
        if (instance.getSpawnerId() != null) {
            BossSpawner spawner = this.spawners.get(instance.getSpawnerId());
            if (spawner != null && instance.getEntity().getUniqueId().equals(spawner.current)) {
                spawner.current = null;
                spawner.nextSpawnMillis = killed ? System.currentTimeMillis() + spawner.respawnSeconds() * 1000L : 0L;
                this.saveSpawners();
            }
        }
    }

    /** Elimina sin botín los jefes vivos (todos, o solo los de un id). Devuelve cuántos quitó. */
    public int killAll(String bossId) {
        int count = 0;
        for (BossInstance instance : List.copyOf(this.instances.values())) {
            if (bossId == null || instance.getDefinition().id().equalsIgnoreCase(bossId)) {
                this.removeMinionsOf(instance);
                this.remove(instance);
                count++;
            }
        }
        return count;
    }

    /** Quita entidades de jefes que no controla este plugin (por ejemplo tras un cierre inesperado). */
    void cleanupStray() {
        for (World world : Bukkit.getWorlds()) {
            for (LivingEntity entity : world.getLivingEntities()) {
                this.removeIfStray(entity);
            }
        }
    }

    void removeIfStray(Entity entity) {
        if ((entity.getPersistentDataContainer().has(this.keyBoss) || entity.getPersistentDataContainer().has(this.keyMinion))
            && !this.instances.containsKey(entity.getUniqueId()) && !this.isTrackedMinion(entity)) {
            entity.remove();
        }
    }

    private boolean isTrackedMinion(Entity entity) {
        String owner = entity.getPersistentDataContainer().get(this.keyMinion, PersistentDataType.STRING);
        if (owner == null) {
            return false;
        }
        try {
            BossInstance boss = this.instances.get(UUID.fromString(owner));
            return boss != null && boss.getMinions().contains(entity.getUniqueId());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public BossInstance findByEntity(Entity entity) {
        return entity == null ? null : this.instances.get(entity.getUniqueId());
    }

    /** El jefe al que pertenece una entidad: el propio jefe, uno de sus esbirros o un proyectil suyo. */
    BossInstance findOwner(Entity entity) {
        if (entity == null) {
            return null;
        }
        BossInstance direct = this.instances.get(entity.getUniqueId());
        if (direct != null) {
            return direct.getOwner() != null ? direct.getOwner() : direct;
        }
        String owner = entity.getPersistentDataContainer().get(this.keyMinion, PersistentDataType.STRING);
        if (owner == null) {
            owner = entity.getPersistentDataContainer().get(this.keyProjectile, PersistentDataType.STRING);
        }
        if (owner == null) {
            return null;
        }
        try {
            BossInstance boss = this.instances.get(UUID.fromString(owner));
            return boss == null ? null : (boss.getOwner() != null ? boss.getOwner() : boss);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    ItemStack buildDrop(BossDefinition.Drop drop, BossInstance boss) {
        int amount = drop.min() >= drop.max() ? drop.min() : ThreadLocalRandom.current().nextInt(drop.min(), drop.max() + 1);
        ItemStack item = new ItemStack(drop.material(), Math.min(amount, drop.material().getMaxStackSize()));
        if (drop.name() != null || !drop.lore().isEmpty()) {
            ItemMeta meta = item.getItemMeta();
            if (drop.name() != null) {
                meta.displayName(dev.rstexturs.gui.Items.text(boss.placeholders(drop.name(), null)));
            }
            if (!drop.lore().isEmpty()) {
                meta.lore(drop.lore().stream().map(l -> dev.rstexturs.gui.Items.text(boss.placeholders(l, null))).toList());
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    void forgetPlayer(Player player) {
        for (BossInstance instance : this.instances.values()) {
            instance.forgetPlayer(player);
        }
    }

    // ---------------------------------------------------------------- spawners

    private File spawnersFile() {
        return new File(this.plugin.getDataFolder(), "spawners.yml");
    }

    public void loadSpawners() {
        this.spawners.clear();
        File file = this.spawnersFile();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String id : yml.getKeys(false)) {
            ConfigurationSection s = yml.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            World world = Bukkit.getWorld(s.getString("world", ""));
            if (world == null) {
                this.plugin.getLogger().warning("[Jefes] El spawner '" + id + "' está en un mundo no cargado (" + s.getString("world") + "); se ignora.");
                continue;
            }
            Location loc = new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"), 0);
            this.spawners.put(id.toLowerCase(Locale.ROOT), new BossSpawner(id.toLowerCase(Locale.ROOT), s.getString("boss", ""), loc,
                Math.max(1, s.getInt("respawn-seconds", 300)), Math.max(4, s.getDouble("activation-range", 48)), s.getLong("next-spawn", 0)));
        }
    }

    public void saveSpawners() {
        YamlConfiguration yml = new YamlConfiguration();
        for (BossSpawner s : this.spawners.values()) {
            Location l = s.location();
            yml.set(s.id() + ".boss", s.bossId());
            yml.set(s.id() + ".world", l.getWorld().getName());
            yml.set(s.id() + ".x", l.getX());
            yml.set(s.id() + ".y", l.getY());
            yml.set(s.id() + ".z", l.getZ());
            yml.set(s.id() + ".yaw", l.getYaw());
            yml.set(s.id() + ".respawn-seconds", s.respawnSeconds());
            yml.set(s.id() + ".activation-range", s.activationRange());
            yml.set(s.id() + ".next-spawn", s.nextSpawnMillis);
        }
        try {
            yml.save(this.spawnersFile());
        } catch (IOException ex) {
            this.plugin.getLogger().warning("[Jefes] No se pudo guardar spawners.yml: " + ex.getMessage());
        }
    }

    public Collection<BossSpawner> getSpawners() {
        return List.copyOf(this.spawners.values());
    }

    public BossSpawner getSpawner(String id) {
        return id == null ? null : this.spawners.get(id.toLowerCase(Locale.ROOT));
    }

    public BossSpawner createSpawner(String id, String bossId, Location location, int respawnSeconds, double activationRange) {
        String key = id.toLowerCase(Locale.ROOT);
        if (!key.matches("[a-z0-9_\\-]{1,32}")) {
            throw new IllegalArgumentException("Id no válido. Usa solo letras, números, - y _ (máx. 32).");
        }
        if (this.spawners.containsKey(key)) {
            throw new IllegalArgumentException("Ya existe un spawner con ese id.");
        }
        if (this.getDefinition(bossId) == null) {
            throw new IllegalArgumentException("No existe el jefe '" + bossId + "'.");
        }
        BossSpawner spawner = new BossSpawner(key, bossId.toLowerCase(Locale.ROOT), location, Math.max(1, respawnSeconds), Math.max(4, activationRange), 0L);
        this.spawners.put(key, spawner);
        this.saveSpawners();
        return spawner;
    }

    public boolean removeSpawner(String id) {
        BossSpawner spawner = this.spawners.remove(id.toLowerCase(Locale.ROOT));
        if (spawner == null) {
            return false;
        }
        if (spawner.current != null) {
            BossInstance live = this.instances.get(spawner.current);
            if (live != null) {
                this.removeMinionsOf(live);
                this.remove(live);
            }
        }
        this.saveSpawners();
        return true;
    }

    private void tickSpawners() {
        long now = System.currentTimeMillis();
        for (BossSpawner spawner : this.spawners.values()) {
            if (spawner.current != null || now < spawner.nextSpawnMillis) {
                continue;
            }
            Location loc = spawner.location();
            World world = loc.getWorld();
            if (world == null || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                continue;
            }
            double r2 = spawner.activationRange() * spawner.activationRange();
            boolean playerNear = world.getPlayers().stream().anyMatch(p -> p.getLocation().distanceSquared(loc) <= r2);
            BossDefinition def = this.getDefinition(spawner.bossId());
            if (!playerNear || def == null) {
                continue;
            }
            try {
                BossInstance instance = this.spawn(def, loc, null, spawner.id());
                spawner.current = instance.getEntity().getUniqueId();
            } catch (RuntimeException ex) {
                spawner.nextSpawnMillis = now + 30_000L;
                this.plugin.getLogger().warning("[Jefes] El spawner '" + spawner.id() + "' no pudo hacer aparecer a " + def.id() + ": " + ex.getMessage());
            }
        }
    }

    /** Texto corto con el estado de un spawner, para la GUI y /rst boss spawner list. */
    public String describe(BossSpawner spawner) {
        if (spawner.hasLiveBoss()) {
            return "vivo";
        }
        long left = spawner.secondsLeft();
        return left > 0 ? "reaparece en " + left + "s" : "esperando jugadores cerca";
    }

    static void broadcast(BossInstance boss, String line, double range) {
        for (Player p : Targeter.nearbyPlayers(boss, range)) {
            p.sendMessage(Messages.parse(boss.placeholders(line, p)));
        }
    }
}
