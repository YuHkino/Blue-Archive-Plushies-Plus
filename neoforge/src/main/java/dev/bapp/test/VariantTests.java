package dev.bapp;

import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class VariantTests {
    @GameTest(template="empty")
    public static void customPress(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var row=com.google.gson.JsonParser.parseString("""
            {"trigger":"press","match":"all","conditions":["offhand","music"],"item":"minecraft:map"}
            """).getAsJsonObject();
        var all=VariantUnlocks.pressRule(row);
        row.addProperty("match","any");
        var any=VariantUnlocks.pressRule(row);
        h.assertTrue(!all.matches(p,true) && any.matches(p,true) && !any.matches(p,false),"music only");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.MAP));
        h.assertTrue(all.matches(p,true) && !all.matches(p,false) && any.matches(p,false)
                && p.getOffhandItem().getCount()==1,"offhand all/any");
        row.getAsJsonArray("conditions").add("music");
        try {
            VariantUnlocks.pressRule(row);
            h.fail("duplicate condition accepted");
        } catch(IllegalArgumentException expected) { h.succeed(); }
    }

    @GameTest(template="empty")
    public static void unlocks(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(String base:new String[]{"ayane","mutsuki","koyuki"}) VariantUnlocks.press(p,base,false);
        h.assertTrue(!Patterns.known(p,"ayane-ii") && !Patterns.known(p,"mutsuki-ii")
                && !Patterns.known(p,"koyuki-ice"),"missing condition");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.MAP));
        VariantUnlocks.press(p,"ayane",false);
        h.assertTrue(Patterns.known(p,"ayane-ii") && p.getOffhandItem().is(Items.MAP),"map");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.FIREWORK_ROCKET));
        VariantUnlocks.press(p,"mutsuki",false);
        p.isInPowderSnow=true;
        VariantUnlocks.press(p,"koyuki",false);
        h.assertTrue(Patterns.known(p,"koyuki-ice") && Patterns.known(p,"mutsuki-ii"),"snow or rocket");
        var aru=new ItemStack(Bapp.PLUSHIES.get("aru").get());
        VariantUnlocks.held(p,aru,65);
        h.assertTrue(!Patterns.known(p,"aru-shocked"),"outside radius");
        VariantUnlocks.held(p,aru,64);
        h.assertTrue(Patterns.known(p,"aru-shocked"),"radius");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Bapp.PLUSHIES.get("yuuka").get()));
        VariantUnlocks.tick(p);
        h.assertTrue(!Patterns.known(p,"yuuka-motors"),"on foot");
        p.startRiding(EntityType.MINECART.create(h.getLevel()),true);
        VariantUnlocks.tick(p);
        p.stopRiding();
        h.assertTrue(Patterns.known(p,"yuuka-motors"),"minecart");
        String id="hoshino-wandering";
        for(String key:new String[]{"plains","forest","forest"})
            VariantUnlocks.visit(p,id,ResourceLocation.withDefaultNamespace(key));
        h.assertTrue(!Patterns.known(p,id),"duplicate biome");
        VariantUnlocks.visit(p,id,ResourceLocation.withDefaultNamespace("desert"));
        h.assertTrue(Patterns.known(p,id) && !Patterns.data(p).contains("biomes/"+id)
                && !Patterns.known(p,"hoshino-classic"),"travel");
        Patterns.discover(p,"beena");
        h.assertTrue(!Patterns.known(p,"beena") && !VariantUnlocks.special("beena"),"paper only");
        Patterns.learn(p,"beena");
        h.assertTrue(Patterns.known(p,"beena") && !Patterns.known(h.makeMockPlayer(GameType.SURVIVAL),id),"player isolation");
        h.succeed();
    }
}
