package com.hollow.hollowcommands;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HollowCommands extends JavaPlugin implements Listener, TabExecutor {

    private final Set<UUID> mutedPlayers = ConcurrentHashMap.newKeySet();
    private volatile boolean globalMute = false;
    private volatile boolean commandsMuted = false;
    private File dataFile;

    @Override
    public void onEnable() {
        dataFile = new File(getDataFolder(), "data.yml");
        loadData();

        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("hollowcommands") != null) {
            getCommand("hollowcommands").setExecutor(this);
            getCommand("hollowcommands").setTabCompleter(this);
        }

        if (getServer().getPluginManager().getPlugin("voicechat") != null) {
            try {
                VoiceChatHook.register(this);
            } catch (Throwable t) {
                getLogger().warning("Simple Voice Chat bağlantısı kurulamadı: " + t.getMessage());
            }
        } else {
            getLogger().warning("Simple Voice Chat bulunamadı. Sadece normal sohbet susturulacak.");
        }

        if (commandsMuted) {
            Bukkit.getScheduler().runTask(this, () -> applyToAllWorlds(true));
        }
    }

    @Override
    public void onDisable() {
        saveData();
    }

    // ------------------------------------------------------------------
    // Susturma kontrolü (sohbet + sesli sohbet burayı kullanır)
    // ------------------------------------------------------------------

    public boolean isMuted(Player player) {
        if (mutedPlayers.contains(player.getUniqueId())) {
            return true;
        }
        return globalMute && !(player.isOp() || player.hasPermission("hollowcommands.bypass"));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (isMuted(player)) {
            event.setCancelled(true);
            player.sendMessage(msg("Susturulduğunuz için sohbete yazamazsınız.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (commandsMuted) {
            World world = event.getWorld();
            Bukkit.getScheduler().runTask(this, () -> applyToWorld(world, true));
        }
    }

    // ------------------------------------------------------------------
    // Komutlar
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "mute" -> handleMute(sender, args);
            case "unmute" -> handleUnmute(sender, args);
            case "mutecommands" -> handleMuteCommands(sender);
            default -> sendUsage(sender);
        }
        return true;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(msg("Kullanım:", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /HollowCommands Mute (oyuncu_adı)", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("  /HollowCommands Mute  (op olmayan herkesi susturur)", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("  /HollowCommands Unmute (oyuncu_adı)", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("  /HollowCommands Unmute  (toplu susturmayı kaldırır)", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("  /HollowCommands MuteCommands  (komut mesajlarını aç/kapat)", NamedTextColor.GRAY));
    }

    private void handleMute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            globalMute = true;
            saveData();
            sender.sendMessage(msg("Op olmayan tüm oyuncular susturuldu (sohbet ve sesli sohbet).", NamedTextColor.GREEN));
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (isMuted(p)) {
                    p.sendMessage(msg("Sohbet ve sesli sohbet yöneticiler tarafından kapatıldı.", NamedTextColor.RED));
                }
            }
            return;
        }

        UUID uuid = resolveUuid(args[1]);
        if (uuid == null) {
            sender.sendMessage(msg("Oyuncu bulunamadı: " + args[1], NamedTextColor.RED));
            return;
        }

        mutedPlayers.add(uuid);
        saveData();
        sender.sendMessage(msg(args[1] + " susturuldu (sohbet ve sesli sohbet).", NamedTextColor.GREEN));
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            online.sendMessage(msg("Susturuldunuz.", NamedTextColor.RED));
        }
    }

    private void handleUnmute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            globalMute = false;
            saveData();
            sender.sendMessage(msg("Toplu susturma kaldırıldı.", NamedTextColor.GREEN));
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!isMuted(p)) {
                    p.sendMessage(msg("Sohbet ve sesli sohbet tekrar açıldı.", NamedTextColor.GREEN));
                }
            }
            return;
        }

        UUID uuid = resolveUuid(args[1]);
        if (uuid == null) {
            sender.sendMessage(msg("Oyuncu bulunamadı: " + args[1], NamedTextColor.RED));
            return;
        }

        if (!mutedPlayers.remove(uuid)) {
            sender.sendMessage(msg(args[1] + " zaten tek başına susturulmamış.", NamedTextColor.YELLOW));
            return;
        }
        saveData();
        sender.sendMessage(msg(args[1] + " için susturma kaldırıldı.", NamedTextColor.GREEN));
        Player online = Bukkit.getPlayer(uuid);
        if (online != null && !isMuted(online)) {
            online.sendMessage(msg("Susturmanız kaldırıldı.", NamedTextColor.GREEN));
        }
    }

    private void handleMuteCommands(CommandSender sender) {
        commandsMuted = !commandsMuted;
        saveData();
        applyToAllWorlds(commandsMuted);
        if (commandsMuted) {
            sender.sendMessage(msg("Komut mesajları gizlendi (oyun modu, tp vb.).", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(msg("Komut mesajları tekrar görünür.", NamedTextColor.YELLOW));
        }
    }

    private UUID resolveUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached != null ? cached.getUniqueId() : null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("Mute", "Unmute", "MuteCommands")) {
                if (s.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    result.add(s);
                }
            }
        } else if (args.length == 2
                && (args[0].equalsIgnoreCase("mute") || args[0].equalsIgnoreCase("unmute"))) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    result.add(p.getName());
                }
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Komut mesajlarını gizleme (sendCommandFeedback + logAdminCommands)
    // ------------------------------------------------------------------

    private void applyToAllWorlds(boolean hide) {
        for (World world : Bukkit.getWorlds()) {
            applyToWorld(world, hide);
        }
    }

    private void applyToWorld(World world, boolean hide) {
        boolean snake = usesSnakeCaseGameRules();
        String feedback = snake ? "send_command_feedback" : "sendCommandFeedback";
        String adminLog = snake ? "log_admin_commands" : "logAdminCommands";
        String value = hide ? "false" : "true";
        String prefix = "execute in " + world.getKey() + " run gamerule ";

        if (hide) {
            // Önce yönetici yayınını kapat, sonra geri bildirimi
            run(prefix + adminLog + " " + value);
            run(prefix + feedback + " " + value);
        } else {
            run(prefix + feedback + " " + value);
            run(prefix + adminLog + " " + value);
        }
    }

    private void run(String command) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    /** 1.21.11 ve sonrasında oyun kuralı adları snake_case oldu. */
    private boolean usesSnakeCaseGameRules() {
        try {
            String[] parts = Bukkit.getMinecraftVersion().split("\\.");
            if (!parts[0].equals("1")) {
                return true;
            }
            int minor = Integer.parseInt(parts[1]);
            int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            return minor > 21 || (minor == 21 && patch >= 11);
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Kayıt
    // ------------------------------------------------------------------

    private void loadData() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dataFile);
        for (String s : yaml.getStringList("susturulanlar")) {
            try {
                mutedPlayers.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
            }
        }
        globalMute = yaml.getBoolean("herkes-susturuldu", false);
        commandsMuted = yaml.getBoolean("komut-mesajlari-gizli", false);
    }

    private void saveData() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<String> ids = new ArrayList<>();
        for (UUID id : mutedPlayers) {
            ids.add(id.toString());
        }
        yaml.set("susturulanlar", ids);
        yaml.set("herkes-susturuldu", globalMute);
        yaml.set("komut-mesajlari-gizli", commandsMuted);
        try {
            getDataFolder().mkdirs();
            yaml.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("data.yml kaydedilemedi: " + e.getMessage());
        }
    }

    private static Component msg(String text, NamedTextColor color) {
        return Component.text("[HollowCommands] ", NamedTextColor.AQUA)
                .append(Component.text(text, color));
    }
}
