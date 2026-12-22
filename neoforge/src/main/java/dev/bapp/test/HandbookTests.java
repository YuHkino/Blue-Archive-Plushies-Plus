package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.HandbookItem.Progress;
import dev.bapp.HandbookRoster.Filter;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class HandbookTests {
    @GameTest(template="empty")
    public static void handbookRecipe(GameTestHelper h) {
        var level=h.getLevel();
        var grid=CraftingInput.of(2,1,List.of(new ItemStack(Bapp.PATTERN.get()),new ItemStack(Items.BOOK)));
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,grid,level).orElseThrow();
        var book=recipe.value().assemble(grid,level.registryAccess());
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.OFF_HAND,book);
        var result=book.use(level,player,InteractionHand.OFF_HAND);
        h.assertTrue(book.is(Bapp.HANDBOOK.get()) && result.getResult().consumesAction()
                && book.getCount()==1 && book.getMaxStackSize()==1,"handbook use");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void handbookHistory(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var old=h.makeMockPlayer(GameType.SURVIVAL);
        var gift=new ItemStack(Bapp.PLUSHIES.get("koyuki-ice").get());
        player.getInventory().setItem(7,gift);
        player.getInventory().tick();
        player.getInventory().tick();
        player.getInventory().removeItemNoUpdate(7);
        var progress=Progress.snapshot(player);
        h.assertTrue(progress.collected().equals(List.of("koyuki-ice")) && progress.learned().isEmpty()
               ,"gift must count once and not grant a pattern");
        h.assertTrue(Progress.snapshot(old).collected().isEmpty(),"shared progress");
        // Simulate loading the death-persistent tag from a dev.12/13 save.
        var root=old.getPersistentData();
        var key=net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG;
        var legacy=new net.minecraft.nbt.CompoundTag();
        legacy.putBoolean("doll/hoshino",true);
        legacy.putBoolean("claimed",true);
        root.put(key,new net.minecraft.nbt.CompoundTag());
        root.getCompound(key).put(Bapp.ID+":patterns",legacy);
        var before=Progress.snapshot(old);
        h.assertTrue(before.learned().equals(List.of("hoshino")) &&
                before.collected().isEmpty(),"old paper is not ownership");
        root.put(key,player.getPersistentData().getCompound(key).copy());
        h.assertTrue(Progress.snapshot(old).equals(progress),"persisted history");
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try {
            Progress.CODEC.encode(buffer,progress);
            Progress.CODEC.encode(buffer,before);
            h.assertTrue(progress.equals(Progress.CODEC.decode(buffer)) &&
                    before.equals(Progress.CODEC.decode(buffer)) && buffer.readableBytes()==0,"snapshot codec");
        } finally { buffer.release(); }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void handbookNavigation(GameTestHelper h) {
        var roster=new HandbookRoster(new Progress(List.of("hoshino"),List.of("shiroko")));
        var seen=new LinkedHashSet<String>();
        for (int i=0;i<roster.pages();i++) {
            h.assertTrue(roster.cards().size()<=HandbookRoster.PAGE && roster.page()==i,"bad page");
            seen.addAll(roster.cards());
            roster.turn(1);
        }
        h.assertTrue(seen.equals(Bapp.PLUSHIES.keySet()),"incomplete catalogue");
        roster.filter(Filter.OWNED);
        var catalogue=ExpectedCatalogue.read();
        h.assertTrue(roster.cards().equals(List.of("hoshino")) && roster.related().equals(catalogue.family("hoshino"))
                && roster.related().containsAll(List.of("hoshino-classic","hoshino-wandering")),"family");
        roster.filter(Filter.MISSING);
        h.assertTrue(!roster.cards().contains("hoshino"),"owned filter");
        roster.filter(Filter.VARIANT);
        var variants=new ArrayList<String>();
        for(int page=0; page<roster.pages();page++) {
            variants.addAll(roster.cards());
            roster.turn(1);
        }
        h.assertTrue(variants.equals(catalogue.ids().stream().filter(catalogue.parents()::containsKey).toList())
                && catalogue.parents().equals(HeldBuffs.variants()),"variant filter");
        for(String id:catalogue.ids()) {
            roster.jump(id);
            h.assertTrue(roster.related().equals(catalogue.family(id)),"family mismatch "+id);
            h.assertTrue(roster.academy(id)==roster.academy(roster.base(id)),"school mismatch "+id);
        }
        for (var pair:HeldBuffs.variants().entrySet()) {
            roster.jump(pair.getKey());
            h.assertTrue(roster.related().contains(pair.getValue()),"missing base");
            roster.jump(pair.getValue());
            h.assertTrue(roster.related().contains(pair.getKey()) && roster.cards().contains(roster.selected()),"back link");
        }
        var empty=new HandbookRoster(new Progress(List.of(),List.of()));
        empty.filter(Filter.OWNED);
        empty.turn(1);
        empty.select(0);
        h.assertTrue(empty.cards().isEmpty() && empty.related().isEmpty() && empty.selected()==null,"empty");
        empty.filter(Filter.ALL);
        h.assertTrue(empty.selected()!=null,"empty recovery");
        var stars=Set.of("koyuki-ice","hoshino");
        roster.refine(HandbookRoster.School.MILLENNIUM,id -> id.contains("koyuki"),stars);
        roster.filter(Filter.FAVORITES);
        h.assertTrue(roster.cards().equals(List.of("koyuki-ice")),"school and stars");
        roster.jump("hoshino");
        h.assertTrue("hoshino".equals(roster.selected()),"jump clears active search");
        h.succeed();
    }
}
