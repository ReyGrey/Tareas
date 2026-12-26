package dev.rstexturs.packet;

import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.TextDisplay.TextAlignment;

public final class VirtualHologramLine {
    private final int entityId = VirtualPacketHelper.nextEntityId();
    private final UUID uuid = UUID.randomUUID();

    public int getEntityId() {
        return this.entityId;
    }

    public void appendSpawnPackets(
        Location location,
        Component text,
        float scale,
        Billboard billboard,
        int backgroundColorArgb,
        int lineWidth,
        boolean shadow,
        boolean seeThrough,
        TextAlignment alignment,
        float viewRange,
        List<PacketWrapper<?>> out
    ) {
        out.add(VirtualPacketHelper.spawnPacket(this.entityId, this.uuid, EntityTypes.TEXT_DISPLAY, location, 0.0F, 0.0F));
        out.add(
            new WrapperPlayServerEntityMetadata(
                this.entityId,
                DisplayMetadata.buildTextSpawnMetadata(text, scale, billboard, backgroundColorArgb, lineWidth, shadow, seeThrough, alignment, viewRange)
            )
        );
    }

    public WrapperPlayServerEntityMetadata buildTextUpdatePacket(Component text) {
        return new WrapperPlayServerEntityMetadata(this.entityId, DisplayMetadata.buildTextOnlyMetadata(text));
    }

    public PacketWrapper<?> buildTeleportPacket(Location location) {
        return VirtualPacketHelper.teleportPacket(this.entityId, location, 0.0F, 0.0F);
    }
}
