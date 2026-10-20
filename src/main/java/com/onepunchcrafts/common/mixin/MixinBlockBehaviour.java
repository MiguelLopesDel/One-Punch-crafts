package com.onepunchcrafts.common.mixin;

import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.MapCodec;
import com.onepunchcrafts.runtime.combat.SaitamaTraversalMath;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockBehaviour extends StateHolder<Block,BlockState> {
    @Shadow protected abstract BlockState asState();
    protected MixinBlockBehaviour(Block owner,ImmutableMap<Property<?>,Comparable<?>> values,MapCodec<BlockState> codec) {
        super(owner,values,codec);
    }
    @Inject(method="getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at=@At("RETURN"),cancellable=true)
    private void onePunchCrafts$fluidSurface(BlockGetter level,BlockPos pos,CollisionContext collision,
                                             CallbackInfoReturnable<VoxelShape> callback) {
        if(!(collision instanceof EntityCollisionContext context) || !(context.getEntity() instanceof Player player))return;
        var fluid=asState().getFluidState();
        if(fluid.isEmpty() || !HelpUtility.canWalk(player,fluid))return;
        // Interior cells in a fluid column never become solid, even beneath a submerged player.
        boolean exposed=level.getFluidState(pos.above()).isEmpty();
        double height=fluid.getHeight(level,pos),surface=pos.getY()+height;
        if(!SaitamaTraversalMath.supportsFluid(player.getBoundingBox().minY,surface,exposed,player.isShiftKeyDown()))return;
        if(height<=0 || height>1)return;
        callback.setReturnValue(Shapes.or(callback.getReturnValue(),Shapes.box(0,0,0,1,height,1)));
    }
}
