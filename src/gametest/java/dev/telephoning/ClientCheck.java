package dev.telephoning;
import net.minecraft.client.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.client.CEEServerRackRenderer;
import com.newclear.ccceaddon.registry.CCEERegistries;
import net.minecraft.core.BlockPos;
import com.mojang.math.Axis;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Telephoning.ID,value=Dist.CLIENT)
public class ClientCheck {
    static int tick;
    @SubscribeEvent public static void onTick(ClientTickEvent.Post e) throws Exception {
        var mc=Minecraft.getInstance();
        if(ClientCheckGallery.active) {ClientCheckGallery.run(mc);return;}
        if(tick>=230 && Boolean.getBoolean("telephoning.live")){ClientCheckWorld.tick(mc);return;}
        if (!Boolean.getBoolean("telephoning.preview") || mc.getOverlay()!=null || mc.screen==null) return;
        tick++;
        if (tick==20) {
            var scenes=net.createmod.ponder.foundation.PonderIndex.getSceneAccess();
            for (Kind k:Kind.values()) {
                if (!scenes.doScenesExistForId(Telephoning.id(k.id()))) throw new AssertionError("Missing Ponder "+k);
            }
            for (String id:new String[]{"local","trunk"}) {
                var schematic=net.createmod.ponder.foundation.registration.PonderSceneRegistry.loadSchematic(Telephoning.id(id));
                if (schematic.getSize().getX()!=7) throw new AssertionError("Broken schematic "+id);
            }
            System.out.println("CT preview: both Ponder structures loaded; seven entries registered");
            mc.setScreen(new Parts());
        }
        if(tick==185) mc.screen.mouseClicked(mc.screen.width/2+111,mc.screen.height/2-39,0);
        if (tick==50 || tick==80 || tick==110 || tick==140 || tick==170 || tick==200 || tick==230) {
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(new java.io.File("preview-"+tick+".png"));
            }
            if(tick==200){mc.setScreen(new Compare());return;}
            if(tick==230){if(Boolean.getBoolean("telephoning.live"))ClientCheckWorld.start(mc);else mc.stop();return;}
            if(tick==140){mc.setScreen(new Cabinet());return;}
            var v=new Packets.View();
            v.open=true;v.kind=tick==50?Kind.OFFICE:tick==80?Kind.ROTARY:Kind.EXCHANGE;
            v.number="400-101";v.dial="102";v.volume=8;v.voice=true;v.online=true;v.state="dialing";
            v.events.add("> 401-101   34 s");v.events.add("! 400-102    --");v.missed=1;
            v.admin=true;v.code="400";v.host="12, 64, 18";v.pages=1;v.ports=3;v.volts=120;
            v.rows.add("1|+ 400-101    5, 64, 8");v.rows.add("2|+ 400-102    14, 64, 8");v.automatic=true;
            if(v.kind==Kind.EXCHANGE) v.state="idle";
            if(v.kind==Kind.EXCHANGE) {
                v.bay=0;v.owner=true;v.led=2;v.enabled=true;v.load=76;v.supply="bus";v.operations=31;v.contacts=13;v.operation="lookup";
            }
            ConsoleScreen.receive(v);

        }
    }
    private static class Cabinet extends Screen {
        final CEEServerRackBlockEntity rack;
        final CEEServerRackRenderer renderer=new CEEServerRackRenderer(null);
        Cabinet() {
            super(Component.literal("CT"));
            rack=new CEEServerRackBlockEntity(BlockPos.ZERO,CCEERegistries.CEE_SERVER_RACK_BLOCK.get().defaultBlockState().setValue(CEEServerRackBlock.CAP,false));
            for(int i=0;i<4;i++) rack.setBay(i,new ItemStack(Telephoning.ITEMS.get(Kind.values()[i]).get()));
            var tag=new net.minecraft.nbt.CompoundTag();
            tag.putIntArray("TelephoningLights",new int[]{2,2,1,4});
            RackState.of(rack).load(tag);
        }
        public void render(GuiGraphics g,int mx,int my,float t) {
            g.fill(0,0,width,height,0xff292932);
            g.flush();
            var mc=Minecraft.getInstance();
            var buffers=mc.renderBuffers().bufferSource();
            var pose=g.pose();
            pose.pushPose();
            pose.translate(width/2f,height/2f,150);
            float size=height*.74f;
            pose.scale(size,-size,size);
            pose.mulPose(Axis.XP.rotationDegrees(11));
            pose.mulPose(Axis.YP.rotationDegrees(200));
            pose.translate(-.5,-.5,-.5);
            mc.getBlockRenderer().renderSingleBlock(rack.getBlockState(),pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            renderer.render(rack,t,pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
            g.flush();
        }
    }
    private static class Compare extends Screen {
        Compare() {super(Component.literal("CEE / Telephoning"));}
        final ItemStack[] parts={
            new ItemStack(CCEERegistries.CEE_COMPUTER_MODULE_BLOCK.get()),
            new ItemStack(Telephoning.ITEMS.get(Kind.EXCHANGE).get()),
            new ItemStack(Telephoning.ITEMS.get(Kind.SERVER).get()),
            new ItemStack(CCEERegistries.CEE_DATA_HUB_BLOCK.get()),
            new ItemStack(Telephoning.ITEMS.get(Kind.SWITCH).get()),
            new ItemStack(Telephoning.ITEMS.get(Kind.GATEWAY).get())};
        final String[] labels={"CEE  /  CPU","АТС","Сервер","CEE  /  Data Hub","Коммутатор","Шлюз"};
        @Override public void render(GuiGraphics g,int mx,int my,float t) {
            var mc=Minecraft.getInstance();
            var buffers=mc.renderBuffers().bufferSource();
            var pose=g.pose();
            g.fill(0,0,width,height,0xff292932);
            g.fill(width/3,12,width/3+1,height-12,0xff514f50);
            for(int i=0;i<6;i++) {
                int x=(1+2*(i%3))*width/6,y=(1+2*(i/3))*height/4;
                g.flush();
                var mesh=mc.getItemRenderer().getModel(parts[i],null,null,0);
                if(mesh==mc.getModelManager().getMissingModel()) throw new AssertionError("Missing "+labels[i]);
                float size=Math.min(height*.48f,width*.255f);
                pose.pushPose();
                pose.translate(x,y-8,150);
                pose.scale(size,-size,size);
                pose.mulPose(Axis.XP.rotationDegrees(23));
                pose.mulPose(Axis.YP.rotationDegrees(198));
                pose.translate(-.5,-.125,-.45);
                mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                    buffers.getBuffer(Sheets.solidBlockSheet()),null,mesh,1,1,1,
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                pose.popPose();
                g.flush();
                float caption=Math.min(height/240f,width/427f);
                pose.pushPose();
                pose.translate(x,y+height*.174f,0);
                pose.scale(caption,caption,1);
                g.drawCenteredString(font,labels[i],0,0,i%3==0?0xffbead95:0xffe6ddce);
                pose.popPose();
            }
        }
    }
    private static class Parts extends Screen {
        Parts() {super(Component.literal("CT"));}
        public void render(GuiGraphics g,int mx,int my,float t) {
            g.fill(0,0,width,height,0xff303135);
            for(Kind k:Kind.values()) {
                int i=k.ordinal();
                int a=width/2+(i<5?(i-2)*74:(i==5?-63:63));
                int b=height/2+(i<5?-49:40);
                g.pose().pushPose(); g.pose().translate(a,b,0);
                float size=i<5?4.25f:7f;
                g.pose().scale(size,size,1);
                g.renderItem(new ItemStack(Telephoning.ITEMS.get(k).get()),-8,-8);
                g.pose().popPose();
            }
        }
    }
}
