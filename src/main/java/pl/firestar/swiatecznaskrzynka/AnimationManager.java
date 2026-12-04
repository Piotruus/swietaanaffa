package pl.firestar.swiatecznaskrzynka;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Prawdziwe otwieranie skrzynki: losowanie z wagami, animacja ruletki w GUI,
 * trzęsąca się skrzynka 3D przed graczem i efekty (śnieg, dźwięki, title).
 * Nagroda jest wylosowana na początku i zawsze trafia do gracza (też gdy zamknie GUI / wyjdzie z serwera).
 */
public final class AnimationManager implements Listener {

    private final SwiatecznaSkrzynka plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public AnimationManager(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    /** Otwiera skrzynkę graczowi. {@code consumeKey} = czy wymagać i zabrać klucz. */
    public boolean open(Player player, boolean consumeKey) {
        if (sessions.containsKey(player.getUniqueId())) {
            plugin.send(player, "already-opening");
            return false;
        }
        if (plugin.rewards().isEmpty()) {
            plugin.send(player, "empty");
            return false;
        }
        if (consumeKey && plugin.getConfig().getBoolean("key.required", true)) {
            if (!plugin.chests().takeKey(player)) {
                plugin.send(player, "no-key");
                return false;
            }
        }
        Reward win = plugin.rewards().pick();
        if (win == null) {
            plugin.send(player, "empty");
            return false;
        }
        Session session = new Session(player, win);
        sessions.put(player.getUniqueId(), session);
        try {
            session.start();
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Błąd animacji skrzynki – nagroda zostaje przyznana od razu", ex);
            session.finish(true);
        }
        return true;
    }

    public void finishAll() {
        for (Session session : new ArrayList<>(sessions.values())) {
            if (!session.finished) {
                session.finish(true);
            } else {
                session.cleanup();
            }
        }
        sessions.clear();
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuiManager.AnimationHolder)) {
            return;
        }
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null && !session.finished) {
            session.finish(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null) {
            return;
        }
        if (!session.finished) {
            session.finish(true);
        } else {
            session.cleanup();
        }
    }

    // ================================================================== sesja

    private final class Session {

        private final Player player;
        private final Reward win;
        private Inventory inventory;
        private ItemStack[] strip;
        private int steps;
        private int step;
        private int phase;
        private boolean finished;
        private BukkitTask task;
        private ItemDisplay display;
        private final List<Material> decoration = new ArrayList<>();

        Session(Player player, Reward win) {
            this.player = player;
            this.win = win;
            for (String name : plugin.getConfig().getStringList("animation.decoration")) {
                Material material = Material.matchMaterial(name);
                if (material != null && material.isItem() && !material.isAir()) {
                    decoration.add(material);
                }
            }
        }

        void start() {
            FileConfiguration cfg = plugin.getConfig();
            steps = Math.max(15, cfg.getInt("animation.steps", 40));
            strip = new ItemStack[steps + 9];
            for (int i = 0; i < strip.length; i++) {
                strip[i] = plugin.rewards().randomForDisplay().item.clone();
            }
            strip[steps + 4] = win.item.clone();

            GuiManager.AnimationHolder holder = new GuiManager.AnimationHolder();
            inventory = Bukkit.createInventory(holder, 27,
                    plugin.component(cfg.getString("animation.title", "&c&lŚwiąteczna Skrzynka")));
            holder.inventory = inventory;

            renderDecoration();
            renderWindow(0);
            player.openInventory(inventory);
            if (cfg.getBoolean("animation.show-chest", true)) {
                spawnDisplay();
            }
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 1.0f, 1.0f);
            task = Bukkit.getScheduler().runTaskLater(plugin, this::tick, 12L);
        }

        // ---------------------------------------------------------- krok animacji

        private void tick() {
            if (finished) {
                return;
            }
            if (!player.isOnline()) {
                finish(true);
                return;
            }
            step++;
            renderWindow(step);
            float progress = Math.min(1f, (float) step / steps);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.8f + 0.9f * progress);
            if (step % 2 == 0) {
                phase++;
                renderDecoration();
            }
            animateChest(progress);
            if (step >= steps) {
                task = Bukkit.getScheduler().runTaskLater(plugin, () -> finish(false), 6L);
                return;
            }
            task = Bukkit.getScheduler().runTaskLater(plugin, this::tick, delayFor(progress));
        }

        private long delayFor(float progress) {
            if (progress < 0.45f) {
                return 1L;
            }
            if (progress < 0.65f) {
                return 2L;
            }
            if (progress < 0.80f) {
                return 3L;
            }
            if (progress < 0.90f) {
                return 4L;
            }
            if (progress < 0.96f) {
                return 6L;
            }
            return 9L;
        }

        private void renderWindow(int start) {
            for (int k = 0; k < 9; k++) {
                inventory.setItem(9 + k, strip[start + k]);
            }
        }

        private void renderDecoration() {
            for (int i = 0; i < 9; i++) {
                inventory.setItem(i, decorationItem(i));
                inventory.setItem(18 + i, decorationItem(8 - i));
            }
            inventory.setItem(4, pointer("&e&l▼"));
            inventory.setItem(22, pointer("&e&l▲"));
        }

        private ItemStack decorationItem(int index) {
            if (decoration.isEmpty()) {
                return null;
            }
            Material material = decoration.get(Math.floorMod(index + phase, decoration.size()));
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setHideTooltip(true);
                item.setItemMeta(meta);
            }
            return item;
        }

        private ItemStack pointer(String name) {
            Material material = Material.matchMaterial(plugin.getConfig().getString("animation.pointer", "LANTERN"));
            if (material == null || !material.isItem() || material.isAir()) {
                material = Material.LANTERN;
            }
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(plugin.itemText(name));
                item.setItemMeta(meta);
            }
            return item;
        }

        // ---------------------------------------------------------- skrzynka 3D

        private void spawnDisplay() {
            final float scale = plugin.chests().scale();
            Location base = player.getLocation();
            double yawRadians = Math.toRadians(base.getYaw());
            Vector direction = new Vector(-Math.sin(yawRadians), 0, Math.cos(yawRadians));
            Location location = base.clone().add(direction.multiply(2.4));
            location.setY(base.getY() + 0.5 * scale);
            location.setYaw(base.getYaw() + 180f);
            location.setPitch(0f);
            World world = location.getWorld();
            if (world == null) {
                return;
            }
            display = world.spawn(location, ItemDisplay.class, entity -> {
                plugin.chests().configureDisplay(entity, scale);
                entity.setPersistent(false);
            });
        }

        private void applyTransform(float scaleMultiplier, float angle, float lift, int duration) {
            if (display == null || !display.isValid()) {
                return;
            }
            float scale = plugin.chests().scale() * scaleMultiplier;
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(duration);
            display.setTransformation(new Transformation(
                    new Vector3f(0f, lift, 0f),
                    new AxisAngle4f((float) Math.toRadians(angle), 0f, 1f, 0f),
                    new Vector3f(scale, scale, scale),
                    new AxisAngle4f()));
        }

        private void animateChest(float progress) {
            if (display == null || !display.isValid()) {
                return;
            }
            float angle = (step % 2 == 0 ? 1f : -1f) * (3f + 9f * progress);
            float lift = step % 2 == 0 ? 0.02f + 0.10f * progress : 0f;
            applyTransform(1.0f + 0.05f * progress, angle, lift, 2);
            Location at = display.getLocation().add(0, 0.8 * plugin.chests().scale(), 0);
            World world = at.getWorld();
            if (world != null) {
                world.spawnParticle(Particle.SNOWFLAKE, at, 3, 0.4, 0.4, 0.4, 0.01);
            }
        }

        // ---------------------------------------------------------- koniec

        void finish(boolean early) {
            if (finished) {
                return;
            }
            finished = true;
            if (task != null) {
                task.cancel();
            }
            giveReward();
            announce(early);
            if (!early && inventory != null) {
                for (int slot = 9; slot < 18; slot++) {
                    inventory.setItem(slot, slot == 13 ? win.item.clone() : null);
                }
            }
            if (early) {
                cleanup();
                return;
            }
            long delay = Math.max(10, plugin.getConfig().getInt("animation.close-delay-ticks", 50));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()
                        && player.getOpenInventory().getTopInventory().getHolder() instanceof GuiManager.AnimationHolder) {
                    player.closeInventory();
                }
                cleanup();
            }, delay);
        }

        void cleanup() {
            if (display != null && display.isValid()) {
                display.remove();
            }
            display = null;
            sessions.remove(player.getUniqueId());
        }

        private void giveReward() {
            Map<Integer, ItemStack> left = player.getInventory().addItem(win.item.clone());
            for (ItemStack rest : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
        }

        private void announce(boolean early) {
            Component name = plugin.itemName(win.item);
            player.sendMessage(plugin.format(plugin.raw("prefix") + plugin.raw("reward-received"), "{item}", name));
            double chance = plugin.rewards().chancePercent(win);

            Location at;
            if (display != null && display.isValid()) {
                at = display.getLocation().add(0, 0.8 * plugin.chests().scale(), 0);
                applyTransform(1.4f, 0f, 0.25f, 5);
            } else {
                at = player.getLocation().add(0, 1.0, 0);
            }
            World world = at.getWorld();
            if (world != null) {
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, at, 50, 0.5, 0.5, 0.5, 0.35);
                world.spawnParticle(Particle.SNOWFLAKE, at, 60, 0.7, 0.6, 0.7, 0.08);
                world.spawnParticle(Particle.END_ROD, at, 25, 0.5, 0.5, 0.5, 0.15);
            }
            if (!early) {
                player.showTitle(Title.title(
                        plugin.component(plugin.raw("title")),
                        name,
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3000), Duration.ofMillis(600))));
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            }

            FileConfiguration cfg = plugin.getConfig();
            if (cfg.getBoolean("broadcast.enabled", true) && chance <= cfg.getDouble("broadcast.threshold-percent", 10.0)) {
                Bukkit.broadcast(plugin.format(plugin.raw("broadcast"),
                        "{player}", player.getName(),
                        "{item}", name,
                        "{chance}", SwiatecznaSkrzynka.fmt(chance)));
            }
        }
    }
}
