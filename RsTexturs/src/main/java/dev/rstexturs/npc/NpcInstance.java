package dev.rstexturs.npc;

import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import dev.rstexturs.anim.BakedAnimation;
import dev.rstexturs.anim.DisplayTransform;
import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.config.Messages;
import dev.rstexturs.packet.VirtualHitboxEntity;
import dev.rstexturs.packet.VirtualHologramLine;
import dev.rstexturs.packet.VirtualPacketHelper;
import dev.rstexturs.packet.VirtualPartEntity;
import dev.rstexturs.packet.VirtualPlayerNpc;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class NpcInstance {
    private String id;
    private String modelName;
    private String displayName;
    private BakedModel model;
    private VirtualPlayerNpc playerNpc;
    private String skinName;
    private Location location;
    private float yaw;
    private float scale = 1.0F;
    private double viewDistance = 48.0;
    private double turnToPlayerRadius = 0.0;
    private boolean glowing = false;
    private int glowColorRgb = 16777215;
    private final Map<String, VirtualPartEntity> parts = new LinkedHashMap<>();
    private volatile int[] partEntityIds = new int[0];
    private final VirtualHitboxEntity hitbox;
    /** false en los modelos de jefe: la entidad real recibe los golpes, no una hitbox virtual. */
    private boolean hitboxEnabled = true;
    private VirtualHologramLine hologramLine;
    private final NpcHologramConfig hologramConfig = new NpcHologramConfig();
    private final List<String> actions = new ArrayList<>();
    private final Map<String, String> attributes = new LinkedHashMap<>();
    private final Map<String, ItemStack> equipment = new LinkedHashMap<>();
    private String idleAnimationName;
    private BakedAnimation currentAnimation;
    private long animationTickCounter = 0L;
    private boolean pendingPoseReset = false;
    private boolean returnActionAnimationToIdle = false;
    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> lastHologramByViewer = new ConcurrentHashMap<>();

    public NpcInstance(String id, String modelName, BakedModel model, Location location, float yaw, float scale, double viewDistance) {
        this.id = id;
        this.displayName = id;
        this.attributes.put("invisible", "false");
        this.attributes.put("on_fire", "false");
        this.attributes.put("on_ground", "false");
        this.attributes.put("pose", "standing");
        this.attributes.put("shaking", "false");
        this.attributes.put("silent", "false");
        this.attributes.put("use_item", "none");
        this.hologramConfig.setLines(List.of(id));
        this.modelName = modelName;
        this.model = model;
        this.location = location.clone();
        this.location.setYaw(0.0F);
        this.location.setPitch(0.0F);
        this.yaw = normalizeYaw(yaw);
        this.scale = Math.max(0.05F, scale);
        this.viewDistance = Math.max(8.0, viewDistance);
        float autoW = model != null ? model.getSourceModel().getAutoHitboxWidth() : 0.6F;
        float autoH = model != null ? model.getSourceModel().getAutoHitboxHeight() : 1.8F;
        this.hitbox = new VirtualHitboxEntity(autoW, autoH, 0.0, 0.0, 0.0);
        if (model == null) {
            this.modelName = null;
            Location facing = this.location.clone();
            facing.setYaw(this.yaw);
            this.playerNpc = new VirtualPlayerNpc(id, facing, id, List.of());
        } else {
            this.rebuildParts();
        }
    }

    public static NpcInstance createPlayer(String id, Location location, float yaw, double viewDistance) {
        return new NpcInstance(id, null, null, location, yaw, 1.0F, viewDistance);
    }

    public void rebuildParts() {
        Set<UUID> oldViewers = Set.copyOf(this.viewers);

        for (UUID uid : oldViewers) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null) {
                this.hideFrom(p);
            }
        }

        this.viewers.clear();
        this.parts.clear();
        this.partEntityIds = new int[0];
        if (this.model == null) {
            for (UUID uid : oldViewers) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline() && this.isWithinViewDistance(p)) {
                    this.showTo(p);
                }
            }
        } else {
            Map<String, DisplayTransform> pose = this.currentAnimation != null
                ? this.currentAnimation.sampleAtElapsedTicks(this.animationTickCounter)
                : this.model.getRestPose();

            for (Entry<String, BakedModel.BakedPart> entry : this.model.getPartsSnapshot().entrySet()) {
                BakedModel.BakedPart bp = entry.getValue();
                DisplayTransform local = pose.get(bp.cubeUuid());
                if (local != null) {
                    DisplayTransform world = local.withRootYawAndScale(this.yaw, this.scale);
                    VirtualPartEntity vpe = new VirtualPartEntity(bp.cubeUuid(), bp.blockDisplay(), bp.itemStack(), bp.blockData(), world);
                    vpe.setGlow(this.glowing, this.glowColorRgb);
                    vpe.setEntityAttributes(
                        Boolean.parseBoolean(this.attributes.getOrDefault("invisible", "false")),
                        Boolean.parseBoolean(this.attributes.getOrDefault("on_fire", "false")),
                        Boolean.parseBoolean(this.attributes.getOrDefault("silent", "false"))
                    );
                    this.parts.put(bp.cubeUuid(), vpe);
                }
            }

            int[] ids = new int[this.parts.size()];
            int idx = 0;

            for (VirtualPartEntity part : this.parts.values()) {
                ids[idx++] = part.getEntityId();
            }

            this.partEntityIds = ids;

            for (UUID uid : oldViewers) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline() && this.isWithinViewDistance(p)) {
                    this.showTo(p);
                }
            }
        }
    }

    public void setModel(String modelName, BakedModel newModel) {
        if (newModel != null) {
            if (this.playerNpc != null) {
                for (UUID uid : Set.copyOf(this.viewers)) {
                    Player p = Bukkit.getPlayer(uid);
                    if (p != null) {
                        this.playerNpc.despawn(p);
                    }
                }

                this.playerNpc = null;
            }

            this.modelName = modelName;
            this.model = newModel;
            this.currentAnimation = null;
            if (this.idleAnimationName != null && newModel.getAnimation(this.idleAnimationName) == null) {
                this.idleAnimationName = newModel.findDefaultIdleAnimationName();
            }

            if (this.idleAnimationName != null) {
                this.currentAnimation = newModel.getAnimation(this.idleAnimationName);
                this.animationTickCounter = 0L;
            }

            this.rebuildParts();
        }
    }

    public String getId() {
        return this.id;
    }

    public void setId(String id) {
        this.id = id;
        if (this.displayName == null || this.displayName.isBlank()) {
            this.displayName = id;
        }
    }

    public String getModelName() {
        return this.modelName;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public void setDisplayName(String displayName) {
        String oldName = this.displayName;
        this.displayName = displayName != null && !displayName.isBlank() ? displayName.trim() : this.id;
        boolean isAutomaticName = this.hologramConfig.getLines().isEmpty()
            || this.hologramConfig.getLines().size() == 1 && this.hologramConfig.getLines().get(0).equals(oldName);
        if (isAutomaticName) {
            this.hologramConfig.setLines("@none".equalsIgnoreCase(this.displayName) ? List.of() : List.of(this.displayName));
        }

        this.rebuildHologramForViewers();
    }

    public boolean isPlayerNpc() {
        return this.playerNpc != null;
    }

    public String getSkinName() {
        return this.skinName;
    }

    public void setSkin(String skinName, List<TextureProperty> textures) {
        if (this.playerNpc == null) {
            throw new IllegalStateException("Este NPC usa un modelo Blockbench.");
        }

        this.skinName = skinName;
        List<Player> currentViewers = this.viewers.stream().<Player>map(Bukkit::getPlayer).filter(p -> p != null && p.isOnline()).toList();

        for (Player player : currentViewers) {
            this.playerNpc.despawn(player);
        }

        this.playerNpc.setSkin(textures);

        for (Player player : currentViewers) {
            this.playerNpc.spawn(player);
            this.playerNpc.sendEquipment(player, this.equipment);
        }
    }

    public BakedModel getModel() {
        return this.model;
    }

    public Location getLocation() {
        return this.location.clone();
    }

    public float getYaw() {
        return this.yaw;
    }

    public float getScale() {
        return this.scale;
    }

    public double getViewDistance() {
        return this.viewDistance;
    }

    public void setViewDistance(double viewDistance) {
        this.viewDistance = Math.max(8.0, viewDistance);
    }

    public boolean isGlowing() {
        return this.glowing;
    }

    public int getGlowColorRgb() {
        return this.glowColorRgb;
    }

    public VirtualHitboxEntity getHitbox() {
        return this.hitbox;
    }

    public NpcHologramConfig getHologramConfig() {
        return this.hologramConfig;
    }

    public List<String> getActions() {
        return this.actions;
    }

    public Map<String, String> getAttributes() {
        return Map.copyOf(this.attributes);
    }

    public void setAttribute(String name, String value) {
        if (this.playerNpc == null && !List.of("invisible", "on_fire", "silent").contains(name)) {
            throw new IllegalStateException("Este atributo solo está disponible para NPCs tipo player.");
        }

        this.attributes.put(name, value);
        if (this.playerNpc != null) {
            this.playerNpc.setAttribute(name, value);
        } else {
            List<PacketWrapper<?>> packets = new ArrayList<>();

            for (VirtualPartEntity part : this.parts.values()) {
                part.setEntityAttributes(
                    Boolean.parseBoolean(this.attributes.getOrDefault("invisible", "false")),
                    Boolean.parseBoolean(this.attributes.getOrDefault("on_fire", "false")),
                    Boolean.parseBoolean(this.attributes.getOrDefault("silent", "false"))
                );
                packets.add(part.buildEntityAttributesPacket());
            }

            this.broadcastBundle(packets);
        }
    }

    public Map<String, ItemStack> getEquipmentSnapshot() {
        Map<String, ItemStack> copy = new LinkedHashMap<>();
        this.equipment.forEach((slot, item) -> copy.put(slot, item.clone()));
        return copy;
    }

    public void setEquipmentItem(String slot, ItemStack item) {
        if (this.playerNpc == null) {
            throw new IllegalStateException("El equipo solo se puede poner en NPCs tipo player.");
        }

        if (item != null && !item.getType().isAir()) {
            this.equipment.put(slot, item.clone());
        } else {
            this.equipment.remove(slot);
        }

        this.playerNpc.updateEquipment(slot, this.equipment.get(slot));
    }

    public String getIdleAnimationName() {
        return this.idleAnimationName;
    }

    public void setIdleAnimationName(String idleAnimationName) {
        this.idleAnimationName = idleAnimationName;
        if (this.currentAnimation == null && idleAnimationName != null) {
            BakedAnimation anim = this.model.getAnimation(idleAnimationName);
            if (anim != null) {
                this.currentAnimation = anim;
                this.animationTickCounter = 0L;
                this.applyCurrentPoseNow(0);
            }
        }
    }

    public boolean playAnimation(String animName) {
        if (this.model == null) {
            return false;
        }

        BakedAnimation anim = this.model.getAnimation(animName);
        if (anim == null) {
            return false;
        }

        this.currentAnimation = anim;
        this.animationTickCounter = 0L;
        this.pendingPoseReset = false;
        this.returnActionAnimationToIdle = false;
        return true;
    }

    public boolean playActionAnimation(String animName) {
        if (!this.playAnimation(animName)) {
            return false;
        }

        this.returnActionAnimationToIdle = true;
        return true;
    }

    public double getTurnToPlayerRadius() {
        return this.turnToPlayerRadius;
    }

    public void setTurnToPlayerRadius(double radius) {
        this.turnToPlayerRadius = radius <= 0.0 ? 0.0 : Math.min(radius, 64.0);
    }

    public void updateTurnToPlayer() {
        if (!(this.turnToPlayerRadius <= 0.0) && this.location.getWorld() != null) {
            double maxDistanceSquared = this.turnToPlayerRadius * this.turnToPlayerRadius;
            Player nearest = null;
            double nearestDistanceSquared = maxDistanceSquared;

            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getWorld().equals(this.location.getWorld())) {
                    double distanceSquared = player.getLocation().distanceSquared(this.location);
                    if (distanceSquared <= nearestDistanceSquared) {
                        nearest = player;
                        nearestDistanceSquared = distanceSquared;
                    }
                }
            }

            if (nearest != null) {
                double dx = nearest.getLocation().getX() - this.location.getX();
                double dz = nearest.getLocation().getZ() - this.location.getZ();
                if (!(dx * dx + dz * dz < 1.0E-6)) {
                    float targetYaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
                    if (Math.abs(normalizeYaw(targetYaw - this.yaw)) > 1.5F) {
                        this.setYaw(targetYaw);
                    }
                }
            }
        }
    }

    public void setHitboxEnabled(boolean enabled) {
        this.hitboxEnabled = enabled;
    }

    /** Duración en ticks de una animación del modelo, o -1 si no existe. */
    public int getAnimationLengthTicks(String animName) {
        if (this.model == null || animName == null) {
            return -1;
        }
        BakedAnimation anim = this.model.getAnimation(animName);
        return anim == null ? -1 : Math.max(1, Math.round(anim.getAnimation().getLengthSec() * 20.0F));
    }

    public boolean hasAnimation(String animName) {
        return this.getAnimationLengthTicks(animName) > 0;
    }

    /** Mueve el modelo y lo gira con el yaw dado en un solo envío de paquetes. */
    public void follow(Location newLocation, float newYaw) {
        float normalized = normalizeYaw(newYaw);
        boolean rotate = Math.abs(normalizeYaw(normalized - this.yaw)) > 2.0F;
        Location target = newLocation.clone();
        target.setYaw(normalized);
        this.teleport(target, rotate);
    }

    public List<String> getAnimationNames() {
        return this.model == null ? List.of() : this.model.getAnimations().keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public void stopAnimation() {
        if (this.model != null) {
            this.currentAnimation = null;
            this.animationTickCounter = 0L;
            this.pendingPoseReset = true;
            this.applyPoseImmediate(this.model.getRestPose(), 3);
        }
    }

    public void setGlow(boolean glowing, int glowColorRgb) {
        this.glowing = glowing;
        this.glowColorRgb = glowColorRgb & 16777215;
        List<PacketWrapper<?>> packets = new ArrayList<>(this.parts.size());

        for (VirtualPartEntity part : this.parts.values()) {
            part.setGlow(this.glowing, this.glowColorRgb);
            packets.add(part.buildGlowUpdatePacket());
        }

        this.broadcastBundle(packets);
    }

    public void setYaw(float yaw) {
        this.yaw = normalizeYaw(yaw);
        if (this.playerNpc != null) {
            Location facing = this.location.clone();
            facing.setYaw(this.yaw);
            this.playerNpc.teleport(facing);
            this.broadcastBundle(List.of(this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw)));
        } else {
            this.applyCurrentPoseNow(2);
            List<PacketWrapper<?>> extra = List.of(this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw));
            this.broadcastBundle(extra);
        }
    }

    public void setScale(float scale) {
        this.scale = Math.max(0.05F, scale);
        if (this.model == null) {
            this.broadcastBundle(List.of(this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw), this.hitbox.buildSizeUpdatePacket(this.scale)));
        } else {
            this.applyCurrentPoseNow(2);
            List<PacketWrapper<?>> extra = new ArrayList<>(2);
            extra.add(this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw));
            extra.add(this.hitbox.buildSizeUpdatePacket(this.scale));
            if (this.hologramLine != null) {
                extra.add(this.hologramLine.buildTeleportPacket(this.getHologramLocation()));
            }

            this.broadcastBundle(extra);
        }
    }

    public void teleport(Location newLocation, boolean updateYaw) {
        this.location = newLocation.clone();
        this.location.setYaw(0.0F);
        this.location.setPitch(0.0F);
        if (updateYaw) {
            this.yaw = normalizeYaw(newLocation.getYaw());
        }

        if (this.playerNpc != null) {
            Location facing = this.location.clone();
            facing.setYaw(this.yaw);
            this.playerNpc.teleport(facing);
        }

        List<PacketWrapper<?>> packets = new ArrayList<>(this.parts.size() + 4);

        for (VirtualPartEntity part : this.parts.values()) {
            part.buildTeleportPacket(this.location, packets);
        }

        if (this.hitboxEnabled) {
            packets.add(this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw));
        }
        if (this.hologramLine != null) {
            packets.add(this.hologramLine.buildTeleportPacket(this.getHologramLocation()));
        }

        this.broadcastBundle(packets);
        if (updateYaw) {
            this.applyCurrentPoseNow(0);
        }
    }

    public void updateHitbox(float width, float height, double ox, double oy, double oz) {
        this.hitbox.setSize(width, height);
        this.hitbox.setOffset(ox, oy, oz);
        List<PacketWrapper<?>> packets = List.of(
            this.hitbox.buildTeleportPacket(this.location, this.scale, this.yaw), this.hitbox.buildSizeUpdatePacket(this.scale)
        );
        this.broadcastBundle(packets);
    }

    public void refreshPartItems() {
        if (this.model != null) {
            Map<String, BakedModel.BakedPart> latest = this.model.getPartsSnapshot();
            List<PacketWrapper<?>> packets = new ArrayList<>();

            for (Entry<String, VirtualPartEntity> entry : this.parts.entrySet()) {
                BakedModel.BakedPart bp = latest.get(entry.getKey());
                if (bp != null && !bp.blockDisplay() && bp.itemStack() != null) {
                    VirtualPartEntity vpe = entry.getValue();
                    vpe.setItemStack(bp.itemStack());
                    PacketWrapper<?> pkt = vpe.buildItemUpdatePacket();
                    if (pkt != null) {
                        packets.add(pkt);
                    }
                }
            }

            this.broadcastBundle(packets);
        }
    }

    public void refreshRenderedParts() {
        this.rebuildParts();
    }

    public void rebuildHologramForViewers() {
        List<PacketWrapper<?>> destroyPkts = new ArrayList<>();
        if (this.hologramLine != null) {
            destroyPkts.add(VirtualPacketHelper.destroyPacket(this.hologramLine.getEntityId()));
            this.hologramLine = null;
        }

        this.lastHologramByViewer.clear();
        if (this.hologramConfig.isEnabled()) {
            this.hologramLine = new VirtualHologramLine();
        }

        for (UUID uid : List.copyOf(this.viewers)) {
            Player player = Bukkit.getPlayer(uid);
            if (player != null && player.isOnline()) {
                List<PacketWrapper<?>> pkts = new ArrayList<>(destroyPkts);
                if (this.hologramLine != null) {
                    String rendered = NpcAction.applyPlaceholders(player, this, this.hologramConfig.joinedRawText());
                    this.lastHologramByViewer.put(uid, rendered);
                    this.hologramLine
                        .appendSpawnPackets(
                            this.getHologramLocation(),
                            Messages.parse(rendered),
                            this.hologramConfig.getScale(),
                            this.hologramConfig.getBillboard(),
                            this.hologramConfig.getBackgroundColorArgb(),
                            this.hologramConfig.getLineWidth(),
                            this.hologramConfig.isShadow(),
                            this.hologramConfig.isSeeThrough(),
                            this.hologramConfig.getAlignment(),
                            (float)Math.max(1.0, this.viewDistance / 48.0),
                            pkts
                        );
                }

                VirtualPacketHelper.sendBundle(player, pkts);
            }
        }
    }

    public void updateHologramPlaceholders() {
        if (this.hologramLine != null && this.hologramConfig.isEnabled() && !this.viewers.isEmpty()) {
            String template = this.hologramConfig.joinedRawText();

            for (UUID uid : List.copyOf(this.viewers)) {
                Player player = Bukkit.getPlayer(uid);
                if (player != null && player.isOnline()) {
                    String rendered = NpcAction.applyPlaceholders(player, this, template);
                    String prev = this.lastHologramByViewer.get(uid);
                    if (!rendered.equals(prev)) {
                        this.lastHologramByViewer.put(uid, rendered);
                        Component comp = Messages.parse(rendered);
                        VirtualPacketHelper.sendBundle(player, List.of(this.hologramLine.buildTextUpdatePacket(comp)));
                    }
                }
            }
        }
    }

    public void tickAnimation(int sampleIntervalTicks) {
        if (this.currentAnimation != null) {
            long tick = this.animationTickCounter++;
            boolean actionAnimationFinished = this.returnActionAnimationToIdle && (float)tick * 0.05F >= this.currentAnimation.getAnimation().getLengthSec();
            if (!this.currentAnimation.isFinishedAtElapsedTicks(tick) && !actionAnimationFinished) {
                if (tick % sampleIntervalTicks == 0L) {
                    if (!this.viewers.isEmpty()) {
                        Map<String, DisplayTransform> pose = this.currentAnimation.sampleAtElapsedTicks(tick);
                        this.applyPoseAndSend(pose, sampleIntervalTicks);
                    }
                }
            } else {
                BakedAnimation finished = this.currentAnimation;
                this.returnActionAnimationToIdle = false;
                if (this.idleAnimationName != null && !finished.getAnimation().getName().equalsIgnoreCase(this.idleAnimationName)) {
                    BakedAnimation idle = this.model.getAnimation(this.idleAnimationName);
                    if (idle != null) {
                        this.currentAnimation = idle;
                        this.animationTickCounter = 0L;
                        this.applyPoseAndSend(idle.sampleAtElapsedTicks(0L), sampleIntervalTicks);
                        return;
                    }
                }

                this.currentAnimation = null;
                this.animationTickCounter = 0L;
                this.applyPoseAndSend(this.model.getRestPose(), sampleIntervalTicks);
            }
        }
    }

    private void applyCurrentPoseNow(int interpTicks) {
        if (this.model != null) {
            Map<String, DisplayTransform> pose = this.currentAnimation != null
                ? this.currentAnimation.sampleAtElapsedTicks(this.animationTickCounter)
                : this.model.getRestPose();
            this.applyPoseImmediate(pose, interpTicks);
        }
    }

    private void applyPoseImmediate(Map<String, DisplayTransform> pose, int interpTicks) {
        List<PacketWrapper<?>> packets = new ArrayList<>(this.parts.size());

        for (Entry<String, VirtualPartEntity> entry : this.parts.entrySet()) {
            DisplayTransform local = pose.get(entry.getKey());
            if (local != null) {
                VirtualPartEntity part = entry.getValue();
                part.setCurrentTransform(local.withRootYawAndScale(this.yaw, this.scale));
                packets.add(part.buildForcedTransformPacket(interpTicks));
            }
        }

        this.broadcastBundle(packets);
    }

    private void applyPoseAndSend(Map<String, DisplayTransform> pose, int interpTicks) {
        List<PacketWrapper<?>> packets = new ArrayList<>(this.parts.size());

        for (Entry<String, VirtualPartEntity> entry : this.parts.entrySet()) {
            DisplayTransform local = pose.get(entry.getKey());
            if (local != null) {
                VirtualPartEntity part = entry.getValue();
                part.setCurrentTransform(local.withRootYawAndScale(this.yaw, this.scale));
                PacketWrapper<?> pkt = part.buildTransformDeltaIfChanged(interpTicks);
                if (pkt != null) {
                    packets.add(pkt);
                }
            }
        }

        this.broadcastBundle(packets);
    }

    public boolean isWithinViewDistance(Player player) {
        if (player != null && player.isOnline() && this.location.getWorld() != null) {
            return !player.getWorld().equals(this.location.getWorld())
                ? false
                : player.getLocation().distanceSquared(this.location) <= this.viewDistance * this.viewDistance;
        } else {
            return false;
        }
    }

    public boolean isViewer(Player player) {
        return player != null && this.viewers.contains(player.getUniqueId());
    }

    public Set<UUID> getViewersSnapshot() {
        return Set.copyOf(this.viewers);
    }

    public void showTo(Player player) {
        if (player != null && player.isOnline()) {
            if (this.viewers.add(player.getUniqueId())) {
                if (this.playerNpc != null) {
                    this.playerNpc.spawn(player);
                    this.playerNpc.sendEquipment(player, this.equipment);
                }

                List<PacketWrapper<?>> packets = new ArrayList<>(this.parts.size() * 2 + 4);
                if (this.hitboxEnabled) {
                    this.hitbox.appendSpawnPackets(this.location, this.scale, this.yaw, packets);
                }

                for (VirtualPartEntity part : this.parts.values()) {
                    part.appendSpawnPackets(this.location, packets);
                }

                if (this.hologramConfig.isEnabled()) {
                    if (this.hologramLine == null) {
                        this.hologramLine = new VirtualHologramLine();
                    }

                    String rendered = NpcAction.applyPlaceholders(player, this, this.hologramConfig.joinedRawText());
                    this.lastHologramByViewer.put(player.getUniqueId(), rendered);
                    this.hologramLine
                        .appendSpawnPackets(
                            this.getHologramLocation(),
                            Messages.parse(rendered),
                            this.hologramConfig.getScale(),
                            this.hologramConfig.getBillboard(),
                            this.hologramConfig.getBackgroundColorArgb(),
                            this.hologramConfig.getLineWidth(),
                            this.hologramConfig.isShadow(),
                            this.hologramConfig.isSeeThrough(),
                            this.hologramConfig.getAlignment(),
                            (float)Math.max(1.0, this.viewDistance / 48.0),
                            packets
                        );
                }

                VirtualPacketHelper.sendBundle(player, packets);
            }
        }
    }

    public void hideFrom(Player player) {
        if (player != null) {
            if (this.viewers.remove(player.getUniqueId())) {
                this.lastHologramByViewer.remove(player.getUniqueId());
                if (player.isOnline()) {
                    if (this.playerNpc != null) {
                        this.playerNpc.despawn(player);
                    }

                    VirtualPacketHelper.sendBundle(player, List.of(VirtualPacketHelper.destroyPacket(this.collectAllEntityIds())));
                }
            }
        }
    }

    public void destroyForAll() {
        int[] ids = this.collectAllEntityIds();

        for (UUID uid : List.copyOf(this.viewers)) {
            Player player = Bukkit.getPlayer(uid);
            if (player != null && player.isOnline()) {
                if (this.playerNpc != null) {
                    this.playerNpc.despawn(player);
                }

                VirtualPacketHelper.sendBundle(player, List.of(VirtualPacketHelper.destroyPacket(ids)));
            }
        }

        this.viewers.clear();
        this.lastHologramByViewer.clear();
    }

    public boolean matchesEntityId(int entityId) {
        if (this.playerNpc != null && this.playerNpc.getEntityId() == entityId) {
            return true;
        }

        if (this.hitbox.getEntityId() == entityId) {
            return true;
        }

        if (this.hologramLine != null && this.hologramLine.getEntityId() == entityId) {
            return true;
        }

        for (int partId : this.partEntityIds) {
            if (partId == entityId) {
                return true;
            }
        }

        return false;
    }

    public Location getHologramLocation() {
        double modelTop = this.model != null ? Math.max(0.5, this.model.getSourceModel().getBoundsMaxBlocks().y) * this.scale : 1.8 * this.scale;
        double rad = Math.toRadians(180.0 - this.yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double sx = this.hologramConfig.getOffsetX() * this.scale;
        double sz = this.hologramConfig.getOffsetZ() * this.scale;
        double wx = sx * cos + sz * sin;
        double wz = -sx * sin + sz * cos;
        return this.location.clone().add(wx, modelTop + this.hologramConfig.getOffsetY() * this.scale, wz);
    }

    private int[] collectAllEntityIds() {
        int count = this.parts.size() + 1 + (this.hologramLine != null ? 1 : 0);
        int[] ids = new int[count];
        int i = 0;
        ids[i++] = this.hitbox.getEntityId();
        if (this.hologramLine != null) {
            ids[i++] = this.hologramLine.getEntityId();
        }

        for (VirtualPartEntity part : this.parts.values()) {
            ids[i++] = part.getEntityId();
        }

        return ids;
    }

    private void broadcastBundle(List<PacketWrapper<?>> packets) {
        if (packets != null && !packets.isEmpty() && !this.viewers.isEmpty()) {
            for (UUID uid : List.copyOf(this.viewers)) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline()) {
                    VirtualPacketHelper.sendBundle(p, packets);
                } else {
                    this.viewers.remove(uid);
                }
            }
        }
    }

    private static float normalizeYaw(float y) {
        float n = y % 360.0F;
        if (n >= 180.0F) {
            n -= 360.0F;
        }

        if (n < -180.0F) {
            n += 360.0F;
        }

        return n;
    }
}
