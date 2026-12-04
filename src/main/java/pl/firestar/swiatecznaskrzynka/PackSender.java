package pl.firestar.swiatecznaskrzynka;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.util.Locale;
import java.util.UUID;

/**
 * Wysyła graczom paczkę z teksturami skrzynki. Dodaje ją OBOK istniejącej paczki serwera
 * (nie zastępuje jej), więc nie trzeba niczego scalać z własną paczką.
 */
public final class PackSender implements Listener {

    /** Stałe ID paczki – ponowne wysłanie podmienia tę paczkę, a nie dubluje. */
    public static final UUID PACK_ID = UUID.fromString("5f1e57a2-6c3b-4d1b-9a77-2f6d9e0c1a10");

    private final SwiatecznaSkrzynka plugin;

    public PackSender(SwiatecznaSkrzynka plugin) {
        this.plugin = plugin;
    }

    public boolean hasUrl() {
        String url = plugin.getConfig().getString("resource-pack.url", "");
        return url != null && !url.isBlank();
    }

    public boolean send(Player player) {
        FileConfiguration cfg = plugin.getConfig();
        String url = cfg.getString("resource-pack.url", "").trim();
        if (url.isEmpty()) {
            return false;
        }
        byte[] hash = parseHash(cfg.getString("resource-pack.sha1", ""));
        String prompt = cfg.getString("resource-pack.prompt", "");
        String coloured = (prompt == null || prompt.isBlank())
                ? null
                : ChatColor.translateAlternateColorCodes('&', prompt);
        try {
            player.addResourcePack(PACK_ID, url, hash, coloured, cfg.getBoolean("resource-pack.force", false));
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Nie udało się wysłać paczki zasobów graczowi " + player.getName() + ": " + ex.getMessage());
            return false;
        }
    }

    private byte[] parseHash(String hex) {
        if (hex == null) {
            return null;
        }
        String clean = hex.trim().toLowerCase(Locale.ROOT);
        if (clean.length() != 40) {
            return null;
        }
        byte[] out = new byte[20];
        try {
            for (int i = 0; i < 20; i++) {
                out[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return out;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("resource-pack.send-on-join", true) || !hasUrl()) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                send(player);
            }
        }, 40L);
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) {
            return;
        }
        String status = event.getStatus().name();
        if (status.startsWith("FAILED") || status.equals("INVALID_URL")) {
            Player player = event.getPlayer();
            plugin.getLogger().warning("Paczka zasobów u gracza " + player.getName() + ": " + status
                    + " (sprawdź resource-pack.url i resource-pack.sha1 w config.yml)");
            if (player.hasPermission("swiatecznaskrzynka.admin")) {
                plugin.send(player, "pack-failed", "{status}", status);
            }
        }
    }
}
