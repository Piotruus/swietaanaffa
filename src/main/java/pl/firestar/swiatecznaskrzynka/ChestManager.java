package pl.firestar.swiatecznaskrzynka;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Skrzynki podglądowe stojące w świecie (ItemDisplay z modelem 3D + Interaction do klikania),
 * efekt padającego śniegu, a także klucze i przedmiot do stawiania skrzynki.
 */
public final class ChestManager implements Listener {

    private final SwiatecznaSkrzynka plugin;
    private final Map<UUID, Interaction> previews = new HashMap<>();
    private final Map<UUID, Long> debounce = new HashMap<>();
    private final Random random = new Random();
    private BukkitTask task;

    public ChestManager(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- start / stop

    public void start() {
        stop();
        previews.clear();
        for (World world : Bukkit.getWorlds()) {
            for (Interaction interaction : world.getEntitiesByClass(Interaction.class)) {
                register(interaction);
            }
        }
        long interval = Math.max(1, plugin.getConfig().getInt("snow.interval-ticks", 5));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickEffects, 40L, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void register(Entity entity) {
        if (entity instanceof Interaction interaction && isPreviewEntity(interaction)) {
            previews.put(interaction.getUniqueId(), interaction);
        }
    }

    /** Kopia listy załadowanych skrzynek podglądowych (używana przez animacje). */
    public List<Interaction> previews() {
        return new ArrayList<>(previews.values());
    }

    public boolean isPreviewEntity(Entity entity) {
        return entity.getPersistentDataContainer().has(plugin.keyPreview, PersistentDataType.BYTE);
    }

    // ---------------------------------------------------------------- ustawienia

    public float scale() {
        double value = plugin.getConfig().getDouble("chest.scale", 1.15);
        if (value < 0.2) {
            value = 0.2;
        }
        if (value > 6.0) {
            value = 6.0;
        }
        return (float) value;
    }

    public static Transformation transformation(float scale, float angleDegrees, float lift) {
        return new Transformation(
                new Vector3f(0f, lift, 0f),
                new AxisAngle4f((float) Math.toRadians(angleDegrees), 0f, 1f, 0f),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f());
    }

    private void applyModel(ItemMeta meta, String key) {
        if (meta == null || key == null) {
            return;
        }
        try {
            NamespacedKey modelKey = NamespacedKey.fromString(key);
            if (modelKey != null) {
                meta.setItemModel(modelKey);
            }
        } catch (Throwable ignored) {
            // starsza wersja serwera bez item_model – skrzynka pokaże się jako zwykły item
        }
    }

    /** Item wyświetlany przez ItemDisplay (model 3D z resource packa). */
    public ItemStack modelItem() {
        FileConfiguration cfg = plugin.getConfig();
        Material material = Material.matchMaterial(cfg.getString("chest.display-material", "PAPER"));
        if (material == null || !material.isItem()) {
            material = Material.PAPER;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        applyModel(meta, cfg.getString("preview-item.item-model", "firestar:swiateczna_skrzynka"));
        item.setItemMeta(meta);
        return item;
    }

    public void configureDisplay(ItemDisplay display, float scale) {
        display.setItemStack(modelItem());
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        display.setBillboard(Display.Billboard.FIXED);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setViewRange(2.0f);
        display.setTransformation(transformation(scale, 0f, 0f));
        display.setInvulnerable(true);
    }

    // ---------------------------------------------------------------- przedmioty

    public ItemStack createPreviewItem() {
        FileConfiguration cfg = plugin.getConfig();
        ItemStack item = new ItemStack(Material.CHEST);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.itemText(cfg.getString("preview-item.name", "&b&lŚwiąteczna Skrzynka &7(podgląd)")));
        List<Component> lore = new ArrayList<>();
        for (String line : cfg.getStringList("preview-item.lore")) {
            lore.add(plugin.itemText(line));
        }
        meta.lore(lore);
        applyModel(meta, cfg.getString("preview-item.item-model", "firestar:swiateczna_skrzynka"));
        meta.getPersistentDataContainer().set(plugin.keyPreviewItem, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isPreviewItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(plugin.keyPreviewItem, PersistentDataType.BYTE);
    }

    public ItemStack createKey(int amount) {
        FileConfiguration cfg = plugin.getConfig();
        Material material = Material.matchMaterial(cfg.getString("key.material", "TRIPWIRE_HOOK"));
        if (material == null || !material.isItem()) {
            material = Material.TRIPWIRE_HOOK;
        }
        ItemStack item = new ItemStack(material, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.itemText(cfg.getString("key.name", "&6&lKlucz do Świątecznej Skrzynki")));
        List<Component> lore = new ArrayList<>();
        for (String line : cfg.getStringList("key.lore")) {
            lore.add(plugin.itemText(line));
        }
        meta.lore(lore);
        applyModel(meta, cfg.getString("key.item-model", "firestar:klucz"));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(plugin.keyKeyItem, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isKey(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(plugin.keyKeyItem, PersistentDataType.BYTE);
    }

    /** Zabiera jeden klucz graczowi. Zwraca false, jeśli go nie ma. */
    public boolean takeKey(Player player) {
        ItemStack off = player.getInventory().getItemInOffHand();
        if (isKey(off)) {
            consumeOne(player, off, -1);
            return true;
        }
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (isKey(contents[i])) {
                consumeOne(player, contents[i], i);
                return true;
            }
        }
        return false;
    }

    private void consumeOne(Player player, ItemStack stack, int slot) {
        if (stack.getAmount() <= 1) {
            if (slot < 0) {
                player.getInventory().setItemInOffHand(null);
            } else {
                player.getInventory().setItem(slot, null);
            }
        } else {
            stack.setAmount(stack.getAmount() - 1);
            if (slot < 0) {
                player.getInventory().setItemInOffHand(stack);
            } else {
                player.getInventory().setItem(slot, stack);
            }
        }
    }

    // ---------------------------------------------------------------- stawianie / usuwanie

    public float snapYaw(Player player) {
        float offset = (float) plugin.getConfig().getDouble("chest.rotation-offset", 0.0);
        return Math.round((player.getLocation().getYaw() + 180f) / 90f) * 90f + offset;
    }

    /** Stawia skrzynkę podglądową na dolnej krawędzi bloku {@code base}. */
    public void spawnPreview(Location base, float yaw) {
        World world = base.getWorld();
        if (world == null) {
            return;
        }
        final float scale = scale();
        double x = base.getBlockX() + 0.5;
        double y = base.getBlockY();
        double z = base.getBlockZ() + 0.5;

        Location displayLocation = new Location(world, x, y + 0.5 * scale, z, yaw, 0f);
        world.spawn(displayLocation, ItemDisplay.class, display -> {
            configureDisplay(display, scale);
            display.setPersistent(true);
            display.getPersistentDataContainer().set(plugin.keyPreview, PersistentDataType.BYTE, (byte) 1);
        });

        Location interactionLocation = new Location(world, x, y, z, yaw, 0f);
        Interaction interaction = world.spawn(interactionLocation, Interaction.class, entity -> {
            entity.setInteractionWidth(1.25f * scale);
            entity.setInteractionHeight(1.5f * scale);
            entity.setResponsive(true);
            entity.setPersistent(true);
            entity.getPersistentDataContainer().set(plugin.keyPreview, PersistentDataType.BYTE, (byte) 1);
        });
        previews.put(interaction.getUniqueId(), interaction);
    }

    /** Usuwa najbliższą skrzynkę podglądową w promieniu {@code radius}. */
    public boolean removeNearest(Player player, double radius) {
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            if (entity instanceof Interaction && isPreviewEntity(entity)) {
                double distance = entity.getLocation().distanceSquared(player.getLocation());
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = entity;
                }
            }
        }
        if (best == null) {
            return false;
        }
        for (Entity near : best.getNearbyEntities(1.5, 3.0, 1.5)) {
            if (isPreviewEntity(near)) {
                near.remove();
            }
        }
        previews.remove(best.getUniqueId());
        best.remove();
        return true;
    }

    /** Aktualizuje skalę wszystkich skrzynek podglądowych po zmianie chest.scale. */
    public void updateScale() {
        float scale = scale();
        for (Interaction interaction : new ArrayList<>(previews.values())) {
            if (!interaction.isValid()) {
                continue;
            }
            interaction.setInteractionWidth(1.25f * scale);
            interaction.setInteractionHeight(1.5f * scale);
            Location base = interaction.getLocation();
            for (Entity near : interaction.getNearbyEntities(1.5, 3.0, 1.5)) {
                if (near instanceof ItemDisplay display && isPreviewEntity(display)) {
                    display.setTransformation(transformation(scale, 0f, 0f));
                    Location target = base.clone();
                    target.setY(base.getY() + 0.5 * scale);
                    display.teleport(target);
                }
            }
        }
    }

    // ---------------------------------------------------------------- śnieg

    private void tickEffects() {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("snow.enabled", true)) {
            return;
        }
        int count = Math.max(1, cfg.getInt("snow.count", 8));
        double radius = cfg.getDouble("snow.radius", 1.6);
        double height = cfg.getDouble("snow.height", 3.2);
        boolean sparkles = cfg.getBoolean("snow.sparkles", true);
        float scale = scale();

        Iterator<Map.Entry<UUID, Interaction>> iterator = previews.entrySet().iterator();
        while (iterator.hasNext()) {
            Interaction interaction = iterator.next().getValue();
            if (!interaction.isValid()) {
                iterator.remove();
                continue;
            }
            Location location = interaction.getLocation();
            World world = location.getWorld();
            if (world == null || world.getNearbyPlayers(location, 40).isEmpty()) {
                continue;
            }
            world.spawnParticle(Particle.SNOWFLAKE, location.clone().add(0, height, 0), count, radius, 0.3, radius, 0.0);
            if (sparkles && random.nextInt(3) == 0) {
                world.spawnParticle(Particle.END_ROD, location.clone().add(0, 0.9 * scale, 0), 1, 0.6, 0.6, 0.6, 0.01);
            }
        }
    }

    // ---------------------------------------------------------------- eventy

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            register(entity);
        }
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            previews.remove(entity.getUniqueId());
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        Entity clicked = event.getRightClicked();
        if (!(clicked instanceof Interaction) || !isPreviewEntity(clicked)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        Long last = debounce.get(player.getUniqueId());
        if (last != null && now - last < 300) {
            return;
        }
        debounce.put(player.getUniqueId(), now);
        if (!player.hasPermission("swiatecznaskrzynka.podglad") && !player.hasPermission("swiatecznaskrzynka.admin")) {
            plugin.send(player, "no-permission");
            return;
        }
        plugin.gui().openPreview(player);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        ItemStack inHand = event.getItemInHand();
        if (isKey(inHand)) {
            event.setCancelled(true);
            return;
        }
        if (!isPreviewItem(inHand)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission("swiatecznaskrzynka.admin")) {
            plugin.send(player, "no-permission");
            return;
        }
        spawnPreview(event.getBlockPlaced().getLocation(), snapYaw(player));
        if (plugin.getConfig().getBoolean("preview-item.consume", false) && player.getGameMode() != GameMode.CREATIVE) {
            ItemStack stack = player.getInventory().getItem(event.getHand());
            if (stack != null) {
                stack.setAmount(stack.getAmount() - 1);
                player.getInventory().setItem(event.getHand(), stack.getAmount() <= 0 ? null : stack);
            }
        }
        plugin.send(player, "preview-placed");
    }
}
