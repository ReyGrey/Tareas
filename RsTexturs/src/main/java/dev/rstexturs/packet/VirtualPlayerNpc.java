package dev.rstexturs.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.npc.NPC;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate.Action;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate.PlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.CollisionRule;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.NameTagVisibility;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.OptionData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.ScoreBoardTeamInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.TeamMode;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class VirtualPlayerNpc {
    private final String id;
    private final String profileName;
    private final UUID uuid;
    private NPC npc;
    private List<TextureProperty> textures;
    private Location location;
    private org.bukkit.Location bukkitLocation;
    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
    private final Map<String, String> attributes = new ConcurrentHashMap<>();

    public VirtualPlayerNpc(String id, org.bukkit.Location spawnLocation, String profileName, List<TextureProperty> textures) {
        this.id = id;
        this.profileName = sanitizeProfileName(profileName == null ? id : profileName);
        UUID generated = UUID.nameUUIDFromBytes(("rstexturs:" + id.toLowerCase()).getBytes(StandardCharsets.UTF_8));
        this.uuid = new UUID(generated.getMostSignificantBits(), generated.getLeastSignificantBits() & -2L);
        this.bukkitLocation = spawnLocation.clone();
        this.location = SpigotConversionUtil.fromBukkitLocation(spawnLocation);
        this.textures = textures == null ? new ArrayList<>() : new ArrayList<>(textures);
        this.rebuild();
    }

    private void rebuild() {
        UserProfile profile = new UserProfile(this.uuid, this.profileName, new ArrayList<>(this.textures));
        this.npc = new NPC(profile, SpigotReflectionUtil.generateEntityId(), GameMode.SURVIVAL, null, null, null, null);
        this.npc.setLocation(this.location);
    }

    public int getEntityId() {
        return this.npc.getId();
    }

    public void spawn(Player player) {
        if (player != null && player.isOnline()) {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
            if (user != null) {
                if (this.viewers.add(player.getUniqueId())) {
                    user.sendPacket(new WrapperPlayServerPlayerInfoUpdate(Action.ADD_PLAYER, new PlayerInfo[]{this.npc.getModernPlayerInfoData()}));
                    user.sendPacket(
                        new WrapperPlayServerTeams(
                            this.npc.getTeamName(),
                            TeamMode.CREATE,
                            new ScoreBoardTeamInfo(
                                Component.text(this.npc.getTeamName()),
                                Component.empty(),
                                Component.empty(),
                                NameTagVisibility.NEVER,
                                CollisionRule.ALWAYS,
                                null,
                                OptionData.NONE
                            ),
                            List.of(this.profileName)
                        )
                    );
                    user.sendPacket(
                        VirtualPacketHelper.spawnPacket(
                            this.npc.getId(), this.uuid, EntityTypes.PLAYER, this.bukkitLocation, this.bukkitLocation.getYaw(), this.bukkitLocation.getPitch()
                        )
                    );
                    user.sendPacket(new WrapperPlayServerEntityMetadata(this.npc.getId(), this.buildAttributeMetadata()));
                    Bukkit.getScheduler().runTaskLater(Bukkit.getPluginManager().getPlugin("RsTexturs"), () -> {
                        if (player.isOnline()) {
                            User currentUser = PacketEvents.getAPI().getPlayerManager().getUser(player);
                            if (currentUser != null && this.viewers.contains(player.getUniqueId())) {
                                currentUser.sendPacket(new WrapperPlayServerPlayerInfoRemove(new UUID[]{this.uuid}));
                            }
                        }
                    }, 40L);
                }
            }
        }
    }

    public void despawn(Player player) {
        if (player != null) {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
            if (user != null && this.viewers.remove(player.getUniqueId())) {
                user.sendPacket(VirtualPacketHelper.destroyPacket(this.npc.getId()));
                user.sendPacket(new WrapperPlayServerPlayerInfoRemove(new UUID[]{this.uuid}));
                user.sendPacket(new WrapperPlayServerTeams(this.npc.getTeamName(), TeamMode.REMOVE, (ScoreBoardTeamInfo)null, List.of()));
            }
        }
    }

    public void teleport(org.bukkit.Location to) {
        this.bukkitLocation = to.clone();
        this.location = SpigotConversionUtil.fromBukkitLocation(to);

        for (UUID viewerId : Set.copyOf(this.viewers)) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player != null && player.isOnline()) {
                User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
                if (user != null) {
                    user.sendPacket(
                        VirtualPacketHelper.teleportPacket(
                            this.npc.getId(), to, to.getYaw(), to.getPitch(), Boolean.parseBoolean(this.attributes.getOrDefault("on_ground", "false"))
                        )
                    );
                }
            } else {
                this.viewers.remove(viewerId);
            }
        }
    }

    public void setAttribute(String name, String value) {
        this.attributes.put(name, value);
        if ("shaking".equals(name)) {
            if (Boolean.parseBoolean(value)) {
                this.sendToViewers(new WrapperPlayServerEntityStatus(this.npc.getId(), 2));
            }
        } else if ("on_ground".equals(name)) {
            this.teleport(this.bukkitLocation);
        } else {
            this.sendToViewers(new WrapperPlayServerEntityMetadata(this.npc.getId(), this.buildAttributeMetadata()));
        }
    }

    public void sendEquipment(Player player, Map<String, ItemStack> equipment) {
        if (player != null && player.isOnline() && equipment != null) {
            User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
            if (user != null) {
                List<Equipment> packetEquipment = new ArrayList<>();
                packetEquipment.add(toEquipment(EquipmentSlot.MAIN_HAND, equipment.get("main_hand")));
                packetEquipment.add(toEquipment(EquipmentSlot.OFF_HAND, equipment.get("off_hand")));
                packetEquipment.add(toEquipment(EquipmentSlot.HELMET, equipment.get("head")));
                packetEquipment.add(toEquipment(EquipmentSlot.CHEST_PLATE, equipment.get("chest")));
                packetEquipment.add(toEquipment(EquipmentSlot.LEGGINGS, equipment.get("legs")));
                packetEquipment.add(toEquipment(EquipmentSlot.BOOTS, equipment.get("feet")));
                user.sendPacket(new WrapperPlayServerEntityEquipment(this.npc.getId(), packetEquipment));
            }
        }
    }

    public void updateEquipment(String slot, ItemStack item) {
        EquipmentSlot protocolSlot = equipmentSlot(slot);
        Equipment packet = toEquipment(protocolSlot, item);
        this.sendToViewers(new WrapperPlayServerEntityEquipment(this.npc.getId(), List.of(packet)));
    }

    private static Equipment toEquipment(EquipmentSlot slot, ItemStack item) {
        ItemStack stack = item == null ? new ItemStack(Material.AIR) : item;
        return new Equipment(slot, SpigotConversionUtil.fromBukkitItemStack(stack));
    }

    private static EquipmentSlot equipmentSlot(String slot) {
        return switch (slot) {
            case "main_hand" -> EquipmentSlot.MAIN_HAND;
            case "off_hand" -> EquipmentSlot.OFF_HAND;
            case "head" -> EquipmentSlot.HELMET;
            case "chest" -> EquipmentSlot.CHEST_PLATE;
            case "legs" -> EquipmentSlot.LEGGINGS;
            case "feet" -> EquipmentSlot.BOOTS;
            default -> throw new IllegalArgumentException("Ranura de equipo desconocida: " + slot);
        };
    }

    private List<EntityData<?>> buildAttributeMetadata() {
        byte flags = 0;
        if (Boolean.parseBoolean(this.attributes.getOrDefault("on_fire", "false"))) {
            flags = (byte)(flags | 1);
        }

        if (Boolean.parseBoolean(this.attributes.getOrDefault("invisible", "false"))) {
            flags = (byte)(flags | 32);
        }

        String poseValue = this.attributes.getOrDefault("pose", "standing");

        EntityPose pose = switch (poseValue) {
            case "crouching" -> EntityPose.CROUCHING;
            case "sitting" -> EntityPose.SITTING;
            case "sleeping" -> EntityPose.SLEEPING;
            case "swimming" -> EntityPose.SWIMMING;
            default -> EntityPose.STANDING;
        };
        String useItem = this.attributes.getOrDefault("use_item", "none");

        byte handFlags = switch (useItem) {
            case "main_hand" -> 1;
            case "off_hand" -> 3;
            default -> 0;
        };
        return List.of(
            new EntityData(0, EntityDataTypes.BYTE, flags),
            new EntityData(4, EntityDataTypes.BOOLEAN, Boolean.parseBoolean(this.attributes.getOrDefault("silent", "false"))),
            new EntityData(6, EntityDataTypes.ENTITY_POSE, pose),
            new EntityData(8, EntityDataTypes.BYTE, handFlags)
        );
    }

    private void sendToViewers(PacketWrapper<?> packet) {
        for (UUID viewerId : Set.copyOf(this.viewers)) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player != null && player.isOnline()) {
                User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
                if (user != null) {
                    user.sendPacket(packet);
                }
            } else {
                this.viewers.remove(viewerId);
            }
        }
    }

    public void setSkin(List<TextureProperty> properties) {
        this.textures = properties == null ? new ArrayList<>() : new ArrayList<>(properties);
        this.rebuild();
    }

    public String getProfileName() {
        return this.profileName;
    }

    private static String sanitizeProfileName(String input) {
        String safe = input.replaceAll("[^A-Za-z0-9_]", "");
        if (safe.isBlank()) {
            safe = "NPC";
        }

        return safe.substring(0, Math.min(16, safe.length()));
    }
}
