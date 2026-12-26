package dev.rstexturs.packet;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import dev.rstexturs.anim.DisplayTransform;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;

public final class VirtualPartEntity {
    private final String cubeUuid;
    private final int entityId;
    private final UUID uuid;
    private final boolean blockDisplay;
    private ItemStack itemStack;
    private BlockData blockData;
    private DisplayTransform currentTransform;
    private DisplayTransform lastSentTransform;
    private boolean glowing;
    private boolean invisible;
    private boolean onFire;
    private boolean silent;
    private int glowColorRgb;
    private float viewRange = 1.0F;
    private float shadowRadius = 0.0F;
    private float shadowStrength = 1.0F;

    public VirtualPartEntity(String cubeUuid, boolean blockDisplay, ItemStack itemStack, BlockData blockData, DisplayTransform initialTransform) {
        this.cubeUuid = cubeUuid;
        this.entityId = VirtualPacketHelper.nextEntityId();
        this.uuid = UUID.randomUUID();
        this.blockDisplay = blockDisplay;
        this.itemStack = itemStack;
        this.blockData = blockData;
        this.currentTransform = initialTransform;
        this.lastSentTransform = initialTransform;
    }

    public String getCubeUuid() {
        return this.cubeUuid;
    }

    public int getEntityId() {
        return this.entityId;
    }

    public boolean isBlockDisplay() {
        return this.blockDisplay;
    }

    public void setItemStack(ItemStack itemStack) {
        this.itemStack = itemStack;
    }

    public void setGlow(boolean glowing, int glowColorRgb) {
        this.glowing = glowing;
        this.glowColorRgb = glowColorRgb;
    }

    public void setEntityAttributes(boolean invisible, boolean onFire, boolean silent) {
        this.invisible = invisible;
        this.onFire = onFire;
        this.silent = silent;
    }

    public WrapperPlayServerEntityMetadata buildEntityAttributesPacket() {
        byte flags = 0;
        if (this.onFire) {
            flags = (byte)(flags | 1);
        }

        if (this.invisible) {
            flags = (byte)(flags | 32);
        }

        if (this.glowing) {
            flags = (byte)(flags | 64);
        }

        return new WrapperPlayServerEntityMetadata(
            this.entityId, List.of(new EntityData(0, EntityDataTypes.BYTE, flags), new EntityData(4, EntityDataTypes.BOOLEAN, this.silent))
        );
    }

    public void setShadow(float radius, float strength) {
        this.shadowRadius = radius;
        this.shadowStrength = strength;
    }

    public void setViewRange(float viewRange) {
        this.viewRange = viewRange;
    }

    public DisplayTransform getCurrentTransform() {
        return this.currentTransform;
    }

    public void setCurrentTransform(DisplayTransform transform) {
        this.currentTransform = transform.alignHemisphere(this.lastSentTransform);
    }

    public void appendSpawnPackets(Location baseLocation, List<PacketWrapper<?>> out) {
        out.add(
            VirtualPacketHelper.spawnPacket(
                this.entityId, this.uuid, this.blockDisplay ? EntityTypes.BLOCK_DISPLAY : EntityTypes.ITEM_DISPLAY, baseLocation, 0.0F, 0.0F
            )
        );
        out.add(
            new WrapperPlayServerEntityMetadata(
                this.entityId,
                DisplayMetadata.buildPartSpawnMetadata(
                    this.currentTransform,
                    this.blockDisplay,
                    this.itemStack,
                    this.blockData,
                    this.invisible,
                    this.onFire,
                    this.glowing,
                    this.glowColorRgb,
                    this.viewRange,
                    this.shadowRadius,
                    this.shadowStrength
                )
            )
        );
        this.lastSentTransform = this.currentTransform;
    }

    public WrapperPlayServerEntityMetadata buildTransformDeltaIfChanged(int interpolationDurationTicks) {
        if (this.currentTransform.approximatelyEquals(this.lastSentTransform, 1.0E-4F)) {
            return null;
        }

        this.lastSentTransform = this.currentTransform;
        return new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildTransformDelta(this.currentTransform, interpolationDurationTicks));
    }

    public WrapperPlayServerEntityMetadata buildForcedTransformPacket(int interpolationDurationTicks) {
        this.lastSentTransform = this.currentTransform;
        return new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildTransformDelta(this.currentTransform, interpolationDurationTicks));
    }

    public WrapperPlayServerEntityMetadata buildItemUpdatePacket() {
        return !this.blockDisplay && this.itemStack != null
            ? new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildItemOnlyMetadata(this.itemStack))
            : null;
    }

    public WrapperPlayServerEntityMetadata buildGlowUpdatePacket() {
        return new WrapperPlayServerEntityMetadata(
            this.entityId, DisplayMetadata.buildGlowMetadata(this.glowing, this.glowColorRgb, this.invisible, this.onFire)
        );
    }

    public WrapperPlayServerEntityMetadata buildTeleportPacket(Location baseLocation, List<PacketWrapper<?>> out) {
        out.add(VirtualPacketHelper.teleportPacket(this.entityId, baseLocation, 0.0F, 0.0F));
        return null;
    }
}
