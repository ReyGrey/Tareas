package dev.rstexturs.boss;

import java.util.UUID;
import org.bukkit.Location;

/** Punto donde aparece un jefe y reaparece al cabo de un tiempo cuando muere. */
public final class BossSpawner {
    private final String id;
    private final String bossId;
    private final Location location;
    private final int respawnSeconds;
    private final double activationRange;
    UUID current;
    long nextSpawnMillis;

    BossSpawner(String id, String bossId, Location location, int respawnSeconds, double activationRange, long nextSpawnMillis) {
        this.id = id;
        this.bossId = bossId;
        this.location = location.clone();
        this.respawnSeconds = respawnSeconds;
        this.activationRange = activationRange;
        this.nextSpawnMillis = nextSpawnMillis;
    }

    public String id() { return this.id; }
    public String bossId() { return this.bossId; }
    public Location location() { return this.location.clone(); }
    public int respawnSeconds() { return this.respawnSeconds; }
    public double activationRange() { return this.activationRange; }
    public boolean hasLiveBoss() { return this.current != null; }

    /** Segundos que faltan para que pueda volver a aparecer (0 si ya puede). */
    public long secondsLeft() {
        return Math.max(0, (this.nextSpawnMillis - System.currentTimeMillis() + 999) / 1000);
    }
}
