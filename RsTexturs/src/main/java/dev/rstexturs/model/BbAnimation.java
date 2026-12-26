package dev.rstexturs.model;

import java.util.List;
import java.util.Map;

public final class BbAnimation {
    private final String name;
    private final BbAnimation.LoopMode loopMode;
    private final float lengthSec;
    private final Map<String, BbAnimation.BoneTimeline> timelinesByUuid;
    private final Map<String, BbAnimation.BoneTimeline> timelinesByName;

    public BbAnimation(
        String name,
        BbAnimation.LoopMode loopMode,
        float lengthSec,
        Map<String, BbAnimation.BoneTimeline> timelinesByUuid,
        Map<String, BbAnimation.BoneTimeline> timelinesByName
    ) {
        this.name = name;
        this.loopMode = loopMode;
        this.lengthSec = Math.max(0.0F, lengthSec);
        this.timelinesByUuid = Map.copyOf(timelinesByUuid);
        this.timelinesByName = Map.copyOf(timelinesByName);
    }

    public String getName() {
        return this.name;
    }

    public BbAnimation.LoopMode getLoopMode() {
        return this.loopMode;
    }

    public float getLengthSec() {
        return this.lengthSec;
    }

    public Map<String, BbAnimation.BoneTimeline> getTimelinesByUuid() {
        return this.timelinesByUuid;
    }

    public BbAnimation.BoneTimeline findTimeline(String boneUuid, String boneName) {
        BbAnimation.BoneTimeline byUuid = boneUuid != null ? this.timelinesByUuid.get(boneUuid) : null;
        if (byUuid != null) {
            return byUuid;
        } else {
            return boneName != null ? this.timelinesByName.get(boneName.toLowerCase()) : null;
        }
    }

    public boolean usesMolang() {
        for (BbAnimation.BoneTimeline tl : this.timelinesByUuid.values()) {
            if (tl.usesMolang()) {
                return true;
            }
        }

        return false;
    }

    public record BoneTimeline(
        String boneUuid, String boneName, boolean quaternionInterpolation, List<BbKeyframe> rotation, List<BbKeyframe> position, List<BbKeyframe> scale
    ) {
        public boolean usesMolang() {
            return anyMolang(this.rotation) || anyMolang(this.position) || anyMolang(this.scale);
        }

        private static boolean anyMolang(List<BbKeyframe> frames) {
            for (BbKeyframe kf : frames) {
                if (kf.usesMolang()) {
                    return true;
                }
            }

            return false;
        }
    }

    public enum LoopMode {
        LOOP,
        ONCE,
        HOLD;

        public static BbAnimation.LoopMode parse(String raw) {
            if (raw == null) {
                return ONCE;
            }

            return switch (raw.toLowerCase()) {
                case "loop" -> LOOP;
                case "hold", "hold_on_last_frame" -> HOLD;
                default -> ONCE;
            };
        }
    }
}
