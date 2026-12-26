package dev.rstexturs.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBundle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class VirtualPacketHelper {
    private VirtualPacketHelper() {
    }

    public static int nextEntityId() {
        return SpigotReflectionUtil.generateEntityId();
    }

    public static WrapperPlayServerSpawnEntity spawnPacket(int entityId, UUID uuid, EntityType type, Location loc, float yaw, float pitch) {
        return new WrapperPlayServerSpawnEntity(
            entityId, Optional.of(uuid), type, new Vector3d(loc.getX(), loc.getY(), loc.getZ()), pitch, yaw, yaw, 0, Optional.empty()
        );
    }

    public static WrapperPlayServerEntityTeleport teleportPacket(int entityId, Location loc, float yaw, float pitch) {
        return teleportPacket(entityId, loc, yaw, pitch, false);
    }

    public static WrapperPlayServerEntityTeleport teleportPacket(int entityId, Location loc, float yaw, float pitch, boolean onGround) {
        return new WrapperPlayServerEntityTeleport(entityId, new Vector3d(loc.getX(), loc.getY(), loc.getZ()), yaw, pitch, onGround);
    }

    public static WrapperPlayServerDestroyEntities destroyPacket(int... entityIds) {
        return new WrapperPlayServerDestroyEntities(entityIds);
    }

    public static void sendBundle(Player player, List<? extends PacketWrapper<?>> packets) {
        if (player != null && player.isOnline() && packets != null && !packets.isEmpty()) {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
            if (user != null) {
                if (packets.size() == 1) {
                    user.sendPacket(packets.get(0));
                } else {
                    boolean useBundle = supportsBundle();
                    boolean opened = false;

                    try {
                        if (useBundle) {
                            user.writePacket(new WrapperPlayServerBundle());
                            opened = true;
                        }

                        for (PacketWrapper<?> packet : packets) {
                            user.writePacket(packet);
                        }
                    } finally {
                        if (opened) {
                            user.writePacket(new WrapperPlayServerBundle());
                        }

                        user.flushPackets();
                    }
                }
            }
        }
    }

    private static boolean supportsBundle() {
        try {
            return PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_19_4);
        } catch (Throwable ignored) {
            return true;
        }
    }
}
