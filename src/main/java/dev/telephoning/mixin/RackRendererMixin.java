package dev.telephoning.mixin;

import dev.telephoning.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.client.CEEServerRackRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

@Mixin(value=CEEServerRackRenderer.class,remap=false)
public abstract class RackRendererMixin {
    @Unique private static final String CT_RENDER="render(Lcom/newclear/ccceaddon/block/entity/CEEServerRackBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";
    @Redirect(method=CT_RENDER,at=@At(value="INVOKE",target="Lcom/newclear/ccceaddon/block/entity/CEEServerRackBlockEntity;kindOf(I)Lcom/newclear/ccceaddon/block/entity/CEEServerRackBlockEntity$Kind;"))
    private CEEServerRackBlockEntity.Kind telephoning$skipStockFace(CEEServerRackBlockEntity rack,int bay) {
        return rack.getBay(bay).getItem() instanceof RackItem?CEEServerRackBlockEntity.Kind.NONE:rack.kindOf(bay);
    }
    @Inject(method=CT_RENDER,at=@At("TAIL"))
    private void telephoning$panels(CEEServerRackBlockEntity rack,float tick,PoseStack pose,MultiBufferSource buffers,int light,int overlay,CallbackInfo ci) {
        RackRenderer.draw(rack,pose,buffers,light,overlay);
    }
}
