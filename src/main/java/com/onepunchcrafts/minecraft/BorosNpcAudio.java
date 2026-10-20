package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.RegisterSounds;
import com.onepunchcrafts.common.entity.BorosEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Original short mono samples; destruction is batched, never one custom sound per block. */
public final class BorosNpcAudio {
    private static final Map<ServerLevel,Map<Integer,Long>> BREAKS=new WeakHashMap<>();
    public static void swing(BorosEntity owner,boolean heavy) {
        owner.level().playSound(null,owner.blockPosition(),RegisterSounds.BOROS_SWING.get(),SoundSource.HOSTILE,
                heavy?1.0f:.65f,heavy?.8f:1.05f+owner.getRandom().nextFloat()*.12f);
    }
    public static void punch(BorosEntity owner,Vec3 point,boolean heavy) {
        owner.level().playSound(null,point.x,point.y,point.z,(heavy?RegisterSounds.BOROS_HEAVY:RegisterSounds.BOROS_PUNCH).get(),
                SoundSource.HOSTILE,heavy?1.6f:1.1f,.94f+owner.getRandom().nextFloat()*.12f);
    }
    public static void destruction(BorosEntity owner,Vec3 point,int broken,boolean beam) {
        if(broken<=0 || !(owner.level() instanceof ServerLevel level))return;
        long now=level.getGameTime();var times=BREAKS.computeIfAbsent(level,l->new HashMap<>());
        if(now-times.getOrDefault(owner.getId(),Long.MIN_VALUE/2)<6
                || now-times.getOrDefault(-1,Long.MIN_VALUE/2)<2)return;
        if(times.size()>128)times.clear();times.put(owner.getId(),now);times.put(-1,now);
        level.playSound(null,point.x,point.y,point.z,(beam?RegisterSounds.BOROS_BEAM_BREAK:RegisterSounds.BOROS_DEBRIS).get(),
                SoundSource.HOSTILE,Math.min(1.8f,.8f+broken*.025f),.9f+owner.getRandom().nextFloat()*.2f);
    }
    private BorosNpcAudio() {}
}
