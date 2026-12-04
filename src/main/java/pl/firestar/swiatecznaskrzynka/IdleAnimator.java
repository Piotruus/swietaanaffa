package pl.firestar.swiatecznaskrzynka;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Animacje „na luzie” dla postawionych skrzynek podglądowych: co kilka sekund skrzynka
 * podskakuje, obraca się, ściska i rozciąga (squash &amp; stretch), a wokół niej krążą iskry.
 * Wszystko działa na interpolacji ItemDisplay, więc jest płynne po stronie klienta.
 */
public final class IdleAnimator {

    private record Frame(float sx, float sy, float sz, float lift, float angle, int duration, int fx) {
    }

    private static final int FX_NONE = 0;
    private static final int FX_TAKEOFF = 1;
    private static final int FX_LAND = 2;
    private static final int FX_SPARKLE = 3;

    private static final class State {
        ItemDisplay display;
        List<Frame> frames;
        int index;
        long nextStart;
        long frameEnd;
        long nextLookup;
        long nextNearCheck;
        boolean near;
    }

    private final SwiatecznaSkrzynka plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Random random = new Random();
    private BukkitTask task;
    private long tick;

    public IdleAnimator(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        states.clear();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 20L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    // ---------------------------------------------------------------- pętla

    private void run() {
        tick++;
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("idle-animation.enabled", true)) {
            return;
        }
        List<Interaction> previews = plugin.chests().previews();
        Set<UUID> seen = new HashSet<>();

        for (Interaction interaction : previews) {
            if (!interaction.isValid()) {
                continue;
            }
            UUID id = interaction.getUniqueId();
            seen.add(id);
            State state = states.get(id);
            if (state == null) {
                state = new State();
                state.nextStart = tick + 20 + random.nextInt(60);
                states.put(id, state);
            }
            Location location = interaction.getLocation();
            World world = location.getWorld();
            if (world == null) {
                continue;
            }

            if (tick >= state.nextNearCheck) {
                state.near = !world.getNearbyPlayers(location, 48).isEmpty();
                state.nextNearCheck = tick + 10;
            }
            if (state.display == null || !state.display.isValid()) {
                if (tick >= state.nextLookup) {
                    state.nextLookup = tick + 40;
                    state.display = findDisplay(interaction);
                }
                if (state.display == null) {
                    continue;
                }
            }
            if (!state.near) {
                if (state.frames != null) {
                    resetPose(state);
                    state.frames = null;
                    state.nextStart = tick + 40;
                }
                continue;
            }

            if (cfg.getBoolean("idle-animation.orbit-particles", true) && tick % 2 == 0) {
                orbit(world, location);
            }

            if (state.frames == null) {
                if (tick >= state.nextStart) {
                    startCycle(state, interaction);
                }
            } else if (tick >= state.frameEnd) {
                state.index++;
                if (state.index >= state.frames.size()) {
                    resetPose(state);
                    state.frames = null;
                    int min = Math.max(1, cfg.getInt("idle-animation.min-seconds", 4));
                    int max = Math.max(min, cfg.getInt("idle-animation.max-seconds", 8));
                    state.nextStart = tick + 20L * (min + random.nextInt(max - min + 1)) + 4;
                } else {
                    applyFrame(state, interaction);
                }
            }
        }
        if (tick % 200 == 0) {
            states.keySet().retainAll(seen);
        }
    }

    private ItemDisplay findDisplay(Interaction interaction) {
        for (Entity near : interaction.getNearbyEntities(1.5, 3.0, 1.5)) {
            if (near instanceof ItemDisplay display && plugin.chests().isPreviewEntity(display)) {
                return display;
            }
        }
        return null;
    }

    private void startCycle(State state, Interaction interaction) {
        List<String> variants = plugin.getConfig().getStringList("idle-animation.variants");
        if (variants.isEmpty()) {
            variants = List.of("hop-spin", "double-hop", "pirouette", "wobble");
        }
        String variant = variants.get(random.nextInt(variants.size()));
        state.frames = build(variant);
        state.index = 0;
        applyFrame(state, interaction);
    }

    private void applyFrame(State state, Interaction interaction) {
        Frame frame = state.frames.get(state.index);
        float scale = plugin.chests().scale();
        float lift = frame.lift() * scale - 0.5f * scale * (1f - frame.sy());
        ItemDisplay display = state.display;
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(frame.duration());
        display.setTransformation(new Transformation(
                new Vector3f(0f, lift, 0f),
                new AxisAngle4f((float) Math.toRadians(frame.angle()), 0f, 1f, 0f),
                new Vector3f(scale * frame.sx(), scale * frame.sy(), scale * frame.sz()),
                new AxisAngle4f()));
        state.frameEnd = tick + frame.duration();
        effects(frame.fx(), interaction.getLocation(), scale);
    }

    private void resetPose(State state) {
        if (state.display == null || !state.display.isValid()) {
            return;
        }
        state.display.setInterpolationDelay(0);
        state.display.setInterpolationDuration(0);
        state.display.setTransformation(ChestManager.transformation(plugin.chests().scale(), 0f, 0f));
    }

    // ---------------------------------------------------------------- efekty

    private void orbit(World world, Location base) {
        float scale = plugin.chests().scale();
        double a = tick * 0.12;
        for (int k = 0; k < 2; k++) {
            double angle = a + k * Math.PI;
            double radius = 0.95 * scale;
            double height = 0.25 * scale + (0.5 + 0.5 * Math.sin(tick * 0.05 + k * 3.0)) * 1.1 * scale;
            world.spawnParticle(Particle.END_ROD,
                    base.getX() + Math.cos(angle) * radius,
                    base.getY() + height,
                    base.getZ() + Math.sin(angle) * radius,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private void effects(int fx, Location base, float scale) {
        if (fx == FX_NONE) {
            return;
        }
        World world = base.getWorld();
        if (world == null) {
            return;
        }
        FileConfiguration cfg = plugin.getConfig();
        boolean particles = cfg.getBoolean("idle-animation.particles", true);
        boolean sounds = cfg.getBoolean("idle-animation.sounds", true);
        Location center = base.clone().add(0, 0.5 * scale, 0);

        switch (fx) {
            case FX_TAKEOFF -> {
                if (sounds) {
                    world.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.9f + random.nextFloat() * 0.5f);
                }
                if (particles) {
                    world.spawnParticle(Particle.END_ROD, center, 14, 0.4 * scale, 0.4 * scale, 0.4 * scale, 0.04);
                    ring(world, base, Particle.CLOUD, 12, 0.12);
                }
            }
            case FX_LAND -> {
                if (sounds) {
                    world.playSound(base, Sound.BLOCK_SNOW_PLACE, 0.9f, 0.8f);
                    world.playSound(base, Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, 1.4f + random.nextFloat() * 0.4f);
                }
                if (particles) {
                    ring(world, base, Particle.CLOUD, 16, 0.18);
                    ring(world, base, Particle.SNOWFLAKE, 16, 0.12);
                    world.spawnParticle(Particle.SNOWFLAKE, center, 18, 0.5 * scale, 0.5 * scale, 0.5 * scale, 0.03);
                }
            }
            case FX_SPARKLE -> {
                if (sounds) {
                    world.playSound(base, Sound.BLOCK_NOTE_BLOCK_BELL, 0.35f, 1.0f + random.nextFloat() * 0.8f);
                }
                if (particles) {
                    world.spawnParticle(Particle.END_ROD, center, 6, 0.5 * scale, 0.5 * scale, 0.5 * scale, 0.03);
                }
            }
            default -> {
            }
        }
    }

    private void ring(World world, Location base, Particle particle, int points, double speed) {
        for (int i = 0; i < points; i++) {
            double angle = i * Math.PI * 2 / points;
            world.spawnParticle(particle, base.getX(), base.getY() + 0.1, base.getZ(),
                    0, Math.cos(angle), 0.02, Math.sin(angle), speed);
        }
    }

    // ---------------------------------------------------------------- warianty

    private List<Frame> build(String variant) {
        List<Frame> f = new ArrayList<>();
        switch (variant.toLowerCase()) {
            case "double-hop" -> {
                f.add(new Frame(1.08f, 0.90f, 1.08f, 0f, 0f, 4, FX_NONE));
                f.add(new Frame(0.96f, 1.08f, 0.96f, 0.35f, 0f, 4, FX_TAKEOFF));
                f.add(new Frame(1f, 1f, 1f, 0f, 0f, 4, FX_NONE));
                f.add(new Frame(1.10f, 0.86f, 1.10f, 0f, 0f, 2, FX_LAND));
                f.add(new Frame(0.95f, 1.10f, 0.95f, 0.60f, 90f, 4, FX_TAKEOFF));
                f.add(new Frame(0.98f, 1.04f, 0.98f, 0.80f, 180f, 4, FX_NONE));
                f.add(new Frame(0.98f, 1.04f, 0.98f, 0.40f, 270f, 4, FX_NONE));
                f.add(new Frame(1f, 1f, 1f, 0f, 360f, 4, FX_NONE));
                f.add(new Frame(1.14f, 0.82f, 1.14f, 0f, 360f, 2, FX_LAND));
                f.add(new Frame(1f, 1f, 1f, 0f, 360f, 5, FX_NONE));
            }
            case "pirouette" -> {
                f.add(new Frame(1.08f, 0.90f, 1.08f, 0f, 0f, 4, FX_NONE));
                f.add(new Frame(0.97f, 1.06f, 0.97f, 0.30f, 90f, 3, FX_TAKEOFF));
                for (int i = 2; i <= 8; i++) {
                    f.add(new Frame(0.97f, 1.05f, 0.97f, 0.30f, 90f * i, 3, i % 3 == 0 ? FX_SPARKLE : FX_NONE));
                }
                f.add(new Frame(1f, 1f, 1f, 0f, 720f, 3, FX_NONE));
                f.add(new Frame(1.12f, 0.84f, 1.12f, 0f, 720f, 2, FX_LAND));
                f.add(new Frame(1f, 1f, 1f, 0f, 720f, 5, FX_NONE));
            }
            case "wobble" -> {
                f.add(new Frame(1.06f, 0.92f, 1.06f, 0f, 0f, 3, FX_NONE));
                float[] angles = {14f, -14f, 11f, -11f, 6f, 0f};
                for (int i = 0; i < angles.length; i++) {
                    f.add(new Frame(1f, 1f, 1f, 0.06f, angles[i], 3, i % 2 == 0 ? FX_SPARKLE : FX_NONE));
                }
                f.add(new Frame(1f, 1f, 1f, 0f, 0f, 3, FX_NONE));
            }
            default -> { // hop-spin
                f.add(new Frame(1.10f, 0.86f, 1.10f, 0f, 0f, 5, FX_NONE));
                f.add(new Frame(0.94f, 1.10f, 0.94f, 0.60f, 90f, 4, FX_TAKEOFF));
                f.add(new Frame(0.97f, 1.04f, 0.97f, 0.75f, 180f, 4, FX_NONE));
                f.add(new Frame(0.97f, 1.04f, 0.97f, 0.35f, 270f, 4, FX_NONE));
                f.add(new Frame(1f, 1f, 1f, 0f, 360f, 4, FX_NONE));
                f.add(new Frame(1.12f, 0.84f, 1.12f, 0f, 360f, 2, FX_LAND));
                f.add(new Frame(0.97f, 1.05f, 0.97f, 0.10f, 360f, 3, FX_NONE));
                f.add(new Frame(1f, 1f, 1f, 0f, 360f, 4, FX_NONE));
            }
        }
        return f;
    }
}
