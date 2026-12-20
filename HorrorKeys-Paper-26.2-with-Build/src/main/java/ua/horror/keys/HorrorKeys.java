package ua.horror.keys;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Openable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;

public final class HorrorKeys extends JavaPlugin implements Listener {
    private NamespacedKey itemKey;
    private final Map<String, DoorLocation> doors = new HashMap<>();

    @Override
    public void onEnable() {
        itemKey = new NamespacedKey(this, "horror_key_id");
        loadDoors();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("HorrorKeys enabled: five keys ready.");
    }

    @Override
    public void onDisable() {
        saveDoors();
    }

    private boolean validKey(String key) {
        return key != null && key.matches("key[1-5]");
    }

    private ItemStack createKey(String id) {
        ItemStack item = new ItemStack(Material.TRIPWIRE_HOOK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD + "Ключ " + id.substring(3));
        meta.setLore(java.util.List.of(ChatColor.GRAY + "Ключ для хорор-карти"));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("hkeys")) return false;
        if (!sender.hasPermission("horrorkeys.admin")) {
            sender.sendMessage(ChatColor.RED + "Немає дозволу.");
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            Player target = Bukkit.getPlayerExact(args[1]);
            String id = args[2].toLowerCase();
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "Гравець не в мережі.");
                return true;
            }
            if (!validKey(id)) {
                sender.sendMessage(ChatColor.RED + "Вкажи key1, key2, key3, key4 або key5.");
                return true;
            }
            target.getInventory().addItem(createKey(id)).values().forEach(item ->
                    target.getWorld().dropItemNaturally(target.getLocation(), item));
            sender.sendMessage(ChatColor.GREEN + "Видано " + id + " гравцю " + target.getName());
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("bind")) {
            String id = args[1].toLowerCase();
            if (!validKey(id)) {
                sender.sendMessage(ChatColor.RED + "Вкажи key1-key5.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "Команду bind виконує гравець.");
                return true;
            }
            Block block = player.getTargetBlockExact(6);
            if (block == null || !(block.getBlockData() instanceof Openable)) {
                player.sendMessage(ChatColor.RED + "Подивись на двері в межах 6 блоків.");
                return true;
            }
            doors.put(id, new DoorLocation(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
            saveDoors();
            player.sendMessage(ChatColor.GREEN + "Двері прив'язано до " + id + ".");
            return true;
        }
        sender.sendMessage(ChatColor.YELLOW + "/hkeys give <гравець> <key1-key5>");
        sender.sendMessage(ChatColor.YELLOW + "/hkeys bind <key1-key5> — дивись на двері");
        return true;
    }

    @EventHandler
    public void onKeyUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.TRIPWIRE_HOOK || !item.hasItemMeta()) return;
        String id = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        if (!validKey(id)) return;

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        DoorLocation location = doors.get(id);
        if (location == null || !location.matches(clicked)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "Цей ключ не підходить.");
            return;
        }

        event.setCancelled(true);
        BlockState state = clicked.getState();
        if (!(state.getBlockData() instanceof Openable openable)) return;
        if (openable.isOpen()) {
            event.getPlayer().sendMessage(ChatColor.GRAY + "Двері вже відчинені.");
            return;
        }
        openable.setOpen(true);
        state.setBlockData(openable);
        state.update(true, false);
        event.getPlayer().sendMessage(ChatColor.GREEN + "Ключ підійшов. Двері відчиняються.");

        Bukkit.getScheduler().runTaskLater(this, () -> {
            Block current = clicked.getWorld().getBlockAt(clicked.getX(), clicked.getY(), clicked.getZ());
            BlockState currentState = current.getState();
            if (currentState.getBlockData() instanceof Openable currentOpenable && currentOpenable.isOpen()) {
                currentOpenable.setOpen(false);
                currentState.setBlockData(currentOpenable);
                currentState.update(true, false);
            }
        }, 100L);
    }

    private void loadDoors() {
        ConfigurationSection section = getConfig().getConfigurationSection("doors");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String world = section.getString(id + ".world");
            if (world != null) doors.put(id, new DoorLocation(world,
                    section.getInt(id + ".x"), section.getInt(id + ".y"), section.getInt(id + ".z")));
        }
    }

    private void saveDoors() {
        getConfig().set("doors", null);
        for (Map.Entry<String, DoorLocation> entry : doors.entrySet()) {
            String path = "doors." + entry.getKey();
            DoorLocation loc = entry.getValue();
            getConfig().set(path + ".world", loc.world);
            getConfig().set(path + ".x", loc.x);
            getConfig().set(path + ".y", loc.y);
            getConfig().set(path + ".z", loc.z);
        }
        saveConfig();
    }

    private record DoorLocation(String world, int x, int y, int z) {
        boolean matches(Block block) {
            return block.getWorld().getName().equals(world)
                    && block.getX() == x && block.getY() == y && block.getZ() == z;
        }
    }
}
