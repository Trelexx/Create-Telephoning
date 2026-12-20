package dev.telephoning;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** A brass bezel around an LCD and mechanical controls. All coordinates in GUI pixels. */
final class ConsoleScreen extends Screen {
    private static final int PAPER=0xFFF9E5BB,INK=0xFF202C2B,BRASS=0xFFAF7841,DARK=0xFF302B2C,
        IRON=0xFF495054, GREEN=0xFF357866,RED=0xFF97483D,LCD=0xFFA0B58C,BLACK=0xFF17191D;
    private static final String[] TABS={"numbers","calls","log","routes","panel"};
    private record Hit(int x,int y,int w,int h,Runnable run) {
        boolean inside(double a,double b){return a>=x && b>=y && a<x+w && b<y+h;}
    }
    private final List<Hit> hits=new ArrayList<>();
    private Packets.View v;
    private int x,y,tab,scroll,spin;
    private double mx,my;
    private long wind;
    private boolean closed,editCode,inbox;
    private String confirmDelete="";
    private String selected="",input="";
    private ConsoleScreen(Packets.View v) {super(Component.translatable("block.create_telephoning."+v.kind.id())); this.v=v;}
    static void receive(Packets.View v) {
        var mc=Minecraft.getInstance();
        if (v.open) mc.setScreen(new ConsoleScreen(v));
        else if (mc.screen instanceof ConsoleScreen c && c.v.session==v.session) {
            if (v.close) {c.closed=true; mc.setScreen(null);}
            else c.v=v;
        }
    }
    private static String tr(String code) {return Component.translatable("tel."+code).getString();}
    @Override public boolean isPauseScreen() {return false;}
    @Override public void removed() {
        if (!closed && Minecraft.getInstance().getConnection()!=null) send("close","");
        closed=true;
    }
    private void send(String action,String value) {
        PacketDistributor.sendToServer(new Packets.Command(v.session,action,value));
    }
    static float turn(double t,int n) {
        if (n<1 || t<0 || t>=7+2*n) return 0;
        double w=3+n*.25;
        return (float)((30+n*27)*(t<w?Math.sin(1.5708*t/w):1-(t-w)/(7+2*n-w)));
    }
    private void digit(int n) {
        if (inbox || mailActive()) return;
        if (v.kind==Kind.ROTARY) {
            if (Util.getMillis()-wind<(7+2*spin)*50L) return;
            spin=n==0?10:n; wind=Util.getMillis();
        }
        send("digit",Integer.toString(n));
    }
    private void fill(GuiGraphics g,int a,int b,int w,int h,int color) {g.fill(a,b,a+w,b+h,color);}
    private void bevel(GuiGraphics g,int a,int b,int w,int h,int color) {
        fill(g,a,b,w,h,BLACK); fill(g,a+1,b+1,w-2,h-2,color);
        fill(g,a+1,b+1,w-2,1,0x55FFFFFF); fill(g,a+1,b+1,1,h-2,0x32FFFFFF);
        fill(g,a+1,b+h-3,w-2,2,0x44000000);
    }
    private void text(GuiGraphics g,String t,int a,int b,int w,int color) {
        g.drawString(font,font.plainSubstrByWidth(t,w),a,b,color,false);
    }
    private void button(GuiGraphics g,int a,int b,int w,int h,String label,int color,Runnable run) {
        var hit=new Hit(a,b,w,h,run); hits.add(hit);
        bevel(g,a,b,w,h,color);
        if (hit.inside(mx,my)) fill(g,a+1,b+1,w-2,h-3,0x36FFFFFF);
        String t=font.plainSubstrByWidth(label,w-4);
        g.drawString(font,t,a+(w-font.width(t))/2,b+(h-9)/2,PAPER,false);
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        renderTransparentBackground(g);
        x=(width-308)/2; y=(height-220)/2; mx=mouseX-x; my=mouseY-y; hits.clear();
        g.pose().pushPose(); g.pose().translate(x,y,0);
        fill(g,3,4,308,220,0x77000000); bevel(g,0,0,308,220,BRASS); bevel(g,4,4,300,212,DARK);
        for(int a:new int[]{7,296}) for(int b:new int[]{8,206}) {
            bevel(g,a,b,5,5,0xFF969086); fill(g,a+1,b+2,3,1,BLACK);
        }
        text(g,title.getString(),17,11,214,PAPER);
        int led=v.bay<0?(v.online?0xFF86EEAF:0xFFE67155):switch(v.led) {
            case 1->0xffffbc50;case 2->0xff88ed92;case 3->Util.getMillis()%300<150?0xff88ed92:BLACK;
            case 4->0xfff67052;default->BLACK;};
        fill(g,232,11,6,6,led);
        text(g,v.kind.phone()?"CT "+(v.kind==Kind.OFFICE?"12":"04"):v.volts+" V",244,11,38,PAPER);
        button(g,282,7,12,14,"x",RED,this::onClose);
        if (v.kind.phone()) phone(g); else cabinet(g);
        g.pose().popPose();
    }
    private void phone(GuiGraphics g) {
        bevel(g,13,25,282,48,LCD);
        text(g,v.number.isEmpty()?"---":v.number,21,32,115,INK);
        text(g,tr(v.notice.isEmpty()?v.state:v.notice),143,32,146,INK);
        text(g,v.peer.isEmpty()?(v.dial.isEmpty()?"_":v.dial):v.peer,21,49,121,INK);
        text(g,v.state.equals("connected")?String.format(Locale.ROOT,"%02d:%02d",v.seconds/60,v.seconds%60):
            tr("missed")+" "+v.missed,143,49,146,INK);
        if (!v.voice && !v.notice.equals("novoice")) text(g,tr("novoice"),21,61,265,0xFF6D3826);
        if(v.state.equals("incoming") || v.state.equals("busy") || !v.owner || !v.mailAllowed) inbox=false;
        if(mailActive()) {recorder(g);return;}
        if(inbox && v.owner && v.mailAllowed && !v.up) {mailbox(g);return;}
        if (v.kind==Kind.ROTARY) rotary(g); else keypad(g);
        button(g,156,79,67,22,tr(v.state.equals("incoming")?"answer":v.kind==Kind.ROTARY?"lift":"call"),GREEN,()->send("up",""));
        button(g,226,79,67,22,tr("hang"),RED,()->send("down",""));
        button(g,156,104,23,17,"-",IRON,()->send("volume","-"));
        button(g,270,104,23,17,"+",IRON,()->send("volume","+"));
        for(int i=0;i<10;i++) fill(g,183+8*i,108,6,8,i<v.volume?LCD:BLACK);
        if (v.kind==Kind.OFFICE)
            button(g,156,124,137,17,tr("again"),BRASS,()->send("again",""));
        else text(g,tr("pause"),159,128,134,PAPER);
        boolean mail=v.owner && v.mailAllowed && !v.up && !v.state.equals("busy") && !v.state.equals("incoming");
        button(g,156,144,mail?68:137,16,tr("history")+" "+v.events.size(),IRON,()->{scroll=0;send("read","");});
        if(mail) button(g,225,144,68,16,tr("mail")+" "+v.unread,v.unread>0?GREEN:BRASS,()->{inbox=true;confirmDelete="";});
        list(g,v.events,158,165,134,4);
    }
    private boolean mailActive() {
        return switch(v.state) {case "offer","greeting","recording","draft","playing"->true;default->false;};
    }
    private void mailRow(GuiGraphics g,int y,String id,String name) {
        boolean confirm=id.equals(confirmDelete);
        bevel(g,14,y,142,15,BLACK);
        text(g,name,19,y+3,132,name.startsWith("*")?0xff96efb2:PAPER);
        button(g,158,y,68,15,tr("listen"),GREEN,()->{confirmDelete="";send("mailPlay",id);});
        button(g,228,y,66,15,tr(confirm?"sure":"delete"),RED,()->{
            if(confirm){send("mailDelete",id);confirmDelete="";}else confirmDelete=id;
        });
    }
    private void mailbox(GuiGraphics g) {
        text(g,tr("machine"),15,82,109,PAPER);
        int[] delays={0,5,10,20};
        for(int i=0;i<4;i++) {
            int delay=delays[i];
            button(g,126+i*42,77,41,17,delay==0?tr("off"):delay+tr("sec"),
                v.answerDelay==delay?GREEN:IRON,()->send("mailDelay",Integer.toString(delay)));
        }
        if(v.greeting) mailRow(g,96,"greeting",tr("greeting"));
        else button(g,14,96,280,15,tr("greetRecord"),BRASS,()->send("mailGreet",""));
        if(v.inbox.isEmpty()) text(g,tr("noMessages"),22,141,255,LCD);
        for(int i=0;i<v.inbox.size();i++) {
            String[] parts=v.inbox.get(i).split("[|]",2);
            mailRow(g,113+i*15,parts[0],parts[1]);
        }
        button(g,14,190,103,16,tr("return"),IRON,()->inbox=false);
        text(g,tr("mailCount")+" "+v.inbox.size()+"/"+MailData.CAPACITY,126,194,163,PAPER);
    }
    private void recorder(GuiGraphics g) {
        boolean offer=v.state.equals("offer"),playing=v.state.equals("playing"),record=v.state.equals("recording");
        boolean outgoing=!v.peer.isEmpty();
        bevel(g,14,79,280,90,BLACK);
        String line=tr(playing?"playing":outgoing?"machine":"greeting");
        if(playing) {
            if(v.playing.equals("greeting")) line=tr("greeting");
            else for(var row:v.inbox) if(row.startsWith(v.playing+"|")) line+="   "+row.split("[|]",2)[1];
        }
        text(g,line,26,90,255,0xff9bdbb7);
        String help=switch(v.state) {
            case "offer"->"leave";case "playing"->"privatePlay";case "greeting"->"greeting";
            case "recording"->"talk";default->"draftHelp";};
        text(g,tr(help)+(v.state.equals("draft")?" "+Math.max(0,30-v.seconds)+tr("sec"):""),26,107,258,PAPER);
        if(record || v.state.equals("draft")) {
            int remaining=Math.max(0,v.limit-v.seconds);
            if(record) {
                for(int i=0;i<20;i++) fill(g,27+i*10,127,8,7,i*v.limit<remaining*20?GREEN:IRON);
                text(g,remaining+tr("sec"),235,126,48,PAPER);
                if(Util.getMillis()%1000<600) disk(g,275,93,4,0xffff5747);
            }
            text(g,tr("storeHint"),26,148,259,LCD);
            button(g,14,175,record?94:140,27,tr(outgoing?"send":"saveMail"),GREEN,()->send("mailSave",""));
            if(record) button(g,110,175,90,27,tr("stop"),IRON,()->send("mailStop",""));
            button(g,record?202:156,175,record?92:138,27,tr("discard"),RED,()->send("down",""));
        } else if(offer) {
            text(g,tr("storeHint"),26,138,260,LCD);
            button(g,14,175,152,27,tr("record"),GREEN,()->send("mailRecord",""));
            button(g,168,175,126,27,tr("hang"),RED,()->send("down",""));
        } else {
            text(g,v.seconds+tr("sec"),26,133,56,PAPER);
            button(g,14,175,44,27,"-",IRON,()->send("volume","-"));
            text(g,v.volume*10+"%",69,184,39,PAPER);
            button(g,110,175,44,27,"+",IRON,()->send("volume","+"));
            button(g,156,175,138,27,tr(playing?"stop":"hang"),RED,()->send("down",""));
        }
    }
    private void keypad(GuiGraphics g) {
        bevel(g,13,78,136,127,IRON);
        for (int i=0;i<12;i++) {
            int n=(i+1)%10;
            int a=19+i%3*42,b=84+i/3*29;
            if (i==9) button(g,a,b,39,26,"<",RED,()->send("back",""));
            else if (i==11) button(g,a,b,39,26,"#",GREEN,()->send("up",""));
            else {
                int digit=i==10?0:n;
                button(g,a,b,39,26,""+digit,0xFF655E55,()->digit(digit));
            }
        }
    }
    private void disk(GuiGraphics g,int a,int b,int radius,int color) {
        for(int i=-radius;i<=radius;i++){
            int r=(int)Math.sqrt(radius*radius-i*i); fill(g,a-r,b+i,2*r+1,1,color);
        }
    }
    private void rotary(GuiGraphics g) {
        int a=81,b=141;
        disk(g,a,b,63,BLACK); disk(g,a,b,61,0xFFD9C396);
        disk(g,a,b,56,0xFF876747); disk(g,a,b,52,0xFFBB985D);
        disk(g,a,b,28,INK); disk(g,a,b,25,PAPER);
        text(g,"CT",a-6,b-10,23,INK); text(g,"04",a-6,b+1,23,INK);
        double t=(Util.getMillis()-wind)/50d;
        float angle=turn(t,spin);
        for (int i=1;i<=10;i++) {
            double theta=Math.toRadians(-10-i*27+angle);
            int dx=a+(int)Math.round(43*Math.cos(theta)),dy=b+(int)Math.round(43*Math.sin(theta));
            int n=i%10;
            var hit=new Hit(dx-9,dy-9,19,19,()->digit(n));
            disk(g,dx,dy,10,BLACK); disk(g,dx,dy,8,hit.inside(mx,my)?0xFFFFEDBA:IRON);
            text(g,""+n,dx-3,dy-4,9,hit.inside(mx,my)?INK:PAPER);
            if (angle==0) hits.add(hit);
        }
        bevel(g,111,152,29,6,IRON);
    }
    private void list(GuiGraphics g,List<String> rows,int a,int b,int w,int count) {
        scroll=Math.clamp(scroll,0,Math.max(0,rows.size()-count));
        if (rows.isEmpty()) text(g,"—",a,b,w,PAPER);
        for(int i=0;i<count && i+scroll<rows.size();i++) text(g,rows.get(i+scroll),a,b+i*11,w,PAPER);
    }
    private void panel(GuiGraphics g) {
        bevel(g,14,85,280,56,BLACK);
        int color=switch(v.led) {case 1->0xffffbc50;case 2,3->0xff88ed92;case 4->0xfff67052;default->0xff747979;};
        g.fill(22,95,28,101,color);
        text(g,tr("bay")+" "+(v.bay+1)+"   "+tr("led"+v.led)+"    "+tr(v.supply),34,94,250,color);
        text(g,tr("busload")+" "+v.load+" W     "+tr("ops")+" "+v.operations,22,109,265,PAPER);
        text(g,"DATA",22,124,30,PAPER);
        for(int i=0;i<6;i++) {
            boolean linked=(v.contacts & (1<<i))!=0;
            text(g,Integer.toString(i+1),52+10*i,124,9,linked?0xff86eeaf:0xff797674);
        }
        text(g,tr("gain")+" "+v.volume*10+"%",121,124,77,PAPER);
        if(!v.operation.isEmpty()) text(g,tr("op."+v.operation),199,124,87,LCD);
        if(!v.owner){text(g,tr("denied"),20,155,268,PAPER);return;}
        button(g,14,146,101,20,tr(v.enabled?"disable":"enable"),v.enabled?GREEN:IRON,()->send("enable",""));
        if(v.kind==Kind.EXCHANGE)
            button(g,117,146,113,20,tr(v.retro?"retro":"digital"),BRASS,()->send("retro",""));
        button(g,232,146,30,20,"-",IRON,()->send("gain","-"));
        button(g,264,146,30,20,"+",IRON,()->send("gain","+"));
        int y=174;
        for(var line:font.split(Component.translatable("tel.guide."+v.kind.id()),271)) {
            if(y>199) break;
            g.drawString(font,line,19,y,PAPER,false);y+=11;
        }
    }
    private void cabinet(GuiGraphics g) {
        bevel(g,13,25,282,32,LCD);
        text(g,tr("code")+" "+v.code+"   "+tr("links")+" "+v.ports,20,31,265,INK);
        text(g,tr(v.notice.isEmpty()?v.state:v.notice)+"   "+tr("host")+" "+(v.host.isEmpty()?"—":v.host),20,43,265,INK);
        if(!v.admin && v.bay>=0) {panel(g);return;}
        if (!v.admin) {
            var lines=font.split(Component.translatable("tel.guide."+v.kind.id()),258);
            int b=76;
            for(var line:lines) {g.drawString(font,line,23,b,PAPER,false);b+=13;}
            if (v.control) text(g,tr("denied"),23,180,255,PAPER);
            return;
        }
        int width=v.bay>=0?56:70;
        for (int i=0;i<(v.bay>=0?5:4);i++) {
            int choice=i;
            button(g,14+i*width,62,width-1,18,tr(TABS[i]),tab==i?BRASS:IRON,()->{tab=choice;scroll=0;});
        }
        if(tab==4){panel(g);return;}
        if (tab==0) {
            for(int i=0;i<v.rows.size();i++) {
                String[] row=v.rows.get(i).split("\\|",2);
                button(g,14,83+15*i,211,15,row[1],row[0].equals(selected)?GREEN:IRON,()->{selected=row[0];editCode=false;input="";});
            }
            button(g,230,83,63,17,v.automatic?tr("auto"):tr("manual"),v.automatic?GREEN:IRON,()->send("auto",""));
            button(g,230,105,63,17,tr("code"),BRASS,()->{editCode=true;input="";});
            button(g,230,138,29,18,"<",IRON,()->send("page","-"));
            button(g,263,138,29,18,">",IRON,()->send("page","+"));
            text(g,(v.page+1)+"/"+v.pages,233,161,62,PAPER);
            bevel(g,14,180,183,22,LCD);
            text(g,tr(editCode?"code":"extension")+"  "+input+"_",21,187,172,INK);
            button(g,200,180,93,22,tr("save"),GREEN,this::apply);
        } else if (tab==1) list(g,v.calls,19,88,265,10);
        else if (tab==2) list(g,v.events,19,88,265,10);
        else {
            button(g,14,86,138,20,tr("external")+(v.external?" +":" -"),v.external?GREEN:RED,()->send("external",""));
            text(g,tr("switches")+" "+v.switches.size(),162,91,130,PAPER);
            int offset=Math.clamp(scroll,0,Math.max(0,Math.max(v.peers.size(),v.switches.size())-5)); scroll=offset;
            for(int i=0;i<5;i++) {
                if (offset+i<v.peers.size()) {
                    String peer=v.peers.get(offset+i);
                    button(g,14,110+18*i,138,17,tr("code")+" "+peer,peer.startsWith("+")?GREEN:RED,()->send("peer",peer.substring(2)));
                }
                if(offset+i<v.switches.size()) text(g,v.switches.get(offset+i),162,114+18*i,132,PAPER);
            }
        }
    }
    private void apply() {
        if (editCode) send("code",input);
        else if (!selected.isEmpty()) send("assign",selected+":"+input);
    }
    @Override public boolean mouseClicked(double a,double b,int button) {
        if (button==0) for(var hit:hits) if(hit.inside(a-x,b-y)) {hit.run.run();return true;}
        return super.mouseClicked(a,b,button);
    }
    @Override public boolean mouseScrolled(double a,double b,double h,double delta) {
        scroll=Math.max(0,scroll-(int)Math.signum(delta));return true;
    }
    @Override public boolean charTyped(char c,int modifiers) {
        if(c>='0' && c<='9') {
            if(v.kind.phone()) digit(c-'0');
            else if (input.length()<8) input+=c;
            return true;
        }
        return false;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(inbox || mailActive()) return super.keyPressed(key,scan,mods);
        if(key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) {
            if(v.kind.phone()) send("up",""); else apply();return true;
        }
        if (key==GLFW.GLFW_KEY_BACKSPACE) {
            if(v.kind.phone()) send("back","");
            else if (!input.isEmpty()) input=input.substring(0,input.length()-1);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
}
