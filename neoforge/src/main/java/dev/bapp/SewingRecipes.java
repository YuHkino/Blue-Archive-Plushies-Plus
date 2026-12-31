package dev.bapp;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Viewer-independent descriptions. Resolve tags after joining a world, never cache mutable stacks.
 */
public final class SewingRecipes {
    private SewingRecipes() {}

    public enum Kind {
        SEW("sew", 4, 2),
        UPGRADE("upgrade", 2, 1),
        CHARGE("charge", 0, 1);
        public final String id;
        public final int stringCount, materialCount;

        Kind(String id, int strings, int material) {
            this.id = id;
            stringCount = strings;
            materialCount = material;
        }

        public Item material() {
            return switch (this) {
                case SEW -> null; // any wool, including mixed colors
                case UPGRADE -> Items.AMETHYST_SHARD;
                case CHARGE -> Items.TOTEM_OF_UNDYING;
            };
        }

        public List<ItemStack> materials() {
            if (this != SEW) {
                return List.of(new ItemStack(material(), materialCount));
            }
            return Arrays.stream(Ingredient.of(ItemTags.WOOL).getItems())
                    .map(stack -> stack.copyWithCount(materialCount))
                    .toList();
        }

        public List<Entry> entries() {
            return entries(this == SEW ? CostSync.clientBook() : null);
        }

        public List<Entry> entries(SewingCosts.Book prices) {
            return switch (this) {
                case SEW ->
                        RoleLifecycle.designs().stream()
                                .map(id -> new Entry(this, id, null, prices.forId(id)))
                                .toList();
                case UPGRADE ->
                        HeldBuffs.choices().stream()
                                .map(buff -> new Entry(this, null, buff))
                                .toList();
                case CHARGE -> List.of(new Entry(this, null, null));
            };
        }
    }

    public record Entry(Kind kind, String design, HeldBuffs.Buff buff, SewingCosts.Cost cost) {
        public Entry(Kind kind, String design, HeldBuffs.Buff buff) {
            this(kind, design, buff, kind == Kind.SEW ? CostSync.clientBook().forId(design) : null);
        }

        public ResourceLocation id() {
            String path =
                    switch (kind) {
                        case SEW -> design;
                        case UPGRADE ->
                                buff.effect()
                                        .unwrapKey()
                                        .orElseThrow()
                                        .location()
                                        .toString()
                                        .replace(':', '/');
                        case CHARGE -> "totem";
                    };
            return ResourceLocation.fromNamespaceAndPath(Bapp.ID, kind.id + "/" + path);
        }

        /** JEI shows the base as a non-consumed catalyst for event unlocks. */
        public ItemStack unlockHint() {
            if (kind != Kind.SEW) {
                return ItemStack.EMPTY;
            }
            var base = VariantUnlocks.special(design) ? HeldBuffs.student(design) : null;
            return new ItemStack(base == null ? Bapp.PATTERN.get() : Bapp.PLUSHIES.get(base).get());
        }

        public List<ItemStack> inputs() {
            if (kind == Kind.SEW) {
                return List.of();
            }
            return RoleLifecycle.designs().stream()
                    .map(Bapp.PLUSHIES::get)
                    .map(item -> new ItemStack(item.get()))
                    .toList();
        }

        public List<ItemStack> outputs() {
            if (kind == Kind.SEW) {
                return List.of(new ItemStack(Bapp.PLUSHIES.get(design).get()));
            }
            var results = inputs();
            for (var stack : results) {
                if (kind == Kind.UPGRADE) {
                    HeldBuffs.select(stack, buff);
                } else {
                    Rescue.markCharged(stack);
                }
            }
            return results;
        }

        // A transfer is only a selection and optionally one vanilla shift-click.
        // Do not choose between multiple named/upgraded plushies on behalf of the player.
        public Selection plan(SewingMenu menu) {
            if (!menu.getCarried().isEmpty()) {
                return Selection.error("cursor");
            }
            if (kind == Kind.SEW) {
                if (!menu.doll().isEmpty()) {
                    return Selection.error("clear");
                }
                if (!cost.equals(menu.cost(menu.designs.indexOf(design)))) {
                    return Selection.error("stale");
                }
                return new Selection(-1, menu.designs.indexOf(design), -1, null);
            }
            int slot = -1;
            var target = menu.doll();
            if (target.isEmpty()) {
                for (int i = 1; i < menu.slots.size(); i++) {
                    var candidate = menu.getSlot(i).getItem();
                    if (!DollKind.upgradeable(candidate)) {
                        continue;
                    }
                    if (slot != -1) {
                        return Selection.error("choose");
                    }
                    slot = i;
                    target = candidate;
                }
                if (slot == -1) {
                    return Selection.error("insert");
                }
            }
            if (!DollKind.upgradeable(target)) {
                return Selection.error("insert");
            }
            if (kind == Kind.CHARGE && Rescue.charged(target)) {
                return Selection.error("charged");
            }
            if (kind == Kind.UPGRADE && buff.equals(HeldBuffs.forStack(target))) {
                return Selection.error("active");
            }
            return new Selection(slot, -1, buff == null ? -1 : menu.effects.indexOf(buff), null);
        }
    }

    public record Selection(int moveSlot, int design, int effect, String error) {
        static Selection error(String reason) {
            return new Selection(-1, -1, -1, reason);
        }
    }
}
