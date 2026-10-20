package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.runtime.combat.BorosTerrainSweep;
import com.onepunchcrafts.runtime.combat.SaitamaTraversalMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.util.HashMap;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;

/** Server-only adapter: permission-aware physical destruction on already loaded chunks. */
public final class LoadedTerrainDestruction implements BorosTerrainSweep.World {
    private final ServerPlayer player;
    private final double floor;
    private final HashMap<SectionPos,ShortSet> changed=new HashMap<>();
    private final java.util.ArrayList<BlockPos> removed=new java.util.ArrayList<>();
    public LoadedTerrainDestruction(ServerPlayer player,double preservedFloor) {
        this.player=player;this.floor=preservedFloor;
    }
    private static BlockPos pos(BorosTerrainSweep.Cell cell){return new BlockPos(cell.x(),cell.y(),cell.z());}
    private BlockState loaded(BlockPos pos) {
        var level=player.serverLevel();
        if(level.isOutsideBuildHeight(pos))return null;
        for(int x=(pos.getX()-2)>>4;x<=(pos.getX()+2)>>4;x++)
            for(int z=(pos.getZ()-2)>>4;z<=(pos.getZ()+2)>>4;z++)
                if(level.getChunkSource().getChunkNow(x,z)==null)return null;
        return level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4).getBlockState(pos);
    }
    private boolean editable(BlockPos pos,BlockState state) {
        var level=player.serverLevel();
        return state!=null && player.mayBuild() && !player.isSpectator() && !state.hasBlockEntity()
                && state.getDestroySpeed(level,pos)>=0 && state.getDestroySpeed(level,pos)<=100
                && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos)
                && !player.blockActionRestricted(level,pos,player.gameMode.getGameModeForPlayer());
    }
    private boolean floor(BlockPos pos,BlockState state) {
        if(!Double.isFinite(floor))return false;
        var shape=state.getCollisionShape(player.level(),pos);
        return !shape.isEmpty() && SaitamaTraversalMath.preservesFloor(pos.getY()+shape.max(Direction.Axis.Y),floor);
    }
    @Override public BorosTerrainSweep.Kind kind(BorosTerrainSweep.Cell cell) {
        BlockPos pos=pos(cell);
        // Outside the build interval there are no blocks; this is not a missing chunk.
        if(player.level().isOutsideBuildHeight(pos))return BorosTerrainSweep.Kind.AIR;
        var state=loaded(pos);
        if(state==null)return BorosTerrainSweep.Kind.UNLOADED;
        if(state.isAir() || state.getCollisionShape(player.level(),pos).isEmpty() || floor(pos,state))
            return BorosTerrainSweep.Kind.AIR;
        return editable(pos,state)?BorosTerrainSweep.Kind.SOLID:BorosTerrainSweep.Kind.PROTECTED;
    }
    @Override public boolean breakBlock(BorosTerrainSweep.Cell cell) {
        BlockPos pos=pos(cell);var state=loaded(pos);
        if(!editable(pos,state) || floor(pos,state))return false;
        var event=new net.minecraftforge.event.level.BlockEvent.BreakEvent(player.serverLevel(),pos,state,player);
        if(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event))return false;
        var tool=player.getMainHandItem().copy();
        // Normal neighbor updates and loot, without a 64-particle break event for every voxel.
        if(!player.level().setBlock(pos,state.getFluidState().createLegacyBlock(),3,32))return false;
        removed.add(pos.immutable());
        changed.computeIfAbsent(SectionPos.of(pos),ignored->new ShortOpenHashSet()).add(SectionPos.sectionRelativePos(pos));
        if(!player.isCreative()) {
            Block.dropResources(state,player.serverLevel(),pos,null,player,tool,false);
            if(event.getExpToDrop()>0)state.getBlock().popExperience(player.serverLevel(),pos,event.getExpToDrop());
        }
        return true;
    }
    @Override public boolean collides(BorosTerrainSweep.Box b) {
        return !player.level().noCollision(player,new AABB(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ()).deflate(0.001));
    }
    public void flush() {
        if(!removed.isEmpty())player.level().gameEvent(player,net.minecraft.world.level.gameevent.GameEvent.BLOCK_DESTROY,removed.get(0));
        changed.forEach((section,positions)->{
            var chunk=player.serverLevel().getChunkSource().getChunkNow(section.x(),section.z());
            if(chunk!=null)player.connection.send(new net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket(
                    section,positions,chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()))));
        });
        changed.clear();
    }
    public java.util.List<BlockPos> removed(){return java.util.List.copyOf(removed);}

    /** Include unchanged air: a ghost block never enters the normal changed-block broadcaster. */
    public static void resync(ServerPlayer player,BlockPos center) {
        var grouped=new HashMap<SectionPos,ShortSet>();
        for(BlockPos pos:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1))) {
            if(player.level().isOutsideBuildHeight(pos))continue;
            var chunk=player.serverLevel().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk!=null)grouped.computeIfAbsent(SectionPos.of(pos),ignored->new ShortOpenHashSet())
                    .add(SectionPos.sectionRelativePos(pos));
        }
        grouped.forEach((section,positions)->{
            var chunk=player.serverLevel().getChunkSource().getChunkNow(section.x(),section.z());
            if(chunk!=null)player.connection.send(new net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket(
                    section,positions,chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()))));
        });
    }
}
