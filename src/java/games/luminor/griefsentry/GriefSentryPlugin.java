package games.luminor.griefsentry;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.WallSkull;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

public class GriefSentryPlugin extends JavaPlugin implements Listener {
    private String msgTnt;
    private String msgWitherSkull;
    private String msgFire;
    private String msgDispenser;
    private String msgReloadDone;
    private String msgReloadNoPerm;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadMessages();
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    private void loadMessages() {
        msgTnt = color(getConfig().getString(
                "messages.tnt_blocked",
                "&cУ вас нет прав на установку TNT. Чтобы разблокировать — обратитесь к администрации."
        ));
        msgWitherSkull = color(getConfig().getString(
                "messages.wither_skull_blocked",
                "&cУ вас нет прав на установку головы визер-скелета. Чтобы разблокировать — обратитесь к администрации."
        ));
        msgFire = color(getConfig().getString(
                "messages.fire_blocked",
                "&cУ вас нет прав на поджог. Чтобы разблокировать — обратитесь к администрации."
        ));
        msgDispenser = color(getConfig().getString(
                "messages.dispenser_blocked",
                "&cУ вас нет прав на установку/использование раздатчика. Чтобы разблокировать — обратитесь к администрации."
        ));
        msgReloadDone = color(getConfig().getString(
                "messages.reload_done",
                "&aКонфиг GriefSentry перезагружен."
        ));
        msgReloadNoPerm = color(getConfig().getString(
                "messages.reload_no_perm",
                "&cУ вас нет прав на эту команду."
        ));
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        Material type = block.getType();
        Player player = event.getPlayer();

        if (type == Material.TNT) {
            if (!player.hasPermission("griefsentry.unsafe.tnt")) {
                block.setType(Material.RED_CONCRETE, false);
                player.sendMessage(msgTnt);
            }
            return;
        }

        if (type == Material.WITHER_SKELETON_SKULL || type == Material.WITHER_SKELETON_WALL_SKULL) {
            if (!player.hasPermission("griefsentry.unsafe.wither_skull")) {
                replaceWithPlayerHead(block);
                player.sendMessage(msgWitherSkull);
            }
        }

        if (type == Material.DISPENSER) {
            if (!player.hasPermission("griefsentry.unsafe.dispenser")) {
                event.setCancelled(true);
                player.sendMessage(msgDispenser);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            return;
        }
        Player player = event.getPlayer();

        if (clicked.getType() == Material.DISPENSER) {
            if (player.hasPermission("griefsentry.unsafe.dispenser")) {
                return;
            }
            event.setCancelled(true);
            player.sendMessage(msgDispenser);
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }
        Material itemType = item.getType();
        if (clicked.getType() == Material.TNT) {
            if (player.hasPermission("griefsentry.unsafe.tnt")) {
                return;
            }
            if (itemType != Material.FLINT_AND_STEEL && itemType != Material.FIRE_CHARGE) {
                return;
            }
            event.setCancelled(true);
            player.sendMessage(msgTnt);
            return;
        }

        if (itemType == Material.TNT_MINECART) {
            if (player.hasPermission("griefsentry.unsafe.tnt")) {
                return;
            }
            if (!isRail(clicked.getType())) {
                return;
            }
            event.setCancelled(true);
            if (player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                int amount = item.getAmount();
                if (amount <= 1) {
                    if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
                        player.getInventory().setItemInOffHand(null);
                    } else {
                        player.getInventory().setItemInMainHand(null);
                    }
                } else {
                    item.setAmount(amount - 1);
                }
            }
            Minecart cart = clicked.getWorld().spawn(clicked.getLocation().add(0.5, 0.0625, 0.5), Minecart.class);
            cart.setCustomName(null);
            player.sendMessage(msgTnt);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        if (player.hasPermission("griefsentry.unsafe.fire")) {
            return;
        }
        if (event.getCause() != BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL
                && event.getCause() != BlockIgniteEvent.IgniteCause.FIREBALL) {
            return;
        }
        Block target = event.getBlock();
        if (isPortalIgnition(target)) {
            return;
        }
        event.setCancelled(true);
        player.sendMessage(msgFire);
    }

    private boolean isPortalIgnition(Block block) {
        if (!isInteriorBlock(block)) {
            return false;
        }
        return isValidPortalFrame(block, BlockFace.EAST, BlockFace.WEST)
                || isValidPortalFrame(block, BlockFace.NORTH, BlockFace.SOUTH);
    }

    private boolean isValidPortalFrame(Block center, BlockFace positive, BlockFace negative) {
        int left = findBoundaryOffset(center, negative);
        int right = findBoundaryOffset(center, positive);
        int down = findBoundaryOffset(center, BlockFace.DOWN);
        int up = findBoundaryOffset(center, BlockFace.UP);

        if (left == Integer.MIN_VALUE || right == Integer.MIN_VALUE
                || down == Integer.MIN_VALUE || up == Integer.MIN_VALUE) {
            return false;
        }

        int width = right - left - 1;
        int height = up - down - 1;
        if (width < 2 || height < 3) {
            return false;
        }

        for (int x = left; x <= right; x++) {
            if (!isObsidian(getRelative(center, positive, negative, x, down))) {
                return false;
            }
            if (!isObsidian(getRelative(center, positive, negative, x, up))) {
                return false;
            }
        }

        for (int y = down; y <= up; y++) {
            if (!isObsidian(getRelative(center, positive, negative, left, y))) {
                return false;
            }
            if (!isObsidian(getRelative(center, positive, negative, right, y))) {
                return false;
            }
        }

        for (int x = left + 1; x <= right - 1; x++) {
            for (int y = down + 1; y <= up - 1; y++) {
                if (!isInteriorBlock(getRelative(center, positive, negative, x, y))) {
                    return false;
                }
            }
        }

        return true;
    }

    private int findBoundaryOffset(Block center, BlockFace direction) {
        for (int i = 1; i <= 21; i++) {
            Block b = center.getRelative(direction, i);
            if (isObsidian(b)) {
                return direction == BlockFace.DOWN || direction == BlockFace.WEST || direction == BlockFace.NORTH
                        ? -i
                        : i;
            }
            if (!isInteriorBlock(b)) {
                return Integer.MIN_VALUE;
            }
        }
        return Integer.MIN_VALUE;
    }

    private Block getRelative(Block center, BlockFace positive, BlockFace negative, int xOffset, int yOffset) {
        Block base = yOffset >= 0
                ? center.getRelative(BlockFace.UP, yOffset)
                : center.getRelative(BlockFace.DOWN, -yOffset);
        if (xOffset == 0) {
            return base;
        }
        return xOffset > 0 ? base.getRelative(positive, xOffset) : base.getRelative(negative, -xOffset);
    }

    private boolean isObsidian(Block block) {
        return block.getType() == Material.OBSIDIAN;
    }

    private boolean isInteriorBlock(Block block) {
        Material type = block.getType();
        return type == Material.AIR || type == Material.FIRE || type == Material.NETHER_PORTAL;
    }

    private boolean isRail(Material type) {
        return type == Material.RAIL
                || type == Material.POWERED_RAIL
                || type == Material.DETECTOR_RAIL
                || type == Material.ACTIVATOR_RAIL;
    }

    private void replaceWithPlayerHead(Block block) {
        BlockData oldData = block.getBlockData();
        if (block.getType() == Material.WITHER_SKELETON_WALL_SKULL) {
            BlockData newData = Bukkit.createBlockData(Material.PLAYER_WALL_HEAD);
            if (newData instanceof WallSkull && oldData instanceof WallSkull) {
                ((WallSkull) newData).setFacing(((WallSkull) oldData).getFacing());
            }
            block.setBlockData(newData, false);
            return;
        }

        BlockData newData = Bukkit.createBlockData(Material.PLAYER_HEAD);
        if (newData instanceof Rotatable && oldData instanceof Rotatable) {
            ((Rotatable) newData).setRotation(((Rotatable) oldData).getRotation());
        }
        block.setBlockData(newData, false);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("griefsentry")) {
            return false;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("griefsentry.admin")) {
                sender.sendMessage(msgReloadNoPerm);
                return true;
            }
            reloadConfig();
            loadMessages();
            sender.sendMessage(msgReloadDone);
            return true;
        }
        return false;
    }
}
