package dev.bapp;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** Read-only probes shared by loss checks and the bounded locator. Never unpack loot or request chunks. */
final class CompanionSearch {
    static final int RADIUS=64;
    private final UUID serial;
    final StorageProbe probe=new StorageProbe(this::direct);
    private final ServerLevel level;

    CompanionSearch(ServerLevel level,UUID serial) {
        this.level=level;
        this.serial=serial;
    }

    ItemStack find(ItemStack stack) {
        return probe.item(stack);
    }

    static ItemStack visit(ItemStack stack,Predicate<ItemStack> test) {
        if(stack.isEmpty()) return ItemStack.EMPTY;
        if(test.test(stack)) return stack;
        var box=stack.get(DataComponents.CONTAINER);
        if(box!=null) for(var item:box.nonEmptyItems()) if(test.test(item)) return item;
        var bundle=stack.get(DataComponents.BUNDLE_CONTENTS);
        if(bundle!=null) for(var item:bundle.items()) if(test.test(item)) return item;
        return ItemStack.EMPTY;
    }

    boolean direct(ItemStack stack) {
        return stack.getItem() instanceof PlushItem && serial.equals(Companions.id(stack))
                && Companions.current(stack,level);
    }

    private static boolean unopened(Container container) {
        return container instanceof RandomizableContainer loot && loot.getLootTable()!=null
                || container instanceof net.minecraft.world.entity.vehicle.ContainerEntity cart && cart.getLootTable()!=null;
    }

    ItemStack find(Container container) {
        if(unopened(container)) return ItemStack.EMPTY;
        return probe.container(container);
    }

    ItemStack find(BlockEntity block) {
        if(block instanceof PlushEntity plush) return serial.equals(plush.serial()) ? find(plush.takeCopy()) : ItemStack.EMPTY;
        if(block instanceof Container container) {
            if(unopened(container)) return ItemStack.EMPTY;
            var result=find(container);
            var key=net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(block.getType());
            if(!result.isEmpty() || key!=null && key.getNamespace().equals("minecraft"))
                return result;
        }
        return probe.block(block);
    }

    ItemStack find(Entity entity) {
        if(entity instanceof ItemEntity drop) return find(drop.getItem());
        if(entity instanceof ItemFrame frame) return find(frame.getItem());
        if(entity instanceof Container container) return find(container);
        if(entity instanceof net.minecraft.world.entity.LivingEntity living) {
            for(var stack:living.getAllSlots()) {
                var item=find(stack);
                if(!item.isEmpty()) return item;
            }
            if(living instanceof net.minecraft.world.entity.npc.InventoryCarrier carrier) {
                var item=find(carrier.getInventory());
                if(!item.isEmpty()) return item;
            }
        }
        return probe.entity(entity);
    }

    boolean player(Player player) {
        if(!find(player.getInventory()).isEmpty() || !find(player.getEnderChestInventory()).isEmpty()
                || !find(player.containerMenu.getCarried()).isEmpty()) return true;
        if(player.containerMenu instanceof SewingMenu sewing && !find(sewing.doll()).isEmpty()) return true;
        // Includes crafting inputs and other open workstations, without reading unopened random loot.
        for(var slot:player.containerMenu.slots) {
            if(slot.container==player.getInventory()) continue;
            if(unopened(slot.container)) continue;
            if(!probe.read(()->find(slot.getItem())).isEmpty()) return true;
        }
        return !probe.entity(player).isEmpty();
    }

    static java.util.Set<Player> onlinePlayers(ServerLevel level) {
        // End credits temporarily remove the player from the level, not from the server player list.
        var players=new java.util.LinkedHashSet<Player>(level.getServer().getPlayerList().getPlayers());
        for(var world:level.getServer().getAllLevels()) players.addAll(world.players());
        return players;
    }

    boolean online() {
        for(var player:onlinePlayers(level)) if(player(player)) return true;
        return false;
    }

    static boolean unsafeToRestore(Player actor,UUID serial) {
        var level=(ServerLevel)actor.level();
        var players=onlinePlayers(level);
        players.add(actor);
        for(var p:players) {
            var search=new CompanionSearch(level,serial);
            if(search.player(p) || search.probe.incomplete()) return true;
        }
        return false;
    }

    static boolean carried(Player actor,String id) {
        var search=new CompanionSearch((ServerLevel)actor.level(),UUID.fromString(id));
        if(search.player(actor)) return true;
        for(var player:onlinePlayers(search.level))
            if(player!=actor && new CompanionSearch(search.level,search.serial).player(player)) return true;
        return false;
    }

    static boolean transferred(ServerLevel level,String id,BlockPos center) {
        var search=new CompanionSearch(level,UUID.fromString(id));
        return search.online() || search.near(center,2);
    }

    boolean near(BlockPos center,int radius) {
        var area=new AABB(center).inflate(radius);
        if(!level.getEntities((Entity)null,area,e->!e.isRemoved() && !(e instanceof Player) && !find(e).isEmpty()).isEmpty()) return true;
        return blocks(level,center,radius,b->area.contains(b.getBlockPos().getCenter()) && !find(b).isEmpty());
    }

    /** Stop at the first accepted block, allowing callers to cap their own result count. */
    static boolean blocks(ServerLevel level,BlockPos center,int radius,Predicate<BlockEntity> visit) {
        for(int x=(center.getX()-radius)>>4;x<=(center.getX()+radius)>>4;x++) {
            for(int z=(center.getZ()-radius)>>4;z<=(center.getZ()+radius)>>4;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null) continue;
                for(var entry:chunk.getBlockEntities().values())
                    if(!entry.isRemoved() && visit.test(entry)) return true;
            }
        }
        return false;
    }
}
