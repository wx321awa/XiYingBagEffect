package com.xiying.bageffect;

import de.tr7zw.nbtapi.NBTItem;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.StringUtil;

import java.util.*;

/**
 * BagEffect —— 背包里携带特定物品即持续获得药水效果。
 * 物品用 NBT 标记识别（默认 nbt key = xiying_effect），无法伪造。
 * 每 check-interval-ticks 扫描一次在线玩家背包：有标记物品则上效果并刷新时长，无则移除。
 */
public class BagEffect extends JavaPlugin implements TabExecutor, Listener {

    private static final String PREFIX = ChatColor.translateAlternateColorCodes('&', "&8[&b曦荧&8] &f");
    private final Set<String> managedEffectNames = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getServer().getPluginManager().getPlugin("NBT-API") == null) {
            // NBT-API 的插件名可能是 ItemNBTAPI，做宽松检测
            getLogger().info("提示：未检测到 NBT-API 插件名匹配，若识别失败请确认 NBT-API 已安装");
        }
        rebuildManagedEffects();
        Objects.requireNonNull(getCommand("bagitem")).setExecutor(this);
        Objects.requireNonNull(getCommand("bagitem")).setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);

        int ticks = getConfig().getInt("settings.check-interval-ticks", 20);
        if (ticks < 1) ticks = 20;
        new BukkitRunnable() {
            @Override public void run() { scanAll(); }
        }.runTaskTimer(this, 20L, ticks);

        getLogger().info("BagEffect 已启用，检测间隔 " + ticks + " tick，管理效果: " + managedEffectNames);
    }

    private void rebuildManagedEffects() {
        managedEffectNames.clear();
        ConfigurationSection items = getConfig().getConfigurationSection("items");
        if (items == null) return;
        for (String key : items.getKeys(false)) {
            List<Map<?, ?>> effs = items.getMapList(key + ".effects");
            for (Map<?, ?> m : effs) {
                Object n = m.get("name");
                if (n != null) managedEffectNames.add(n.toString().toUpperCase(Locale.ROOT));
            }
        }
    }

    /** 扫描所有在线玩家 */
    private void scanAll() {
        for (Player p : getServer().getOnlinePlayers()) scanPlayer(p);
    }

    private void scanPlayer(Player p) {
        Set<String> active = new HashSet<>();
        int duration = getConfig().getInt("settings.effect-duration-ticks", 400);
        if (duration < 20) duration = 400;
        String nbtKey = getConfig().getString("settings.nbt-key", "xiying_effect");
        boolean removeAbsence = getConfig().getBoolean("settings.remove-on-absence", true);

        ConfigurationSection items = getConfig().getConfigurationSection("items");
        if (items == null) return;

        // 检测背包（含盔甲位? 默认只背包 storage，不含末影箱）
        for (ItemStack it : p.getInventory().getContents()) {
            if (it == null || it.getType().isAir()) continue;
            String mark;
            try {
                NBTItem nbt = new NBTItem(it);
                mark = nbt.getString(nbtKey);
            } catch (Throwable t) { continue; }
            if (mark == null || mark.isEmpty()) continue;

            ConfigurationSection itemCfg = items.getConfigurationSection(mark);
            if (itemCfg == null) continue;

            List<Map<?, ?>> effs = itemCfg.getMapList("effects");
            for (Map<?, ?> m : effs) {
                Object nameObj = m.get("name");
                if (nameObj == null) continue;
                PotionEffectType type = PotionEffectType.getByName(nameObj.toString().toUpperCase(Locale.ROOT));
                if (type == null) continue;
                int amp = m.get("amplifier") instanceof Number ? ((Number) m.get("amplifier")).intValue() : 0;
                int dur = m.get("duration-ticks") instanceof Number ? ((Number) m.get("duration-ticks")).intValue() : duration;
                // 上效果（覆盖式，刷新时长）
                p.addPotionEffect(new PotionEffect(type, dur, amp, true, true), true);
                active.add(type.getName().toUpperCase(Locale.ROOT));
            }
        }

        // 移除不再持有的管理效果
        if (removeAbsence) {
            for (String effectName : managedEffectNames) {
                if (active.contains(effectName)) continue;
                PotionEffectType type = PotionEffectType.getByName(effectName);
                if (type != null && p.hasPotionEffect(type)) p.removePotionEffect(type);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { scanPlayer(e.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        // 无需处理，效果随离线清除
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(PREFIX + "用法: /bagitem give <玩家> <效果类型> | /bagitem check <玩家> | /bagitem reload");
            return true;
        }
        if (args[0].equalsIgnoreCase("check")) {
            if (!sender.hasPermission("bagEffect.admin")) { sender.sendMessage(PREFIX + ChatColor.RED + "无权限"); return true; }
            if (args.length < 2) { sender.sendMessage(PREFIX + "用法: /bagitem check <玩家>"); return true; }
            Player t = getServer().getPlayerExact(args[1]);
            if (t == null) { sender.sendMessage(PREFIX + ChatColor.RED + "玩家不在线"); return true; }
            StringBuilder sb = new StringBuilder(PREFIX + ChatColor.AQUA + t.getName() + " 当前药水效果: ");
            boolean any = false;
            for (org.bukkit.potion.PotionEffect pe : t.getActivePotionEffects()) {
                sb.append(pe.getType().getName()).append("(Lv").append(pe.getAmplifier() + 1).append(", ").append(pe.getDuration()).append("t) ");
                any = true;
            }
            if (!any) sb.append(ChatColor.GRAY + "无");
            sender.sendMessage(sb.toString());
            return true;
        }
        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("bagEffect.admin")) { sender.sendMessage(PREFIX + ChatColor.RED + "无权限"); return true; }
            reloadConfig(); rebuildManagedEffects();
            sender.sendMessage(PREFIX + ChatColor.GREEN + "配置已重载，管理效果: " + managedEffectNames);
            return true;
        }
        if (args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("bagEffect.admin")) { sender.sendMessage(PREFIX + ChatColor.RED + "无权限"); return true; }
            if (args.length < 3) { sender.sendMessage(PREFIX + "用法: /bagitem give <玩家> <效果类型>"); return true; }
            Player target = getServer().getPlayerExact(args[1]);
            if (target == null) { sender.sendMessage(PREFIX + ChatColor.RED + "玩家不在线: " + args[1]); return true; }
            String type = args[2].toLowerCase(Locale.ROOT);
            ConfigurationSection itemCfg = getConfig().getConfigurationSection("items." + type);
            if (itemCfg == null) { sender.sendMessage(PREFIX + ChatColor.RED + "未知效果类型: " + type + "（可用: " + Optional.ofNullable(getConfig().getConfigurationSection("items")).map(s -> s.getKeys(false).toString()).orElse("无") + "）"); return true; }
            ItemStack item = buildItem(type, itemCfg);
            HashMap<Integer, ItemStack> left = target.getInventory().addItem(item);
            for (ItemStack l : left.values()) target.getWorld().dropItem(target.getLocation(), l);
            sender.sendMessage(PREFIX + ChatColor.GREEN + "已给 " + target.getName() + " 一个 " + type + " 护符");
            target.sendMessage(PREFIX + ChatColor.GREEN + "你获得了一个特殊护符（放在背包内生效）");
            return true;
        }
        sender.sendMessage(PREFIX + "未知子命令: " + args[0]);
        return true;
    }

    private ItemStack buildItem(String type, ConfigurationSection cfg) {
        String matName = cfg.getString("material", "EMERALD");
        org.bukkit.Material mat = org.bukkit.Material.matchMaterial(matName);
        if (mat == null) mat = org.bukkit.Material.EMERALD;
        ItemStack item = new ItemStack(mat, 1);
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', cfg.getString("display-name", "&b" + type + "护符")));
            List<String> lore = new ArrayList<>();
            for (String l : cfg.getStringList("lore")) lore.add(ChatColor.translateAlternateColorCodes('&', l));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        NBTItem nbt = new NBTItem(item);
        nbt.setString(getConfig().getString("settings.nbt-key", "xiying_effect"), type);
        return nbt.getItem();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) StringUtil.copyPartialMatches(args[0], Arrays.asList("give", "check", "reload"), out);
        else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player p : getServer().getOnlinePlayers()) StringUtil.copyPartialMatches(args[1], Collections.singletonList(p.getName()), out);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            ConfigurationSection items = getConfig().getConfigurationSection("items");
            if (items != null) StringUtil.copyPartialMatches(args[2], items.getKeys(false), out);
        }
        return out;
    }
}
