package com.onepunchcrafts.minecraft;

import com.mojang.logging.LogUtils;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

import java.util.WeakHashMap;
import java.util.stream.Collectors;

/** Canon immunity includes direct health writes performed outside Forge damage events. */
public final class SaitamaHealthGuard {
    private static final Logger LOGGER=LogUtils.getLogger();
    private static final WeakHashMap<ServerPlayer,Long> LAST_REPORT=new WeakHashMap<>();
    private SaitamaHealthGuard() {}

    public static boolean protects(Entity entity) {
        return HelpUtility.isSaitamaServerSide(entity);
    }

    public static float protectWrite(ServerPlayer player,float requested) {
        float maximum=player.getMaxHealth();
        if(!Float.isFinite(maximum) || maximum<=0)return requested;
        if(!Float.isFinite(requested) || requested<maximum)report(player,requested,maximum);
        return maximum;
    }

    /** Repairs data loaded/assigned without setters, only when the authoritative value differs. */
    public static void maintain(ServerPlayer player) {
        if(!protects(player))return;
        float maximum=player.getMaxHealth();
        if(Float.isFinite(maximum) && maximum>0 && Float.compare(player.getHealth(),maximum)!=0) {
            report(player,player.getHealth(),maximum);
            player.setHealth(maximum);
        }
    }

    private static void report(ServerPlayer player,float requested,float maximum) {
        long now=player.serverLevel().getGameTime();
        Long previous=LAST_REPORT.get(player);
        if(previous!=null && now>=previous && now-previous<600)return;
        LAST_REPORT.put(player,now);
        String caller=StackWalker.getInstance().walk(frames->frames
                .filter(f->!f.getClassName().startsWith("com.onepunchcrafts.")
                        && !f.getClassName().startsWith("org.spongepowered.")
                        && !f.getClassName().startsWith("java.")
                        && !f.getMethodName().startsWith("handler$")
                        && !f.getMethodName().startsWith("modify$"))
                .limit(6).map(f->f.getClassName()+"."+f.getMethodName()+":"+f.getLineNumber())
                .collect(Collectors.joining(" <- ")));
        LOGGER.warn("[onepunchcrafts] blocked direct Saitama health reduction: requested={}, maximum={}, caller={}",
                requested,maximum,caller);
    }
}
