package dev.telephoning;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid=Telephoning.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    @SubscribeEvent public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(()->{
            Packets.display=ConsoleScreen::receive;
            PonderIndex.addPlugin(new Lessons());
        });
    }
    static ModelResourceLocation model(String part) {
        return ModelResourceLocation.standalone(Telephoning.id("block/"+part));
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional e) {
        for(Kind kind:Kind.values()) if(kind.module()) e.register(model("module_"+kind.id()));
        for(String led:new String[]{"red","green","amber"}) e.register(model("lamp_"+led));
        for (String id:new String[]{"office_receiver","rotary_receiver","wheel","led","status"})
            e.register(model(id));
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Telephoning.ENTITY.get(),ctx->new MovingParts());
    }
    static final class MovingParts implements BlockEntityRenderer<LineEntity> {
        private void part(String name,PoseStack pose,MultiBufferSource buffers,int light,int overlay,LineEntity be) {
            var client=Minecraft.getInstance();
            var mesh=client.getModelManager().getModel(model(name));
            client.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(Sheets.solidBlockSheet()),
                be.getBlockState(),mesh,1,1,1,light,overlay);
        }
        @Override public void render(LineEntity be,float tick,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
            if (be.getLevel()==null) return;
            pose.pushPose();
            pose.translate(.5,0,.5);
            pose.mulPose(Axis.YP.rotationDegrees(180-be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
            pose.translate(-.5,0,-.5);
            if (be.line.online && (!be.line.ringing || be.getLevel().getGameTime()%10<5))
                part(be.line.kind.phone()?"led":"status",pose,buffers,LightTexture.FULL_BRIGHT,overlay,be);
            if (be.line.kind.phone()) {
                long time=net.minecraft.Util.getMillis();
                float step=Math.min(1,(time-be.frame)/220f);
                be.frame=time;
                be.lift=Math.clamp(be.lift+(be.line.lifted?step:-step),0f,1f);
                pose.pushPose();
                pose.translate(.12*be.lift,.27*be.lift,-.045*be.lift);
                pose.mulPose(Axis.ZP.rotationDegrees(9*be.lift));
                part(be.line.kind.id()+"_receiver",pose,buffers,light,overlay,be);
                pose.popPose();
                if (be.line.kind==Kind.ROTARY) {
                    double t=be.getLevel().getGameTime()-be.line.spinStart+tick;
                    float angle=ConsoleScreen.turn(t,be.line.spin);
                    pose.translate(.5,0,6./16); pose.mulPose(Axis.YP.rotationDegrees(-angle)); pose.translate(-.5,0,-6./16);
                    part("wheel",pose,buffers,light,overlay,be);
                }
            }
            pose.popPose();
        }
    }
}
