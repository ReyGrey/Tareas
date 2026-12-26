package dev.rstexturs.anim;

import dev.rstexturs.model.BbAnimation;
import dev.rstexturs.model.BbCube;
import dev.rstexturs.model.BbModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BakedAnimation {
    private final BbAnimation animation;
    private final BbModel model;
    private final Map<String, Boolean> blockDisplayCubes;
    private final int sampleIntervalTicks;
    private final List<Map<String, DisplayTransform>> frames;
    private final boolean precomputed;

    private BakedAnimation(
        BbAnimation animation,
        BbModel model,
        Map<String, Boolean> blockDisplayCubes,
        int sampleIntervalTicks,
        List<Map<String, DisplayTransform>> frames,
        boolean precomputed
    ) {
        this.animation = animation;
        this.model = model;
        this.blockDisplayCubes = blockDisplayCubes;
        this.sampleIntervalTicks = Math.max(1, sampleIntervalTicks);
        this.frames = frames;
        this.precomputed = precomputed;
    }

    public static BakedAnimation bake(
        BbModel model, BbAnimation animation, Map<String, Boolean> blockDisplayCubes, int sampleIntervalTicks, boolean allowPrecompute
    ) {
        int stepTicks = Math.max(1, sampleIntervalTicks);
        float len = animation.getLengthSec();
        if (allowPrecompute && !(len <= 0.0F) && (!animation.usesMolang() || animation.getLoopMode() != BbAnimation.LoopMode.LOOP)) {
            float dtSec = stepTicks * 0.05F;
            int frameCount = Math.max(2, (int)Math.ceil(len / dtSec) + 1);
            List<Map<String, DisplayTransform>> frames = new ArrayList<>(frameCount);
            Map<String, DisplayTransform> prev = null;

            for (int i = 0; i < frameCount; i++) {
                float t = Math.min(len, i * dtSec);
                Map<String, DisplayTransform> raw = BoneTransformSolver.solvePose(model, animation, t, blockDisplayCubes);
                if (prev != null) {
                    Map<String, DisplayTransform> aligned = new LinkedHashMap<>(raw.size());

                    for (BbCube cube : model.getAllCubes()) {
                        String uuid = cube.getUuid();
                        DisplayTransform cur = raw.get(uuid);
                        if (cur != null) {
                            aligned.put(uuid, cur.alignHemisphere(prev.get(uuid)));
                        }
                    }

                    raw = aligned;
                }

                frames.add(raw);
                prev = raw;
            }

            return new BakedAnimation(animation, model, blockDisplayCubes, stepTicks, List.copyOf(frames), true);
        } else {
            return new BakedAnimation(animation, model, blockDisplayCubes, stepTicks, List.of(), false);
        }
    }

    public BbAnimation getAnimation() {
        return this.animation;
    }

    public int getSampleIntervalTicks() {
        return this.sampleIntervalTicks;
    }

    public boolean isPrecomputed() {
        return this.precomputed;
    }

    public int getFrameCount() {
        return this.frames.size();
    }

    public Map<String, DisplayTransform> sampleAtElapsedTicks(long elapsedTicks) {
        if (this.precomputed && !this.frames.isEmpty()) {
            int rawIdx = (int)(elapsedTicks / this.sampleIntervalTicks);

            int idx = switch (this.animation.getLoopMode()) {
                case LOOP -> rawIdx % Math.max(1, this.frames.size() - 1);
                case HOLD -> Math.min(rawIdx, this.frames.size() - 1);
                case ONCE -> Math.min(rawIdx, this.frames.size() - 1);
            };
            return this.frames.get(idx);
        } else {
            float elapsedSec = (float)elapsedTicks * 0.05F;
            float len = this.animation.getLengthSec();
            float sampleTime = elapsedSec;
            if (len > 0.0F) {
                sampleTime = switch (this.animation.getLoopMode()) {
                    case LOOP -> elapsedSec % len;
                    case HOLD, ONCE -> Math.min(elapsedSec, len);
                };
            }

            return BoneTransformSolver.solvePose(this.model, this.animation, sampleTime, this.blockDisplayCubes);
        }
    }

    public boolean isFinishedAtElapsedTicks(long elapsedTicks) {
        if (this.animation.getLoopMode() != BbAnimation.LoopMode.ONCE) {
            return false;
        }

        float len = this.animation.getLengthSec();
        return len <= 0.0F ? true : (float)elapsedTicks * 0.05F >= len;
    }
}
