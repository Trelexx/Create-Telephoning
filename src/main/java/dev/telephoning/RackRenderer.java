package dev.telephoning;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class RackRenderer {
    public static void draw(CEEServerRackBlockEntity rack,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var state=rack.getBlockState();
        var facing=state.getValue(CEEServerRackBlock.FACING);
        var client=Minecraft.getInstance();
        var render=client.getBlockRenderer().getModelRenderer();
        var random=RandomSource.create(0);
        var world=rack.getLevel();
        var out=buffers.getBuffer(world==null?Sheets.solidBlockSheet():RenderType.cutout());
        for(int i=0;i<rack.usableBays();i++) {
            var k=RackState.kind(rack.getBay(i));
            if(k==null) continue;
            var panel=RackState.of(rack);
            pose.pushPose();
            pose.translate(.5,i*.25,.5);
            pose.mulPose(Axis.YP.rotationDegrees(180-facing.toYRot()));
            pose.translate(-.5,0,-.5);
            var mesh=client.getModelManager().getModel(ClientSetup.model("module_"+k.id()));
            if(world==null) render.renderModel(pose.last(),out,state,mesh,1,1,1,light,overlay);
            else {
                // Use the same directional world shading as the native CEE rack renderer.
                // All faces are uncullable inside the rack, including the folded handles.
                for(var quad:mesh.getQuads(null,null,random,ModelData.EMPTY,null)) {
                    Direction normal=quad.getDirection();
                    if(normal.getAxis().isHorizontal())
                        normal=Direction.from2DDataValue(normal.get2DDataValue()+facing.get2DDataValue()+2);
                    float shade=world.getShade(normal,quad.isShade());
                    out.putBulkData(pose.last(),quad,shade,shade,shade,1f,light,overlay);
                }
            }
            long now=rack.getLevel()==null?0:rack.getLevel().getGameTime();
            String led=switch(panel.light(i)) {
                case RackState.READY -> "green";
                case RackState.TRAFFIC -> now%6<3?"green":null;
                case RackState.START -> "amber";
                case RackState.FAULT -> "red";
                default -> null;
            };
            if(led!=null) {
                var lamp=client.getModelManager().getModel(ClientSetup.model("lamp_"+led));
                // The idle lens is part of the unlit face. The active two-by-two
                // lens keeps its texture at full light even in a dark equipment room.
                for(var quad:lamp.getQuads(null,null,random,ModelData.EMPTY,null))
                    out.putBulkData(pose.last(),quad,1f,1f,1f,1f,LightTexture.FULL_BRIGHT,overlay);
            }
            pose.popPose();
        }
    }
}
