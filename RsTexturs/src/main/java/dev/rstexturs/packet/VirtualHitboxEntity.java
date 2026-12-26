package dev.rstexturs.packet;

import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;

public final class VirtualHitboxEntity {
    private final int entityId = VirtualPacketHelper.nextEntityId();
    private final UUID uuid = UUID.randomUUID();
    private float width;
    private float height;
    private double offsetX;
    private double offsetY;
    private double offsetZ;

    public VirtualHitboxEntity(float width, float height, double offsetX, double offsetY, double offsetZ) {
        this.width = width;
        this.height = height;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public int getEntityId() {
        return this.entityId;
    }

    public float getWidth() {
        return this.width;
    }

    public float getHeight() {
        return this.height;
    }

    public double getOffsetX() {
        return this.offsetX;
    }

    public double getOffsetY() {
        return this.offsetY;
    }

    public double getOffsetZ() {
        return this.offsetZ;
    }

    public void setSize(float width, float height) {
        this.width = Math.max(0.1F, width);
        this.height = Math.max(0.1F, height);
    }

    public void setOffset(double offsetX, double offsetY, double offsetZ) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public Location computeWorldLocation(Location npcBase, float npcScale, float npcYawDeg) {
        double rad = Math.toRadians(180.0 - npcYawDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double sx = this.offsetX * npcScale;
        double sy = this.offsetY * npcScale;
        double sz = this.offsetZ * npcScale;
        double wx = sx * cos + sz * sin;
        double wz = -sx * sin + sz * cos;
        return npcBase.clone().add(wx, sy, wz);
    }

    public void appendSpawnPackets(Location npcBase, float npcScale, float npcYawDeg, List<PacketWrapper<?>> out) {
        Location loc = this.computeWorldLocation(npcBase, npcScale, npcYawDeg);
        out.add(VirtualPacketHelper.spawnPacket(this.entityId, this.uuid, EntityTypes.INTERACTION, loc, 0.0F, 0.0F));
        out.add(
            new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildInteractionMetadata(this.width * npcScale, this.height * npcScale, true))
        );
    }

    public WrapperPlayServerEntityMetadata buildSizeUpdatePacket(float npcScale) {
        return new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildInteractionMetadata(this.width * npcScale, this.height * npcScale, true));
    }

    public PacketWrapper<?> buildTeleportPacket(Location npcBase, float npcScale, float npcYawDeg) {
        Location loc = this.computeWorldLocation(npcBase, npcScale, npcYawDeg);
        return VirtualPacketHelper.teleportPacket(this.entityId, loc, 0.0F, 0.0F);
    }
}
