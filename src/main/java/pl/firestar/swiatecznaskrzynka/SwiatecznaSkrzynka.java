package pl.firestar.swiatecznaskrzynka;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Świąteczna Skrzynka – skrzynka 3D z podglądem dropu (GUI) i prawdziwym otwieraniem z animacją.
 */
public final class SwiatecznaSkrzynka extends JavaPlugin {

    private static final Map<String, String> MESSAGES = new LinkedHashMap<>();

    static {
        MESSAGES.put("prefix", "&b&lSKRZYNKA &8» &7");
        MESSAGES.put("no-permission", "&cNie masz uprawnień do tej komendy.");
        MESSAGES.put("player-only", "&cTa komenda jest tylko dla graczy.");
        MESSAGES.put("unknown", "&cNieznana podkomenda. Wpisz &e/{label} pomoc&c.");
        MESSAGES.put("usage", "&cUżycie: &e{usage}");
        MESSAGES.put("player-not-found", "&cNie znaleziono gracza &e{player}&c.");
        MESSAGES.put("no-key", "&cNie masz &eKlucza do Świątecznej Skrzynki&c!");
        MESSAGES.put("empty", "&cSkrzynka jest pusta – administrator nie dodał jeszcze nagród.");
        MESSAGES.put("already-opening", "&cJuż otwierasz skrzynkę!");
        MESSAGES.put("opened-for", "&aOtwarto skrzynkę dla gracza &e{player}&a.");
        MESSAGES.put("key-given", "&aDano &e{amount}x &aklucz graczowi &e{player}&a.");
        MESSAGES.put("key-received", "&aOtrzymałeś &e{amount}x &aKlucz do Świątecznej Skrzynki!");
        MESSAGES.put("preview-item-given", "&aOtrzymałeś skrzynkę podglądową. Postaw ją tam, gdzie ma stać.");
        MESSAGES.put("preview-placed", "&aPostawiono skrzynkę podglądową.");
        MESSAGES.put("preview-removed", "&aUsunięto skrzynkę podglądową.");
        MESSAGES.put("preview-none-near", "&cNie ma skrzynki podglądowej w promieniu 6 bloków.");
        MESSAGES.put("editor-saved", "&aZapisano &e{count} &aitemów w skrzynce.");
        MESSAGES.put("item-added", "&aDodano item do skrzynki (slot &e{slot}&a, waga &e{weight}&a).");
        MESSAGES.put("item-removed", "&aUsunięto item ze slotu &e{slot}&a.");
        MESSAGES.put("weight-set", "&aUstawiono wagę slotu &e{slot}&a na &e{weight}&a.");
        MESSAGES.put("chest-full", "&cSkrzynka jest pełna (maks. 54 itemy).");
        MESSAGES.put("hold-item", "&cMusisz trzymać item w ręce.");
        MESSAGES.put("invalid-number", "&cNieprawidłowa liczba.");
        MESSAGES.put("invalid-slot", "&cNieprawidłowy slot (1-54) albo slot jest pusty.");
        MESSAGES.put("cleared", "&aWyczyszczono wszystkie nagrody.");
        MESSAGES.put("clear-confirm", "&cAby wyczyścić wszystkie nagrody wpisz &e/{label} wyczysc potwierdz&c.");
        MESSAGES.put("scale-set", "&aUstawiono skalę skrzynki na &e{scale}&a.");
        MESSAGES.put("reloaded", "&aPrzeładowano konfigurację i nagrody.");
        MESSAGES.put("reward-received", "&aOtrzymałeś: &f{item}");
        MESSAGES.put("list-header", "&b&m      &r &b&lNagrody w skrzynce &b&m      ");
        MESSAGES.put("list-line", "&7Slot &e{slot}&7: &f{item} &7waga &e{weight} &7(&b{chance}%&7)");
        MESSAGES.put("list-empty", "&7Brak nagród. Użyj &e/{label} edytuj &7lub &e/{label} dodaj&7.");
        MESSAGES.put("broadcast", "&b&lSKRZYNKA &8» &e{player} &7wylosował &f{item} &7ze &bŚwiątecznej Skrzynki &7(szansa &b{chance}%&7)!");
        MESSAGES.put("title", "&a&lGratulacje!");
        MESSAGES.put("pack-no-url", "&cNajpierw wpisz link do paczki w config.yml (resource-pack.url) i zrób /{label} reload.");
        MESSAGES.put("pack-sent", "&aWysłano paczkę zasobów graczowi &e{player}&a.");
        MESSAGES.put("pack-failed", "&cPaczka zasobów się nie wczytała (&e{status}&c). Sprawdź resource-pack.url i sha1 w config.yml.");
    }

    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    public NamespacedKey keyPreview;
    public NamespacedKey keyPreviewItem;
    public NamespacedKey keyKeyItem;

    private RewardManager rewards;
    private ChestManager chests;
    private GuiManager gui;
    private AnimationManager animation;
    private IdleAnimator idle;
    private PackSender packs;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        fillMessages();

        keyPreview = new NamespacedKey(this, "preview");
        keyPreviewItem = new NamespacedKey(this, "preview_item");
        keyKeyItem = new NamespacedKey(this, "key_item");

        rewards = new RewardManager(this);
        rewards.load();
        chests = new ChestManager(this);
        gui = new GuiManager(this);
        animation = new AnimationManager(this);
        packs = new PackSender(this);

        getServer().getPluginManager().registerEvents(chests, this);
        getServer().getPluginManager().registerEvents(gui, this);
        getServer().getPluginManager().registerEvents(animation, this);
        getServer().getPluginManager().registerEvents(packs, this);

        PluginCommand command = getCommand("swiatecznaskrzynka");
        if (command != null) {
            SkrzynkaCommand executor = new SkrzynkaCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        chests.start();
        idle = new IdleAnimator(this);
        idle.start();
        getLogger().info("Świąteczna Skrzynka włączona. Nagród w skrzynce: " + rewards.all().size());
    }

    @Override
    public void onDisable() {
        if (animation != null) {
            animation.finishAll();
        }
        if (idle != null) {
            idle.stop();
        }
        if (chests != null) {
            chests.stop();
        }
    }

    public void reloadAll() {
        reloadConfig();
        fillMessages();
        rewards.load();
        chests.start();
        chests.updateScale();
        if (idle != null) {
            idle.start();
        }
    }

    private void fillMessages() {
        boolean changed = false;
        for (Map.Entry<String, String> entry : MESSAGES.entrySet()) {
            String path = "messages." + entry.getKey();
            if (!getConfig().isSet(path)) {
                getConfig().set(path, entry.getValue());
                changed = true;
            }
        }
        if (changed) {
            saveConfig();
        }
    }

    // ---------------------------------------------------------------- akcesory

    public RewardManager rewards() {
        return rewards;
    }

    public ChestManager chests() {
        return chests;
    }

    public GuiManager gui() {
        return gui;
    }

    public AnimationManager animation() {
        return animation;
    }

    public PackSender packs() {
        return packs;
    }

    // ---------------------------------------------------------------- teksty

    public String raw(String key) {
        return getConfig().getString("messages." + key, MESSAGES.getOrDefault(key, key));
    }

    /** Zwykły tekst z kodami &amp; i &amp;#RRGGBB. */
    public Component component(String text) {
        return legacy.deserialize(text == null ? "" : text);
    }

    /** Tekst do nazw/opisów itemów (bez domyślnej kursywy). */
    public Component itemText(String text) {
        return component(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Podmienia placeholdery (para: klucz, wartość – wartość może być Component). */
    public Component format(String text, Object... pairs) {
        Component result = component(text);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            final String key = String.valueOf(pairs[i]);
            final Object value = pairs[i + 1];
            final Component replacement = value instanceof Component comp ? comp : Component.text(String.valueOf(value));
            result = result.replaceText(b -> b.matchLiteral(key).replacement(replacement));
        }
        return result;
    }

    public void send(CommandSender sender, String key, Object... pairs) {
        sender.sendMessage(format(raw("prefix") + raw(key), pairs));
    }

    public Component itemName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component name;
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
            name = meta.displayName();
        } else {
            name = Component.translatable(item.getType().translationKey());
        }
        if (item.getAmount() > 1) {
            name = name.append(Component.text(" x" + item.getAmount(), NamedTextColor.GRAY));
        }
        return name.hoverEvent(item.asHoverEvent());
    }

    public static String fmt(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.005) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
