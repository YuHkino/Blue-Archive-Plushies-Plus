package dev.bapp;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Identity is a property of the stack, never of the role. Missing evidence is not consent to downgrade. */
public enum DollKind {
    STANDARD, NUMBERED, LEGACY, UNRESOLVED;

    private static final String P=Bapp.ID+":", PLAIN=P+"plain", ID=P+"serial";
    private static final String[] PEOPLE={P+"holder",P+"custodian",P+"erased_for"};

    static void initialize(ItemStack stack) {
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        // Older saved stacks already have an ability, or are recognized by the legacy parse hook.
        if(!data.contains(P+"ability") && !data.contains(ID) && !data.contains(P+"generation")
                && !data.contains(P+"charged") && !hasPerson(data))
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putBoolean(PLAIN,true));
        HeldBuffs.initialize(stack);
        if(!standard(stack)) protect(stack);
    }

    private static boolean hasPerson(net.minecraft.nbt.CompoundTag tag) {
        for(String key:PEOPLE) if(tag.contains(key)) return true;
        return false;
    }

    public static DollKind of(ItemStack stack) {
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        if(tag.contains(P+"generation") && (!tag.contains(P+"generation",Tag.TAG_LONG)
                || tag.getLong(P+"generation")<0)) return UNRESOLVED;
        if(tag.contains(ID)) {
            if(!tag.hasUUID(ID) || stack.getCount()!=1) return UNRESOLVED;
            for(String key:PEOPLE) if(tag.contains(key) && !tag.hasUUID(key)) return UNRESOLVED;
            return NUMBERED;
        }
        if(hasPerson(tag) || tag.contains(P+"generation")) return UNRESOLVED;
        if(tag.getBoolean(PLAIN) && !tag.contains(P+"charged") && "locked".equals(tag.getString(P+"ability")))
            return STANDARD;
        return stack.getCount()==1 ? LEGACY : UNRESOLVED;
    }

    public static boolean standard(ItemStack stack) {
        return stack.getItem() instanceof PlushItem && of(stack)==STANDARD;
    }

    public static boolean upgradeable(ItemStack stack) {
        if(!(stack.getItem() instanceof PlushItem) || RoleLifecycle.legacy(Companions.role(stack))) return false;
        var kind=of(stack);
        return kind==NUMBERED || kind==LEGACY;
    }

    static void protect(ItemStack stack) {
        if(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(PLAIN))
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.remove(PLAIN));
        stack.set(DataComponents.MAX_STACK_SIZE,1);
        stack.set(DataComponents.FIRE_RESISTANT,Unit.INSTANCE);
    }
}
