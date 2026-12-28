package dev.bapp;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.BlockHitResult;

public final class FabricTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void sewing(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var pos=new BlockPos(1,1,1);
        var world=h.getLevel();
        h.setBlock(pos.below(),Blocks.STONE);
        h.setBlock(pos,Bapp.STATION);
        p.setPos(h.absolutePos(pos).getCenter());
        var inv=p.getInventory();
        var menu=new SewingMenu(1,inv,ContainerLevelAccess.create(world,h.absolutePos(pos)));
        int learn=2*RoleLifecycle.designs().indexOf("hina");
        inv.setItem(0,new ItemStack(Bapp.PATTERN,2));
        h.assertTrue(!menu.clickMenuButton(p,-1) && !menu.clickMenuButton(p,99),"invalid index");
        h.assertTrue(!menu.clickMenuButton(p,learn+1),"locked");
        h.assertTrue(menu.clickMenuButton(p,learn) && !menu.clickMenuButton(p,learn),"learn once");
        h.assertTrue(inv.getItem(0).getCount()==1,"one pattern");
        inv.setItem(1,new ItemStack(Blocks.WHITE_WOOL,2));
        inv.setItem(2,new ItemStack(Items.STRING,3));
        h.assertTrue(!menu.clickMenuButton(p,learn+1) && inv.getItem(1).getCount()==2
                && inv.getItem(2).getCount()==3,"no partial payment");
        inv.getItem(2).grow(1);
        h.assertTrue(menu.clickMenuButton(p,learn+1),"sew");
        h.assertTrue(inv.countItem(Bapp.PLUSHIES.get("hina"))==1 && inv.countItem(Items.STRING)==0
                && inv.countItem(Blocks.WHITE_WOOL.asItem())==0,"payment and output");
        h.setBlock(pos,Blocks.AIR);
        h.assertTrue(!menu.clickMenuButton(p,0),"closed station");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void catalogue(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var pos=new BlockPos(1,1,1);
        h.setBlock(pos.below(),Blocks.STONE);
        var base=h.absolutePos(pos.below());
        var hit=new BlockHitResult(base.getCenter().add(0,.5,0),Direction.UP,base,false);
        var world=h.getLevel();
        h.assertTrue(RoleLifecycle.designs().size()==34 && RoleLifecycle.designs().stream()
                .filter(Patterns::special).count()==7,"catalogue");
        for(String role:RoleLifecycle.designs()) {
            var item=Bapp.PLUSHIES.get(role);
            h.assertTrue(BuiltInRegistries.ITEM.get(Bapp.id(role))==item,"item "+role);
            var stack=new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("test"));
            p.setItemInHand(InteractionHand.MAIN_HAND,stack);
            stack.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
            h.assertTrue(h.getBlockState(pos).is(item.getBlock()) && stack.isEmpty(),"place "+role);
            var doll=(PlushEntity)world.getBlockEntity(h.absolutePos(pos));
            var saved=doll.saveWithoutMetadata(world.registryAccess());
            var copy=new PlushEntity(h.absolutePos(pos),h.getBlockState(pos));
            copy.loadWithComponents(saved,world.registryAccess());
            h.assertTrue(copy.copy().getHoverName().getString().equals("test"),"NBT "+role);
            p.setShiftKeyDown(true);
            h.useBlock(pos,p);
            h.assertTrue(h.getBlockState(pos).isAir() && p.getInventory().countItem(item)==1,"retrieve "+role);
            p.getInventory().clearContent();
            p.setShiftKeyDown(false);
        }
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void press(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var pos=new BlockPos(1,1,1);
        h.setBlock(pos.below(),Blocks.STONE);
        h.setBlock(pos,Bapp.PLUSHIES.get("mutsuki").getBlock());
        h.useBlock(pos,p);
        h.assertTrue(!Patterns.known(p,"mutsuki-ii"),"requires rocket");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.FIREWORK_ROCKET));
        h.useBlock(pos,p);
        h.assertTrue(Patterns.known(p,"mutsuki-ii"),"offhand discovery");
        h.runAfterDelay(5,()->{
            var doll=(PlushEntity)h.getLevel().getBlockEntity(h.absolutePos(pos));
            h.assertTrue(doll.press.squash(h.getLevel().getGameTime(),0).height()<1,"press");
            h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void stationRecipes(GameTestHelper h) {
        var recipes=h.getLevel().getRecipeManager();
        for(String name:java.util.List.of("blank_pattern","sewing_station")) {
            var recipe=recipes.byKey(Bapp.id(name)).orElseThrow().value();
            h.assertTrue(recipe.getResultItem(h.getLevel().registryAccess()).is(
                    BuiltInRegistries.ITEM.get(Bapp.id(name))),"recipe "+name);
        }
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void supportAndDrops(GameTestHelper h) {
        var pos=new BlockPos(1,1,1);
        h.setBlock(pos.below(),Blocks.OAK_SLAB);
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var item=Bapp.PLUSHIES.get("hina");
        var stack=new ItemStack(item,2);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal("test"));
        p.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var base=h.absolutePos(pos.below());
        var hit=new BlockHitResult(base.getCenter(),Direction.UP,base,false);
        stack.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
        var state=h.getBlockState(pos);
        h.assertTrue(state.is(item.getBlock()) && state.getValue(PlushBlock.LOWERED)
                && stack.getCount()==1,"slab placement");
        var at=h.absolutePos(pos);
        var drops=Block.getDrops(state,h.getLevel(),at,h.getLevel().getBlockEntity(at));
        h.assertTrue(drops.size()==1 && drops.getFirst().getCount()==1
                && ItemStack.isSameItemSameComponents(stack,drops.getFirst()),"drops preserve components");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void specialPatterns(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var world=h.getLevel();
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.MAP));
        Patterns.press(p,Bapp.PLUSHIES.get("ayane"),false);
        h.assertTrue(Patterns.known(p,"ayane-ii"),"map");
        p.isInPowderSnow=true;
        Patterns.press(p,Bapp.PLUSHIES.get("koyuki"),false);
        h.assertTrue(Patterns.known(p,"koyuki-ice"),"powder snow");
        var cart=new net.minecraft.world.entity.vehicle.Minecart(world,0,0,0);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Bapp.PLUSHIES.get("yuuka")));
        p.startRiding(cart,true);
        Patterns.held(p);
        p.stopRiding();
        h.assertTrue(Patterns.known(p,"yuuka-motors"),"minecart");
        var origin=h.absolutePos(new BlockPos(1,1,1));
        long tick=world.getGameTime();
        world.gameEvent(null,net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY,origin);
        h.runAfterDelay(4,()->world.gameEvent(null,net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY,origin));
        h.runAfterDelay(8,()->{
            world.gameEvent(null,net.minecraft.world.level.gameevent.GameEvent.NOTE_BLOCK_PLAY,origin);
            var dance=Music.at(world,origin);
            h.assertTrue(dance.beat()>0 && dance.start()>=tick,"note block clock");
            Patterns.press(p,Bapp.PLUSHIES.get("hoshino"),dance.beat()>0);
            h.assertTrue(Patterns.known(p,"hoshino-classic"),"dancing");
            h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void worldGuard(GameTestHelper h) throws Exception {
        var dir=java.nio.file.Files.createTempDirectory(java.nio.file.Path.of("."),"bapp-guard");
        Bapp.checkWorld(dir);
        for(String suffix:java.util.List.of("_companions.dat","_journal")) {
            var marker=java.nio.file.Files.createFile(dir.resolve(Bapp.ID+suffix));
            boolean blocked=false;
            try { Bapp.checkWorld(dir); } catch(IllegalStateException expected) { blocked=true; }
            h.assertTrue(blocked,"must reject "+suffix);
            java.nio.file.Files.delete(marker);
        }
        java.nio.file.Files.delete(dir);
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void distancesAndVisits(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Bapp.PLUSHIES.get("aru")));
        Patterns.explosionAt(p,65);
        h.assertTrue(!Patterns.known(p,"aru-shocked"),"outside explosion radius");
        Patterns.explosionAt(p,64);
        h.assertTrue(Patterns.known(p,"aru-shocked"),"inclusive explosion radius");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Bapp.PLUSHIES.get("hoshino")));
        for(String biome:java.util.List.of("forest","desert","forest"))
            Patterns.visit(p,net.minecraft.resources.ResourceLocation.withDefaultNamespace(biome));
        h.assertTrue(!Patterns.known(p,"hoshino-wandering"),"duplicate visit");
        Patterns.visit(p,net.minecraft.resources.ResourceLocation.withDefaultNamespace("plains"));
        h.assertTrue(Patterns.known(p,"hoshino-wandering"),"three biomes");
        h.succeed();
    }
}
