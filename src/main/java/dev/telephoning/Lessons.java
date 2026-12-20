package dev.telephoning;

import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.*;
import net.createmod.ponder.api.scene.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

final class Lessons implements PonderPlugin {
    public String getModId() {return Telephoning.ID;}
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> h) {
        for (Kind k:Kind.values()) {
            if (k!=Kind.GATEWAY) h.addStoryBoard(Telephoning.id(k.id()),"local",Lessons::local);
            if (!k.phone()) h.addStoryBoard(Telephoning.id(k.id()),"trunk",Lessons::trunk);
        }
    }
    private static void stage(SceneBuilder scene,SceneBuildingUtil util,String id,String name) {
        scene.title(id,name); scene.configureBasePlate(0,0,7); scene.showBasePlate(); scene.idle(8);
        scene.world().showSection(util.select().fromTo(0,1,0,6,1,6),Direction.DOWN); scene.idle(12);
    }
    private static void line(SceneBuilder s,int x,int z,int u,int v,String text) {
        var a=new Vec3(x+.5,1.8,z+.5); var b=new Vec3(u+.5,1.8,v+.5);
        s.overlay().showBigLine(PonderPalette.GREEN,a,b,75);
        s.overlay().showText(75).text(text).pointAt(b).placeNearTarget().attachKeyFrame();
        s.idle(85);
    }
    private static void local(SceneBuilder s,SceneBuildingUtil u) {
        stage(s,u,"local","A local telephone exchange");
        line(s,5,3,5,1,"Supply 120 V to the server and exchange. Join their DATA ports with a CEE data cable.");
        line(s,5,1,3,1,"Wire a powered switch to the exchange. Use separate ports.");
        line(s,1,1,3,1,"Connect each phone to the switch. Phones draw power from the line.");
        line(s,3,1,3,4,"Open a phone, dial the other extension and pick up at the far end.");
        s.markAsFinished();
    }
    private static void trunk(SceneBuilder s,SceneBuildingUtil u) {
        stage(s,u,"trunk","Calling another exchange");
        line(s,1,5,1,3,"Give each exchange a different code and a working server.");
        line(s,1,3,3,3,"Connect the two exchanges through a powered gateway.");
        line(s,3,3,5,3,"Allow this peer at both ends. Dial its code followed by the extension.");
        s.markAsFinished();
    }
}
