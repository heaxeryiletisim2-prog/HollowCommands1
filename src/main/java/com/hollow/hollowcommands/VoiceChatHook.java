package com.hollow.hollowcommands;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import org.bukkit.entity.Player;

/**
 * Simple Voice Chat bağlantısı. Bu sınıf sadece Simple Voice Chat kuruluyken yüklenir.
 */
public final class VoiceChatHook implements VoicechatPlugin {

    private final HollowCommands plugin;

    private VoiceChatHook(HollowCommands plugin) {
        this.plugin = plugin;
    }

    static void register(HollowCommands plugin) {
        BukkitVoicechatService service =
                plugin.getServer().getServicesManager().load(BukkitVoicechatService.class);
        if (service != null) {
            service.registerPlugin(new VoiceChatHook(plugin));
            plugin.getLogger().info("Simple Voice Chat bağlantısı kuruldu.");
        }
    }

    @Override
    public String getPluginId() {
        return "HollowCommands";
    }

    @Override
    public void initialize(VoicechatApi api) {
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection connection = event.getSenderConnection();
        if (connection == null) {
            return;
        }
        Object handle = connection.getPlayer().getPlayer();
        if (handle instanceof Player player && plugin.isMuted(player)) {
            event.cancel();
        }
    }
}
