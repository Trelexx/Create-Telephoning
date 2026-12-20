package dev.telephoning.mixin;

import dev.telephoning.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(value=CEEServerRackBlock.class,remap=false)
public abstract class RackBlockMixin {
    @Inject(method="useItemOn",at=@At("RETURN"))
    private void telephoning$install(ItemStack item,BlockState state,Level level,BlockPos pos,Player player,
          InteractionHand hand,BlockHitResult hit,CallbackInfoReturnable<ItemInteractionResult> ci) {
        if (ci.getReturnValue().consumesAction() && level instanceof ServerLevel sl && player instanceof ServerPlayer p)
            RackState.installed(sl,pos,hit,p);
    }
    @Inject(method="useWithoutItem",at=@At("HEAD"),cancellable=true)
    private void telephoning$console(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit,CallbackInfoReturnable<InteractionResult> ci) {
        if (RackState.interact(level,pos,hit,player)) ci.setReturnValue(InteractionResult.sidedSuccess(level.isClientSide));
    }
    @Inject(method="onRemove",at=@At("HEAD"))
    private void telephoning$broken(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving,CallbackInfo ci) {
        if (!state.is(next.getBlock())) RackState.destroy(level,pos);
    }
}
