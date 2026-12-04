package pl.firestar.swiatecznaskrzynka;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.logging.Level;

/** Trzyma pulę nagród (ta sama dla podglądu i prawdziwej skrzynki) i zapisuje ją w rewards.yml. */
public final class RewardManager {

    public static final int SLOTS = 54;

    private final SwiatecznaSkrzynka plugin;
    private final File file;
    private final Map<Integer, Reward> bySlot = new TreeMap<>();
    private final Random random = new Random();

    public RewardManager(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "rewards.yml");
    }

    public void load() {
        bySlot.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Map<?, ?> map : yaml.getMapList("rewards")) {
            Object data = map.get("item");
            if (data == null) {
                continue;
            }
            try {
                ItemStack item = ItemStack.deserializeBytes(Base64.getDecoder().decode(String.valueOf(data)));
                double weight = map.get("weight") instanceof Number w ? w.doubleValue() : 1.0;
                int slot = map.get("slot") instanceof Number s ? s.intValue() : -1;
                if (weight <= 0) {
                    weight = 1.0;
                }
                if (slot < 0 || slot >= SLOTS || bySlot.containsKey(slot)) {
                    slot = firstFreeSlot();
                }
                if (slot < 0) {
                    continue;
                }
                bySlot.put(slot, new Reward(slot, item, weight));
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Nie udało się wczytać jednej nagrody z rewards.yml", ex);
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Reward reward : all()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("slot", reward.slot);
            map.put("weight", reward.weight);
            map.put("info", reward.item.getType().name() + " x" + reward.item.getAmount());
            map.put("item", Base64.getEncoder().encodeToString(reward.item.serializeAsBytes()));
            list.add(map);
        }
        yaml.set("rewards", list);
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Nie udało się zapisać rewards.yml", ex);
        }
    }

    public List<Reward> all() {
        return new ArrayList<>(bySlot.values());
    }

    public List<Reward> snapshot() {
        List<Reward> copy = new ArrayList<>();
        for (Reward reward : bySlot.values()) {
            copy.add(reward.copy());
        }
        return copy;
    }

    public boolean isEmpty() {
        return bySlot.isEmpty();
    }

    public Reward get(int slot) {
        return bySlot.get(slot);
    }

    public int firstFreeSlot() {
        for (int i = 0; i < SLOTS; i++) {
            if (!bySlot.containsKey(i)) {
                return i;
            }
        }
        return -1;
    }

    /** Dodaje item; zwraca slot albo -1 gdy brak miejsca. */
    public int add(ItemStack item, double weight) {
        int slot = firstFreeSlot();
        if (slot < 0) {
            return -1;
        }
        bySlot.put(slot, new Reward(slot, item.clone(), weight));
        save();
        return slot;
    }

    public boolean remove(int slot) {
        boolean removed = bySlot.remove(slot) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    public boolean setWeight(int slot, double weight) {
        Reward reward = bySlot.get(slot);
        if (reward == null) {
            return false;
        }
        reward.weight = weight;
        save();
        return true;
    }

    public void replaceAll(Collection<Reward> rewards) {
        bySlot.clear();
        for (Reward reward : rewards) {
            bySlot.put(reward.slot, reward);
        }
        save();
    }

    public void clear() {
        bySlot.clear();
        save();
    }

    public double total() {
        double sum = 0;
        for (Reward reward : bySlot.values()) {
            sum += reward.weight;
        }
        return sum;
    }

    public double chancePercent(Reward reward) {
        double total = total();
        return total <= 0 ? 0 : reward.weight / total * 100.0;
    }

    /** Losuje nagrodę według wag. */
    public Reward pick() {
        double total = total();
        if (total <= 0) {
            return null;
        }
        double roll = random.nextDouble() * total;
        double acc = 0;
        Reward last = null;
        for (Reward reward : bySlot.values()) {
            acc += reward.weight;
            last = reward;
            if (roll < acc) {
                return reward;
            }
        }
        return last;
    }

    /** Losowa nagroda tylko do wyświetlania w animacji (bez wag). */
    public Reward randomForDisplay() {
        List<Reward> list = all();
        return list.get(random.nextInt(list.size()));
    }
}
