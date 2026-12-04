package pl.firestar.swiatecznaskrzynka;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** GUI podglądu dropu (tylko do oglądania) oraz edytor nagród dla administratora. */
public final class GuiManager implements Listener {

    public static final class PreviewHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static final class EditorHolder implements InventoryHolder {
        Inventory inventory;
        List<Reward> snapshot = new ArrayList<>();

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static final class AnimationHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final SwiatecznaSkrzynka plugin;

    public GuiManager(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- podgląd

    public void openPreview(Player player) {
        PreviewHolder holder = new PreviewHolder();
        Inventory inventory = Bukkit.createInventory(holder, RewardManager.SLOTS,
                plugin.component(plugin.getConfig().getString("gui.title", "Świąteczna Skrzynka")));
        holder.inventory = inventory;

        boolean showChance = plugin.getConfig().getBoolean("gui.show-chance", true);
        for (Reward reward : plugin.rewards().all()) {
            ItemStack display = reward.item.clone();
            if (showChance) {
                display = withChance(display, plugin.rewards().chancePercent(reward));
            }
            inventory.setItem(reward.slot, display);
        }
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7f, 1.1f);
    }

    private ItemStack withChance(ItemStack base, double percent) {
        ItemMeta meta = base.getItemMeta();
        if (meta == null) {
            return base;
        }
        List<Component> existing = meta.lore();
        List<Component> lore = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
        for (String line : plugin.getConfig().getStringList("gui.chance-lore")) {
            lore.add(plugin.itemText(line.replace("{chance}", SwiatecznaSkrzynka.fmt(percent))));
        }
        meta.lore(lore);
        base.setItemMeta(meta);
        return base;
    }

    // ---------------------------------------------------------------- edytor

    public void openEditor(Player player) {
        EditorHolder holder = new EditorHolder();
        Inventory inventory = Bukkit.createInventory(holder, RewardManager.SLOTS,
                plugin.component(plugin.getConfig().getString("gui.editor-title", "&8Edycja nagród – Świąteczna Skrzynka")));
        holder.inventory = inventory;
        holder.snapshot = plugin.rewards().snapshot();
        for (Reward reward : holder.snapshot) {
            inventory.setItem(reward.slot, reward.item.clone());
        }
        player.openInventory(inventory);
    }

    private void saveEditor(EditorHolder holder, HumanEntity viewer) {
        Inventory inventory = holder.inventory;
        List<Reward> old = holder.snapshot;
        boolean[] used = new boolean[old.size()];
        Map<Integer, Reward> result = new TreeMap<>();

        // 1) ten sam item w tym samym slocie zachowuje wagę
        for (int slot = 0; slot < RewardManager.SLOTS; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            double weight = -1;
            for (int k = 0; k < old.size(); k++) {
                if (!used[k] && old.get(k).slot == slot && old.get(k).item.isSimilar(item)) {
                    weight = old.get(k).weight;
                    used[k] = true;
                    break;
                }
            }
            result.put(slot, new Reward(slot, item.clone(), weight));
        }
        // 2) przeniesione itemy szukają swojej wagi po podobieństwie, nowe dostają wagę 1
        for (Reward reward : result.values()) {
            if (reward.weight >= 0) {
                continue;
            }
            for (int k = 0; k < old.size(); k++) {
                if (!used[k] && old.get(k).item.isSimilar(reward.item)) {
                    reward.weight = old.get(k).weight;
                    used[k] = true;
                    break;
                }
            }
            if (reward.weight < 0) {
                reward.weight = 1.0;
            }
        }
        plugin.rewards().replaceAll(result.values());
        if (viewer instanceof Player player) {
            plugin.send(player, "editor-saved", "{count}", result.size());
        }
    }

    // ---------------------------------------------------------------- eventy

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof PreviewHolder || holder instanceof AnimationHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof PreviewHolder || holder instanceof AnimationHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof EditorHolder holder) {
            saveEditor(holder, event.getPlayer());
        }
    }
}
