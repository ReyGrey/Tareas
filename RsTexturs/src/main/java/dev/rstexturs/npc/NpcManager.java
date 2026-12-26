package dev.rstexturs.npc;

import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.config.PluginConfig;
import dev.rstexturs.model.ModelRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class NpcManager {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final ModelRegistry modelRegistry;
    private final File npcsFile;
    private final Map<String, NpcInstance> npcs = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> unloadedSections = new LinkedHashMap<>();

    public NpcManager(JavaPlugin plugin, PluginConfig config, ModelRegistry modelRegistry) {
        this.plugin = plugin;
        this.config = config;
        this.modelRegistry = modelRegistry;
        File cacheDir = new File(plugin.getDataFolder(), "cache");
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            plugin.getLogger().warning("Could not create NPC cache directory: " + cacheDir);
        }

        this.npcsFile = new File(cacheDir, "npc.yml");
        this.migrateLegacyNpcFile();
    }

    private void migrateLegacyNpcFile() {
        File legacyFile = new File(this.plugin.getDataFolder(), "npcs.yml");
        if (legacyFile.isFile()) {
            ConfigurationSection cachedNpcs = this.npcsFile.isFile()
                ? YamlConfiguration.loadConfiguration(this.npcsFile).getConfigurationSection("npcs")
                : null;
            boolean cacheHasNpcs = cachedNpcs != null && !cachedNpcs.getKeys(false).isEmpty();
            ConfigurationSection legacyNpcs = YamlConfiguration.loadConfiguration(legacyFile).getConfigurationSection("npcs");
            boolean legacyHasNpcs = legacyNpcs != null && !legacyNpcs.getKeys(false).isEmpty();
            if (!cacheHasNpcs && legacyHasNpcs) {
                try {
                    Files.copy(legacyFile.toPath(), this.npcsFile.toPath(), StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
                    this.plugin.getLogger().info("Migrated saved NPCs from npcs.yml to cache/npc.yml.");
                } catch (IOException ex) {
                    this.plugin.getLogger().warning("Could not migrate npcs.yml: " + ex.getMessage());
                }
            }
        }
    }

    public Collection<NpcInstance> getNpcs() {
        return this.npcs.values();
    }

    public List<String> getNpcIds() {
        return this.npcs.values().stream().map(NpcInstance::getId).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public NpcInstance getNpc(String id) {
        return id == null ? null : this.npcs.get(id.toLowerCase(Locale.ROOT));
    }

    public NpcInstance findByEntityId(int entityId) {
        for (NpcInstance npc : this.npcs.values()) {
            if (npc.matchesEntityId(entityId)) {
                return npc;
            }
        }

        return null;
    }

    public NpcInstance createNpc(String id, String modelName, Location location) throws Exception {
        String key = id.toLowerCase(Locale.ROOT);
        if (this.npcs.containsKey(key)) {
            throw new IllegalArgumentException("An NPC with id '" + id + "' already exists.");
        }

        BakedModel model = this.modelRegistry.loadOrGetModel(modelName);
        NpcInstance npc = new NpcInstance(id, modelName, model, location, location.getYaw(), 1.0F, this.config.getDefaultViewDistance());
        String defaultIdle = model.findDefaultIdleAnimationName();
        if (defaultIdle != null) {
            npc.setIdleAnimationName(defaultIdle);
        }

        this.npcs.put(key, npc);
        this.refreshVisibilityForAllPlayers(npc);
        this.saveAll();
        return npc;
    }

    public NpcInstance createPlayerNpc(String id, Location location) {
        String key = id.toLowerCase(Locale.ROOT);
        if (this.npcs.containsKey(key)) {
            throw new IllegalArgumentException("Ya existe un NPC con id '" + id + "'.");
        }

        NpcInstance npc = NpcInstance.createPlayer(id, location, location.getYaw(), this.config.getDefaultViewDistance());
        this.npcs.put(key, npc);
        this.refreshVisibilityForAllPlayers(npc);
        this.saveAll();
        return npc;
    }

    public boolean deleteNpc(String id) {
        NpcInstance removed = this.npcs.remove(id.toLowerCase(Locale.ROOT));
        if (removed == null) {
            return false;
        }

        removed.destroyForAll();
        this.saveAll();
        return true;
    }

    public boolean renameNpc(String id, String newId) {
        NpcInstance npc = this.npcs.get(id.toLowerCase(Locale.ROOT));
        if (npc == null) {
            return false;
        }

        String newKey = newId.toLowerCase(Locale.ROOT);
        if (!newKey.equals(id.toLowerCase(Locale.ROOT)) && this.npcs.containsKey(newKey)) {
            throw new IllegalArgumentException("Ya existe un NPC con id '" + newId + "'.");
        }

        this.npcs.remove(id.toLowerCase(Locale.ROOT));
        npc.setId(newId);
        npc.setDisplayName(newId);
        this.npcs.put(newKey, npc);
        this.saveAll();
        return true;
    }

    public void refreshModelNpcs(String modelName) {
        BakedModel updated = this.modelRegistry.getLoadedModel(modelName);
        if (updated != null) {
            for (NpcInstance npc : this.npcs.values()) {
                if (npc.getModelName() != null && npc.getModelName().equalsIgnoreCase(modelName)) {
                    this.applyModel(npc, npc.getModelName(), updated);
                }
            }
        }
    }

    public void refreshAllModelNpcs() {
        for (NpcInstance npc : this.npcs.values()) {
            String modelName = npc.getModelName();
            if (modelName != null && !modelName.isBlank()) {
                BakedModel updated = this.modelRegistry.getLoadedModel(modelName);
                if (updated != null) {
                    this.applyModel(npc, modelName, updated);
                }
            }
        }
    }

    private void applyModel(NpcInstance npc, String modelName, BakedModel updated) {
        if (npc.getModel() == updated) {
            npc.refreshPartItems();
        } else {
            npc.setModel(modelName, updated);
        }
    }

    public void saveChanges() {
        this.saveAll();
    }

    public void applySkinProfile(NpcInstance npc, String playerName, Consumer<String> completion) {
        if (npc != null && npc.isPlayerNpc()) {
            Bukkit.createProfile(playerName)
                .update()
                .whenComplete(
                    (profile, error) -> Bukkit.getScheduler()
                        .runTask(
                            this.plugin,
                            () -> {
                                if (error == null && profile != null && !profile.getProperties().isEmpty()) {
                                    List<TextureProperty> properties = profile.getProperties()
                                        .stream()
                                        .filter(p -> "textures".equalsIgnoreCase(p.getName()))
                                        .map(p -> new TextureProperty(p.getName(), p.getValue(), p.getSignature()))
                                        .toList();
                                    if (properties.isEmpty()) {
                                        if (completion != null) {
                                            completion.accept("Ese perfil no tiene una textura de skin.");
                                        }
                                    } else {
                                        npc.setSkin(playerName, properties);
                                        this.saveAll();
                                        if (completion != null) {
                                            completion.accept(null);
                                        }
                                    }
                                } else {
                                    if (completion != null) {
                                        completion.accept("No se encontró una skin pública para '" + playerName + "'.");
                                    }
                                }
                            }
                        )
                );
        } else {
            if (completion != null) {
                completion.accept("La skin solo aplica a NPCs de jugador.");
            }
        }
    }

    public void reloadAllNpcs() {
        this.destroyAll();
        this.loadAll();
    }

    public void refreshVisibilityForPlayer(Player player) {
        for (NpcInstance npc : this.npcs.values()) {
            if (npc.isWithinViewDistance(player)) {
                npc.showTo(player);
            } else {
                npc.hideFrom(player);
            }
        }
    }

    public void refreshVisibilityForAllPlayers(NpcInstance npc) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (npc.isWithinViewDistance(player)) {
                npc.showTo(player);
            }
        }
    }

    public void hideAllFromPlayer(Player player) {
        for (NpcInstance npc : this.npcs.values()) {
            npc.hideFrom(player);
        }
    }

    public void destroyAll() {
        for (NpcInstance npc : this.npcs.values()) {
            npc.destroyForAll();
        }

        this.npcs.clear();
    }

    private void preserveUnloaded(String id, ConfigurationSection sec) {
        Map<String, Object> flat = new LinkedHashMap<>();

        for (Entry<String, Object> e : sec.getValues(true).entrySet()) {
            if (!(e.getValue() instanceof ConfigurationSection)) {
                flat.put(e.getKey(), e.getValue());
            }
        }

        this.unloadedSections.put(id, flat);
    }

    public void loadAll() {
        this.unloadedSections.clear();
        if (this.npcsFile.isFile()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(this.npcsFile);
            ConfigurationSection root = yml.getConfigurationSection("npcs");
            if (root != null) {
                int loaded = 0;

                for (String id : root.getKeys(false)) {
                    ConfigurationSection sec = root.getConfigurationSection(id);
                    if (sec != null) {
                        try {
                            String modelName = sec.getString("model", "");
                            String worldName = sec.getString("location.world");
                            World world = worldName != null ? Bukkit.getWorld(worldName) : null;
                            if (world == null) {
                                this.plugin
                                    .getLogger()
                                    .warning(
                                        "[NPCs] Skipping '"
                                            + id
                                            + "': world '"
                                            + worldName
                                            + "' is not loaded. Its data is kept; use /rstexturs reload once the world is available."
                                    );
                                this.preserveUnloaded(id, sec);
                            } else {
                                double x = sec.getDouble("location.x");
                                double y = sec.getDouble("location.y");
                                double z = sec.getDouble("location.z");
                                float yaw = (float)sec.getDouble("location.yaw", 0.0);
                                float scale = (float)sec.getDouble("scale", 1.0);
                                double viewDist = sec.getDouble("view-distance", this.config.getDefaultViewDistance());
                                NpcInstance npc;
                                if (modelName != null && !modelName.isBlank()) {
                                    BakedModel model = this.modelRegistry.loadOrGetModel(modelName);
                                    npc = new NpcInstance(id, modelName, model, new Location(world, x, y, z), yaw, scale, viewDist);
                                } else {
                                    npc = NpcInstance.createPlayer(id, new Location(world, x, y, z), yaw, viewDist);
                                }

                                npc.setDisplayName(sec.getString("display-name", id));
                                npc.setTurnToPlayerRadius(sec.getDouble("turn-to-player-radius", 0.0));
                                String skinName = sec.getString("skin", null);
                                if (skinName != null && npc.isPlayerNpc()) {
                                    this.applySkinProfile(npc, skinName, error -> {
                                        if (error != null) {
                                            this.plugin.getLogger().warning("[NPCs] Skin for '" + id + "': " + error);
                                        }
                                    });
                                }

                                boolean glowing = sec.getBoolean("glow.enabled", false);
                                int glowColor = sec.getInt("glow.color", 16777215);
                                if (glowing) {
                                    npc.setGlow(true, glowColor);
                                }

                                ConfigurationSection attributes = sec.getConfigurationSection("attributes");
                                if (attributes != null && npc.isPlayerNpc()) {
                                    for (String attribute : attributes.getKeys(false)) {
                                        String value = attributes.getString(attribute);
                                        if (value != null) {
                                            npc.setAttribute(attribute, value);
                                        }
                                    }
                                } else if (attributes != null) {
                                    for (String attribute : List.of("invisible", "on_fire", "silent")) {
                                        String value = attributes.getString(attribute);
                                        if (value != null) {
                                            npc.setAttribute(attribute, value);
                                        }
                                    }
                                }

                                ConfigurationSection equipment = sec.getConfigurationSection("equipment");
                                if (equipment != null && npc.isPlayerNpc()) {
                                    for (String slot : List.of("main_hand", "off_hand", "head", "chest", "legs", "feet")) {
                                        ItemStack item = equipment.getItemStack(slot);
                                        if (item != null && !item.getType().isAir()) {
                                            npc.setEquipmentItem(slot, item);
                                        }
                                    }
                                }

                                float hbW = (float)sec.getDouble("hitbox.width", npc.getHitbox().getWidth());
                                float hbH = (float)sec.getDouble("hitbox.height", npc.getHitbox().getHeight());
                                double hbOx = sec.getDouble("hitbox.offset-x", 0.0);
                                double hbOy = sec.getDouble("hitbox.offset-y", 0.0);
                                double hbOz = sec.getDouble("hitbox.offset-z", 0.0);
                                npc.getHitbox().setSize(hbW, hbH);
                                npc.getHitbox().setOffset(hbOx, hbOy, hbOz);
                                String idle = sec.getString("idle-animation", null);
                                if (idle != null && !idle.isBlank()) {
                                    npc.setIdleAnimationName(idle);
                                }

                                List<String> actions = sec.getStringList("actions");
                                npc.getActions().addAll(actions);
                                ConfigurationSection holo = sec.getConfigurationSection("hologram");
                                if (holo != null) {
                                    NpcHologramConfig hc = npc.getHologramConfig();
                                    hc.setLines(holo.getStringList("lines"));
                                    hc.setOffset(holo.getDouble("offset-x", 0.0), holo.getDouble("offset-y", 0.35), holo.getDouble("offset-z", 0.0));
                                    hc.setScale((float)holo.getDouble("scale", 1.0));
                                    hc.setBackgroundColorArgb(holo.getInt("background-argb", 1073741824));
                                    hc.setLineWidth(holo.getInt("line-width", 220));
                                    hc.setShadow(holo.getBoolean("shadow", true));
                                    hc.setSeeThrough(holo.getBoolean("see-through", false));

                                    try {
                                        hc.setBillboard(Billboard.valueOf(holo.getString("billboard", "CENTER").toUpperCase(Locale.ROOT)));
                                    } catch (IllegalArgumentException var40) {
                                    }

                                    try {
                                        hc.setAlignment(TextAlignment.valueOf(holo.getString("alignment", "CENTER").toUpperCase(Locale.ROOT)));
                                    } catch (IllegalArgumentException var39) {
                                    }
                                }

                                this.npcs.put(id.toLowerCase(Locale.ROOT), npc);
                                this.refreshVisibilityForAllPlayers(npc);
                                loaded++;
                            }
                        } catch (Exception ex) {
                            this.plugin
                                .getLogger()
                                .warning("[NPCs] Failed loading NPC '" + id + "': " + ex.getMessage() + " (its data is kept in cache/npc.yml)");
                            this.preserveUnloaded(id, sec);
                        }
                    }
                }

                this.plugin.getLogger().info("[NPCs] Loaded " + loaded + " NPCs.");
            }
        }
    }

    public synchronized void saveAll() {
        YamlConfiguration yml = new YamlConfiguration();

        for (NpcInstance npc : this.npcs.values()) {
            String base = "npcs." + npc.getId();
            Location loc = npc.getLocation();
            yml.set(base + ".model", npc.getModelName());
            yml.set(base + ".display-name", npc.getDisplayName());
            yml.set(base + ".skin", npc.getSkinName());
            if (loc.getWorld() != null) {
                yml.set(base + ".location.world", loc.getWorld().getName());
            }

            yml.set(base + ".location.x", loc.getX());
            yml.set(base + ".location.y", loc.getY());
            yml.set(base + ".location.z", loc.getZ());
            yml.set(base + ".location.yaw", (double)npc.getYaw());
            yml.set(base + ".scale", (double)npc.getScale());
            yml.set(base + ".view-distance", npc.getViewDistance());
            yml.set(base + ".turn-to-player-radius", npc.getTurnToPlayerRadius());
            yml.set(base + ".glow.enabled", npc.isGlowing());
            yml.set(base + ".glow.color", npc.getGlowColorRgb());
            yml.set(base + ".hitbox.width", (double)npc.getHitbox().getWidth());
            yml.set(base + ".hitbox.height", (double)npc.getHitbox().getHeight());
            yml.set(base + ".hitbox.offset-x", npc.getHitbox().getOffsetX());
            yml.set(base + ".hitbox.offset-y", npc.getHitbox().getOffsetY());
            yml.set(base + ".hitbox.offset-z", npc.getHitbox().getOffsetZ());
            yml.set(base + ".idle-animation", npc.getIdleAnimationName());
            yml.set(base + ".actions", npc.getActions());

            for (Entry<String, String> attribute : npc.getAttributes().entrySet()) {
                yml.set(base + ".attributes." + attribute.getKey(), attribute.getValue());
            }

            for (Entry<String, ItemStack> item : npc.getEquipmentSnapshot().entrySet()) {
                yml.set(base + ".equipment." + item.getKey(), item.getValue());
            }

            NpcHologramConfig hc = npc.getHologramConfig();
            yml.set(base + ".hologram.lines", hc.getLines());
            yml.set(base + ".hologram.offset-x", hc.getOffsetX());
            yml.set(base + ".hologram.offset-y", hc.getOffsetY());
            yml.set(base + ".hologram.offset-z", hc.getOffsetZ());
            yml.set(base + ".hologram.scale", (double)hc.getScale());
            yml.set(base + ".hologram.billboard", hc.getBillboard().name());
            yml.set(base + ".hologram.background-argb", hc.getBackgroundColorArgb());
            yml.set(base + ".hologram.line-width", hc.getLineWidth());
            yml.set(base + ".hologram.shadow", hc.isShadow());
            yml.set(base + ".hologram.see-through", hc.isSeeThrough());
            yml.set(base + ".hologram.alignment", hc.getAlignment().name());
        }

        for (Entry<String, Map<String, Object>> unloaded : this.unloadedSections.entrySet()) {
            if (!this.npcs.containsKey(unloaded.getKey().toLowerCase(Locale.ROOT))) {
                for (Entry<String, Object> value : unloaded.getValue().entrySet()) {
                    yml.set("npcs." + unloaded.getKey() + "." + value.getKey(), value.getValue());
                }
            }
        }

        try {
            File parent = this.npcsFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Could not create " + parent);
            }

            File tempFile = new File(parent, this.npcsFile.getName() + ".tmp");
            Files.writeString(tempFile.toPath(), yml.saveToString(), StandardCharsets.UTF_8);

            try {
                Files.move(tempFile.toPath(), this.npcsFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile.toPath(), this.npcsFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            this.plugin.getLogger().warning("Failed saving cache/npc.yml: " + e.getMessage());
        }
    }
}
