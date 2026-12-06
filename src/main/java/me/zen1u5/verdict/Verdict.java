
package me.zen1u5.verdict;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Verdict extends JavaPlugin implements Listener {

    private NamespacedKey verdictKey;
    private NamespacedKey slowKey;

    private final Map<UUID, Long> cooldowns = new HashMap<>();

    private static final long COOLDOWN = 90_000L;
    private static final long RELOAD = 5_000L;
    private static final double MAX_RANGE = 100.0;

    @Override
    public void onEnable() {
        verdictKey = new NamespacedKey(this, "verdict_crossbow");
        slowKey = new NamespacedKey(this, "verdict_slow");

        saveDefaultConfig();
        loadCooldowns();

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("Verdict enabled.");
    }

    @Override
    public void onDisable() {
        saveCooldowns();
        for (Player player : getServer().getOnlinePlayers()) {
            removeSlow(player);
        }
    }

    private ItemStack createVerdict() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        CrossbowMeta meta = (CrossbowMeta) item.getItemMeta();

        meta.setDisplayName("§4§lVERDICT");
        meta.setLore(java.util.List.of(
                "§7A weapon of final judgment.",
                "§c90-second cooldown",
                "§c5-second reload",
                "§c100-block range"
        ));

        meta.getPersistentDataContainer().set(
                verdictKey, PersistentDataType.BYTE, (byte) 1
        );

        item.setItemMeta(meta);
        return item;
    }

    private boolean isVerdict(ItemStack item) {
        if (item == null || item.getType() != Material.CROSSBOW
                || !item.hasItemMeta()) return false;

        return item.getItemMeta().getPersistentDataContainer()
                .has(verdictKey, PersistentDataType.BYTE);
    }

    private boolean holdingVerdict(Player player) {
        return isVerdict(player.getInventory().getItemInMainHand())
                || isVerdict(player.getInventory().getItemInOffHand());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {

        if (!sender.hasPermission("verdict.admin")) {
            sender.sendMessage("§cNo permission.");
            return true;
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("crossbow")
                && args[1].equalsIgnoreCase("give")) {

            Player target = getServer().getPlayerExact(args[2]);

            if (target == null) {
                sender.sendMessage("§cPlayer not found.");
                return true;
            }

            target.getInventory().addItem(createVerdict());
            sender.sendMessage("§aVerdict given to " + target.getName());
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage("§aVerdict config reloaded.");
            return true;
        }

        sender.sendMessage("§cUsage: /verdict crossbow give <player>");
        sender.sendMessage("§cUsage: /verdict reload");
        return true;
    }

    @EventHandler
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !isVerdict(event.getBow())) return;

        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();

        if (cooldowns.getOrDefault(id, 0L) > now) {
            event.setCancelled(true);
            player.sendMessage("§cVerdict is still on cooldown.");
            return;
        }

        if (!(event.getProjectile() instanceof Arrow)) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        Arrow arrow = player.launchProjectile(Arrow.class);
        arrow.setVelocity(player.getLocation().getDirection().multiply(3.0));
        arrow.setPickupStatus(Arrow.PickupStatus.DISALLOWED);

        cooldowns.put(id, now + COOLDOWN);
        saveCooldowns();

        player.sendMessage("§4VERDICT FIRED. §7Reload: 5 seconds.");
    }

    @EventHandler
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.getEntity() instanceof Player player
                && event.isGliding()
                && holdingVerdict(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        updateRestrictions(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        saveCooldowns();
    }

    private void updateRestrictions(Player player) {
        if (!holdingVerdict(player)) {
            removeSlow(player);
            return;
        }

        var attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);

        if (attribute != null && attribute.getModifier(slowKey) == null) {
            attribute.addModifier(new AttributeModifier(
                    slowKey,
                    -0.15,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1
            ));
        }
    }

    private void removeSlow(Player player) {
        var attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attribute != null) attribute.removeModifier(slowKey);
    }

    private void loadCooldowns() {
        for (String key : getConfig().getKeys(false)) {
            try {
                cooldowns.put(UUID.fromString(key), getConfig().getLong(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void saveCooldowns() {
        for (Map.Entry<UUID, Long> entry : cooldowns.entrySet()) {
            getConfig().set(entry.getKey().toString(), entry.getValue());
        }
        saveConfig();
    }
}
