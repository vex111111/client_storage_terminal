package cn.autoforged.client_storage_terminal_1797671065.client;

import java.util.Objects;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ItemKey {
    private final Item item;
    private final DataComponentMap components;
    private final ItemStack sample;
    private final int hash;

    private ItemKey(ItemStack stack) {
        this.item = stack.getItem();
        this.components = stack.immutableComponents();
        this.sample = stack.copyWithCount(1);
        this.hash = ItemStack.hashItemAndComponents(this.sample);
    }

    public static ItemKey of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            throw new IllegalArgumentException("empty stack");
        }
        return new ItemKey(stack);
    }

    public ItemStack sample() {
        return this.sample.copy();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof ItemKey other)) {
            return false;
        }
        return this.item == other.item && Objects.equals(this.components, other.components);
    }

    @Override
    public int hashCode() {
        return this.hash;
    }
}
