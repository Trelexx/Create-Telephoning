package dev.telephoning.mixin;

import dev.telephoning.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(value=CEEServerRackBlockEntity.class,remap=false)
public abstract class RackEntityMixin implements RackAccess {
    @Unique private RackState telephoning$data;
    @Override public RackState telephoning$state() {
        if(telephoning$data==null) telephoning$data=new RackState();
        return telephoning$data;
    }
    // CEE 1.0.43 selects a fixed electrical backplane using a closed enum.
    @Inject(method="kindOfItem",at=@At("HEAD"),cancellable=true)
    private static void telephoning$hardware(ItemStack stack,CallbackInfoReturnable<CEEServerRackBlockEntity.Kind> ci) {
        if (stack.getItem() instanceof RackItem) ci.setReturnValue(CEEServerRackBlockEntity.Kind.HUB);
    }
    @Inject(method="serverTick",at=@At("TAIL"))
    private static void telephoning$tick(Level level,BlockPos pos,BlockState state,CEEServerRackBlockEntity rack,CallbackInfo ci) {
        if (level instanceof ServerLevel sl) RackState.tick(rack,sl);
    }
    @Inject(method="setBay",at=@At("HEAD"))
    private void telephoning$replace(int bay,ItemStack next,CallbackInfo ci) {
        var rack=(CEEServerRackBlockEntity)(Object)this;
        if(rack.getBay(bay)!=next && rack.getBay(bay).getItem() instanceof RackItem)
            telephoning$state().changing(rack,bay);
    }
    @Inject(method="setRemoved",at=@At("HEAD"))
    private void telephoning$unload(CallbackInfo ci) {
        if (telephoning$data!=null) telephoning$data.detach((CEEServerRackBlockEntity)(Object)this);
    }
    @Inject(method="saveAdditional",at=@At("TAIL"))
    private void telephoning$save(CompoundTag tag,HolderLookup.Provider lookup,CallbackInfo ci) {
        if (telephoning$data!=null) telephoning$data.save(tag);
    }
    @Inject(method="loadAdditional",at=@At("TAIL"))
    private void telephoning$load(CompoundTag tag,HolderLookup.Provider lookup,CallbackInfo ci) {
        telephoning$state().load(tag);
    }
    @Inject(method="getUpdateTag",at=@At("RETURN"))
    private void telephoning$update(HolderLookup.Provider lookup,CallbackInfoReturnable<CompoundTag> ci) {
        if (telephoning$data!=null) telephoning$data.update(ci.getReturnValue());
    }
}
