package dev.rstexturs.bake;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class SkinCache {
    private final File cacheFile;
    private final File skinsDir;
    private final Logger logger;
    private final Map<String, SkinCache.CachedTexture> entries = new ConcurrentHashMap<>();

    public SkinCache(File dataFolder, Logger logger) {
        File cacheDir = new File(dataFolder, "cache");
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }

        this.skinsDir = new File(cacheDir, "skins");
        if (!this.skinsDir.exists()) {
            this.skinsDir.mkdirs();
        }

        this.cacheFile = new File(cacheDir, "textures.yml");
        this.logger = logger;
        this.load();
    }

    public synchronized void load() {
        this.entries.clear();
        if (this.cacheFile.isFile()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(this.cacheFile);
            ConfigurationSection sec = yml.getConfigurationSection("textures");
            if (sec != null) {
                for (String hash : sec.getKeys(false)) {
                    String value = sec.getString(hash + ".value", "");
                    String signature = sec.getString(hash + ".signature", "");
                    String url = sec.getString(hash + ".url", "");
                    if (!value.isBlank() || !url.isBlank()) {
                        this.entries.put(hash, new SkinCache.CachedTexture(value, signature, url));
                    }
                }
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration yml = new YamlConfiguration();

        for (Entry<String, SkinCache.CachedTexture> e : this.entries.entrySet()) {
            String base = "textures." + e.getKey();
            yml.set(base + ".value", e.getValue().value());
            yml.set(base + ".signature", e.getValue().signature());
            yml.set(base + ".url", e.getValue().url());
        }

        try {
            File parent = this.cacheFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Could not create " + parent);
            }

            File tempFile = new File(parent, this.cacheFile.getName() + ".tmp");
            Files.writeString(tempFile.toPath(), yml.saveToString(), StandardCharsets.UTF_8);

            try {
                Files.move(tempFile.toPath(), this.cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile.toPath(), this.cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            this.logger.warning("Failed to save texture cache: " + e.getMessage());
        }
    }

    public synchronized int retainOnly(Set<String> activeHashes) {
        Set<String> active = activeHashes == null ? Set.of() : Set.copyOf(activeHashes);
        int before = this.entries.size();
        this.entries.keySet().removeIf(hashx -> !active.contains(hashx));
        int removedEntries = before - this.entries.size();
        int removedPngs = 0;
        File[] snapshots = this.skinsDir.listFiles((dir, namex) -> namex.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (snapshots != null) {
            for (File snapshot : snapshots) {
                String name = snapshot.getName();
                String hash = name.substring(0, name.length() - 4);
                if (!active.contains(hash)) {
                    try {
                        if (Files.deleteIfExists(snapshot.toPath())) {
                            removedPngs++;
                        }
                    } catch (IOException ex) {
                        this.logger.warning("Could not delete stale texture snapshot " + name + ": " + ex.getMessage());
                    }
                }
            }
        }

        if (removedEntries > 0) {
            this.save();
        }

        if (removedEntries > 0 || removedPngs > 0) {
            this.logger.info("[Cache] Removed " + removedEntries + " stale textures and " + removedPngs + " PNG snapshots.");
        }

        return removedEntries;
    }

    public SkinCache.CachedTexture get(String sha256) {
        return this.entries.get(sha256);
    }

    public void put(String sha256, SkinCache.CachedTexture texture) {
        this.entries.put(sha256, texture);
    }

    public void writePngIfAbsent(String sha256, byte[] pngBytes) {
        File pngFile = new File(this.skinsDir, sha256 + ".png");
        if (!pngFile.exists()) {
            try {
                Files.write(pngFile.toPath(), pngBytes);
            } catch (IOException var5) {
            }
        }
    }

    public int size() {
        return this.entries.size();
    }

    public record CachedTexture(String value, String signature, String url) {
    }
}
