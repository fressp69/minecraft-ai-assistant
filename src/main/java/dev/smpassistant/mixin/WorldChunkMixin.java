package dev.smpassistant.mixin;
import dev.smpassistant.AssistantClient;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(WorldChunk.class)
abstract class WorldChunkMixin {
    @Inject(method="setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Lnet/minecraft/block/BlockState;",at=@At("RETURN"))
    private void assistant$changed(BlockPos pos,BlockState state,int flags,CallbackInfoReturnable<BlockState> cir){
        if(cir.getReturnValue()!=null)AssistantClient.blockChanged((WorldChunk)(Object)this,pos);
    }
}
