package pl.firestar.swiatecznaskrzynka;

import org.bukkit.inventory.ItemStack;

/** Jedna nagroda w skrzynce: slot w GUI (0-53), item i waga (szansa względna). */
public final class Reward {

    public int slot;
    public ItemStack item;
    public double weight;

    public Reward(int slot, ItemStack item, double weight) {
        this.slot = slot;
        this.item = item;
        this.weight = weight;
    }

    public Reward copy() {
        return new Reward(slot, item.clone(), weight);
    }
}
