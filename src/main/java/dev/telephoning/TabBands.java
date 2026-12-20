package dev.telephoning;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.ItemPickerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

/** Layout lives only on the active screen. No placeholder stacks in registries or search results. */
public final class TabBands {
    private static final String[] LABEL={"phones","network","parts"};
    private static final int[] TINT={0xffffcd78,0xff9fddff,0xff8ef3bf};
    private static final int[] BASE={0xff442a25,0xff1d3448,0xff163d33};
    private final Map<Integer,Integer> bands=new LinkedHashMap<>();
    private int extra;
    public static TabBands arrange(CreativeModeTab tab,ItemPickerMenu menu,float scroll) {
        if(tab!=Telephoning.TAB.get()) return null;
        var layout=new TabBands();
        var groups=List.of(new ArrayList<ItemStack>(),new ArrayList<ItemStack>(),new ArrayList<ItemStack>());
        for(var stack:menu.items) {
            if(stack.isEmpty()) continue;
            int group=2;
            for(var k:Kind.values()) if(stack.is(Telephoning.ITEMS.get(k).get())) {group=k.phone()?0:1;break;}
            groups.get(group).add(stack);
        }
        menu.items.clear();
        for(int i=0;i<groups.size();i++) {
            if(groups.get(i).isEmpty()) continue;
            layout.bands.put(menu.items.size()/9,i);
            menu.items.addAll(Collections.nCopies(9,ItemStack.EMPTY));
            menu.items.addAll(groups.get(i));
            while(menu.items.size()%9!=0) menu.items.add(ItemStack.EMPTY);
        }
        layout.extra=Math.max(0,menu.items.size()/9-5);
        menu.scrollTo(scroll);
        return layout;
    }
    public boolean header(int slot,float scroll) {
        return slot>=0 && slot<45 && bands.containsKey(slot/9+Math.round(scroll*extra));
    }
    public void draw(GuiGraphics g,float scroll) {
        var font=Minecraft.getInstance().font;
        bands.forEach((row,i)->{
            int r=row-Math.round(scroll*extra);
            if(r<0 || r>4) return;
            g.pose().pushPose();
            g.pose().translate(8,17+r*18,150);
            int tint=TINT[i];
            g.fill(0,0,162,18,0xffeee9d9);
            g.fill(0,0,161,17,0xff12151b);
            g.fill(1,1,160,16,BASE[i]);
            for(int y=1;y<16;y+=3) g.fill(1,y,160,y+1,0x0dffffff);
            g.fill(1,1,160,2,0x39ffffff);
            g.fill(1,14,160,16,0x47000000);
            g.fill(3,4,4,13,tint);
            if(i==0) handset(g,tint);
            else if(i==1) rack(g,tint);
            else board(g,tint);
            var name=Component.translatable("tel.band."+LABEL[i]).getString();
            g.drawString(font,font.plainSubstrByWidth(name,95),8,5,tint,true);
            g.pose().popPose();
        });
    }
    private static void handset(GuiGraphics g,int c) {
        int[] wave={1,2,1,4,6,2,3,1,1,2,1,3,5,3,1,2,1,1,3,5,2,1,2,1};
        for(int i=0;i<wave.length;i++) {
            int x=108+i*2;
            g.fill(x,8-wave[i],x+1,9+wave[i],0xffb16d43);
        }
        String[] glyph={"   ++++++++++   "," ++##########++ ","+##############+","#####      #####","####        ####","####        ####","                "," +++        +++ "};
        for(int y=0;y<glyph.length;y++)for(int x=0;x<16;x++){
            char ch=glyph[y].charAt(x);
            if(ch==' ') continue;
            int a=124+x,b=5+y;
            g.fill(a,b+1,a+1,b+3,0xff301d1a);
            g.fill(a,b,a+1,b+1,ch=='+'?0xffffedba:c);
        }
    }
    private static void rack(GuiGraphics g,int c) {
        for(int j=0;j<2;j++) {
            int y=3+j*6;
            g.fill(111,y,154,y+6,0xff101c26);
            g.fill(112,y,153,y+1,0xff8096a3);
            g.fill(112,y+1,153,y+5,0xff47586a);
            for(int a=116;a<140;a+=4) {
                g.fill(a,y+1,a+3,y+4,0xff101c26);
                g.fill(a,y+3,a+2,y+4,0xffd69752);
            }
            g.fill(143,y+2,145,y+4,j==0?0xffffaa62:c);
            g.fill(147,y+2,149,y+4,0xff73f899);
        }
        for(int a:new int[]{109,154})g.fill(a,2,a+2,15,0xff7694ae);
    }
    private static void board(GuiGraphics g,int c) {
        for(int i=0;i<3;i++) {
            int y=4+i*4;
            for(int j=0;j<2;j++){
                int a=j==0?110+i*4:154-i*4;
                g.fill(Math.min(a,133),y,Math.max(a,133),y+1,0xffb9914d);
                g.fill(a-1,y-1,a+2,y+2,0xffefbf76);
                g.fill(a,y,a+1,y+1,0xff193228);
            }
        }
        for(int a=127;a<139;a+=3) g.fill(a,2,a+1,15,0xffb5c8ae);
        g.fill(125,4,139,13,0xff0f1d21);
        g.fill(126,5,138,12,0xff334446);
        g.fill(127,6,129,8,c);
        g.fill(131,9,136,10,0xff95aa96);
    }
}
