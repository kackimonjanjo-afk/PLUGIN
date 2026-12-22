package de.shop;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Main extends JavaPlugin implements Listener {

    record Offer(ItemStack item, int price) {}

    /** Eigene GUI. kind bestimmt das Verhalten, slots ordnet Klicks ihren Daten zu. */
    static class Gui implements InventoryHolder {
        final String kind;
        final Map<Integer, Object> slots = new HashMap<>();
        Inventory inv;
        String cat;
        Offer offer;
        int amount = 1;
        Gui(String kind, int size, String title) {
            this.kind = kind;
            this.inv = Bukkit.createInventory(this, size, title);
        }
        @Override public Inventory getInventory() { return inv; }
    }

    static final long COMBAT_MS = 20_000L;
    final Map<UUID, Long> combat = new HashMap<>();
    final Map<UUID, Scoreboard> boards = new HashMap<>();
    final Map<String, List<Offer>> shop = new LinkedHashMap<>();
    final Map<Material, Integer> sellPrices = new HashMap<>();
    File file;
    YamlConfiguration data;

    @Override
    public void onEnable() {
        file = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(file);
        buildCatalog();
        buildSellPrices();
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) updateBoard(p);
        }, 20L, 20L);
    }

    @Override
    public void onDisable() { save(); }

    void save() {
        try { data.save(file); }
        catch (IOException e) { getLogger().severe("Speichern fehlgeschlagen: " + e.getMessage()); }
    }

    // ---------- Katalog & Preise ----------
    static Offer o(Material m, int price) { return new Offer(new ItemStack(m), price); }

    static Offer e(Material m, int price, Object... pairs) {
        ItemStack it = new ItemStack(m);
        for (int i = 0; i < pairs.length; i += 2)
            it.addUnsafeEnchantment((Enchantment) pairs[i], (Integer) pairs[i + 1]);
        return new Offer(it, price);
    }

    void buildCatalog() {
        shop.put("Blöcke", List.of(
                o(Material.STONE, 2), o(Material.COBBLESTONE, 1), o(Material.DIRT, 1), o(Material.SAND, 2),
                o(Material.OAK_PLANKS, 3), o(Material.SPRUCE_PLANKS, 3), o(Material.STONE_BRICKS, 3),
                o(Material.BRICKS, 3), o(Material.GLASS, 3), o(Material.WHITE_WOOL, 4),
                o(Material.WHITE_CONCRETE, 4), o(Material.WHITE_TERRACOTTA, 4), o(Material.DEEPSLATE, 3),
                o(Material.TUFF, 3), o(Material.SANDSTONE, 3), o(Material.GRANITE, 3),
                o(Material.DIORITE, 3), o(Material.ANDESITE, 3)));
        shop.put("Nether", List.of(
                o(Material.NETHERRACK, 2), o(Material.SOUL_SAND, 5), o(Material.SOUL_SOIL, 5),
                o(Material.MAGMA_BLOCK, 8), o(Material.GLOWSTONE, 12), o(Material.QUARTZ_BLOCK, 5),
                o(Material.NETHER_BRICKS, 5), o(Material.BLACKSTONE, 5), o(Material.BASALT, 5),
                o(Material.NETHER_WART, 6), o(Material.BLAZE_ROD, 30), o(Material.GHAST_TEAR, 100),
                o(Material.CRYING_OBSIDIAN, 40), o(Material.ANCIENT_DEBRIS, 1500),
                o(Material.NETHERITE_INGOT, 6000)));
        shop.put("End", List.of(
                o(Material.END_STONE, 5), o(Material.END_STONE_BRICKS, 8), o(Material.PURPUR_BLOCK, 10),
                o(Material.END_ROD, 10), o(Material.CHORUS_FRUIT, 12), o(Material.SHULKER_SHELL, 300),
                o(Material.SHULKER_BOX, 1800), o(Material.ENDER_CHEST, 500), o(Material.DRAGON_BREATH, 90)));

        Object[] prot = {Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1};
        Object[] sharp = {Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1};
        Object[] eff = {Enchantment.EFFICIENCY, 5, Enchantment.UNBREAKING, 3, Enchantment.MENDING, 1};
        shop.put("PvP", List.of(
                o(Material.TOTEM_OF_UNDYING, 500), o(Material.OBSIDIAN, 10), o(Material.GOLDEN_APPLE, 50),
                o(Material.ENDER_PEARL, 20), o(Material.EXPERIENCE_BOTTLE, 30), o(Material.RESPAWN_ANCHOR, 100),
                o(Material.GLOWSTONE, 12), o(Material.ENDER_CHEST, 500),
                e(Material.NETHERITE_HELMET, 12000, prot),
                e(Material.NETHERITE_CHESTPLATE, 18000, prot),
                e(Material.NETHERITE_LEGGINGS, 16000, prot),
                e(Material.NETHERITE_BOOTS, 11000, prot),
                e(Material.NETHERITE_SWORD, 15000, sharp),
                e(Material.NETHERITE_PICKAXE, 14000, eff)));
    }

    void buildSellPrices() {
        Object[][] p = {
                {Material.STONE, 1}, {Material.COBBLESTONE, 1}, {Material.DIRT, 1}, {Material.OAK_LOG, 4},
                {Material.COAL, 5}, {Material.IRON_INGOT, 20}, {Material.GOLD_INGOT, 30}, {Material.DIAMOND, 100},
                {Material.EMERALD, 80}, {Material.NETHERITE_INGOT, 1000}, {Material.NETHERITE_SCRAP, 220},
                {Material.ANCIENT_DEBRIS, 200}, {Material.REDSTONE, 4}, {Material.LAPIS_LAZULI, 5},
                {Material.COPPER_INGOT, 6}, {Material.NETHERRACK, 2}, {Material.END_STONE, 5},
                {Material.PURPUR_BLOCK, 10}, {Material.OBSIDIAN, 4}, {Material.ENDER_PEARL, 8},
                {Material.BLAZE_ROD, 12}, {Material.GHAST_TEAR, 40}, {Material.SHULKER_SHELL, 300},
                {Material.WHEAT, 3}, {Material.SUGAR_CANE, 3}, {Material.BONE, 4}, {Material.STRING, 3},
                {Material.GUNPOWDER, 8}};
        for (Object[] row : p) sellPrices.put((Material) row[0], (Integer) row[1]);
    }

    // ---------- Daten ----------
    int money(UUID u) { return data.getInt("money." + u, 0); }

    void addMoney(UUID u, int delta) { data.set("money." + u, Math.max(0, money(u) + delta)); }

    int stat(UUID u, String k) { return data.getInt("stats." + u + "." + k, 0); }

    void addStat(UUID u, String k, int d) { data.set("stats." + u + "." + k, stat(u, k) + d); }

    int nextId() {
        int id = data.getInt("nextId", 1);
        data.set("nextId", id + 1);
        return id;
    }

    List<String> ids(String section) {
        ConfigurationSection s = data.getConfigurationSection(section);
        return s == null ? List.of() : new ArrayList<>(s.getKeys(false));
    }

    static int parse(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException ex) { return -1; }
    }

    // ---------- Item-Helfer ----------
    ItemStack named(ItemStack it, String name, String... lore) {
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(name);
        if (lore.length > 0) m.setLore(Arrays.asList(lore));
        it.setItemMeta(m);
        return it;
    }

    ItemStack withLore(ItemStack base, String... lines) {
        ItemStack it = base.clone();
        ItemMeta m = it.getItemMeta();
        List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
        lore.addAll(Arrays.asList(lines));
        m.setLore(lore);
        it.setItemMeta(m);
        return it;
    }

    void give(Player p, ItemStack it) {
        for (ItemStack rest : p.getInventory().addItem(it).values())
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }

    boolean fits(Player p, ItemStack item) {
        int space = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s == null) space += item.getMaxStackSize();
            else if (s.isSimilar(item)) space += s.getMaxStackSize() - s.getAmount();
        }
        return space >= item.getAmount();
    }

    void removeItems(Player p, ItemStack like, int n) {
        ItemStack[] inv = p.getInventory().getStorageContents();
        for (int i = 0; i < inv.length && n > 0; i++) {
            ItemStack s = inv[i];
            if (s == null || !s.isSimilar(like)) continue;
            int take = Math.min(n, s.getAmount());
            n -= take;
            if (take == s.getAmount()) inv[i] = null;
            else s.setAmount(s.getAmount() - take);
        }
        p.getInventory().setStorageContents(inv);
    }

    /** Items für Spieler: online direkt, offline als Anspruch gespeichert. */
    void giveOrClaim(UUID u, ItemStack it) {
        Player p = Bukkit.getPlayer(u);
        if (p != null) { give(p, it); return; }
        List<Object> list = new ArrayList<>();
        List<?> raw = data.getList("claims." + u);
        if (raw != null) list.addAll(raw);
        list.add(it);
        data.set("claims." + u, list);
    }

    // ---------- Befehle ----------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) return true;
        switch (cmd.getName()) {
            case "shop" -> openShop(p);
            case "sell" -> p.openInventory(new Gui("SELL", 54, "Verkaufen").getInventory());
            case "ah" -> {
                if (a.length == 2 && a[0].equalsIgnoreCase("sell")) listAH(p, parse(a[1]));
                else openAH(p);
            }
            case "order" -> {
                if (a.length == 3 && a[0].equalsIgnoreCase("new")) newOrder(p, parse(a[1]), parse(a[2]));
                else openOrders(p);
            }
            case "money" -> p.sendMessage("§7Geld: §a" + money(p.getUniqueId()) + "$");
        }
        return true;
    }

    // ---------- Shop ----------
    void openShop(Player p) {
        Gui g = new Gui("SHOP", 27, "Shop");
        String[] cats = {"Blöcke", "Nether", "End", "PvP"};
        Material[] icons = {Material.BRICKS, Material.NETHERRACK, Material.END_STONE, Material.TOTEM_OF_UNDYING};
        for (int i = 0; i < cats.length; i++) {
            int slot = 10 + i * 2;
            g.inv.setItem(slot, named(new ItemStack(icons[i]), "§e" + cats[i]));
            g.slots.put(slot, cats[i]);
        }
        p.openInventory(g.inv);
    }

    void openCategory(Player p, String cat) {
        Gui g = new Gui("CAT", 54, "Shop - " + cat);
        g.cat = cat;
        int slot = 0;
        for (Offer of : shop.get(cat)) {
            if (slot >= 45) break;
            g.inv.setItem(slot, withLore(of.item(), "§7Preis: §a" + of.price() + "$ §7pro Stück", "§eKlick zum Auswählen"));
            g.slots.put(slot, of);
            slot++;
        }
        g.inv.setItem(49, named(new ItemStack(Material.BARRIER), "§cZurück"));
        g.slots.put(49, "BACK");
        p.openInventory(g.inv);
    }

    void openAmount(Player p, String cat, Offer of, int amount) {
        Gui g = new Gui("AMOUNT", 27, "Menge wählen");
        g.cat = cat;
        g.offer = of;
        int max = of.item().getMaxStackSize() == 1 ? 1 : 576;
        g.amount = Math.max(1, Math.min(max, amount));
        g.inv.setItem(9, named(new ItemStack(Material.RED_DYE), "§c-64"));
        g.inv.setItem(10, named(new ItemStack(Material.RED_DYE), "§c-10"));
        g.inv.setItem(11, named(new ItemStack(Material.RED_DYE), "§c-1"));
        ItemStack display = withLore(of.item(), "§7Menge: §f" + g.amount,
                "§7Gesamt: §a" + ((long) g.amount * of.price()) + "$");
        display.setAmount(Math.min(g.amount, 64));
        g.inv.setItem(13, display);
        g.inv.setItem(15, named(new ItemStack(Material.LIME_DYE), "§a+1"));
        g.inv.setItem(16, named(new ItemStack(Material.LIME_DYE), "§a+10"));
        g.inv.setItem(17, named(new ItemStack(Material.LIME_DYE), "§a+64"));
        g.inv.setItem(21, named(new ItemStack(Material.RED_STAINED_GLASS_PANE), "§cAbbrechen"));
        g.inv.setItem(23, named(new ItemStack(Material.LIME_STAINED_GLASS_PANE), "§aKaufen"));
        g.offer = of;
        p.openInventory(g.inv);
    }

    void buy(Player p, Offer of, int amount) {
        int total = amount * of.price();
        if (money(p.getUniqueId()) < total) { p.sendMessage("§cNicht genug Geld (" + total + "$)."); return; }
        ItemStack give = of.item().clone();
        give.setAmount(amount);
        if (!fits(p, give)) { p.sendMessage("§cNicht genug Platz im Inventar."); return; }
        addMoney(p.getUniqueId(), -total);
        p.getInventory().addItem(give);
        save();
        p.sendMessage("§aGekauft: " + amount + " Stück für " + total + "$.");
    }

    // ---------- /sell ----------
    @EventHandler
    public void onSellClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui g) || !g.kind.equals("SELL")) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        long total = 0;
        for (ItemStack item : e.getInventory().getContents()) {
            if (item == null) continue;
            Integer price = sellPrices.get(item.getType());
            if (price != null && item.getEnchantments().isEmpty()) total += (long) price * item.getAmount();
            else give(p, item);
        }
        if (total > 0) {
            addMoney(p.getUniqueId(), (int) Math.min(Integer.MAX_VALUE, total));
            addStat(p.getUniqueId(), "sold", (int) Math.min(Integer.MAX_VALUE, total));
            save();
            p.sendMessage("§aVerkauft für " + total + "$.");
        }
    }

    // ---------- /ah ----------
    void listAH(Player p, int price) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (price < 1 || hand.getType().isAir()) {
            p.sendMessage("§cNimm ein Item in die Hand: /ah sell <preis>");
            return;
        }
        String path = "ah." + nextId();
        data.set(path + ".item", hand.clone());
        data.set(path + ".price", price);
        data.set(path + ".seller", p.getUniqueId().toString());
        data.set(path + ".name", p.getName());
        p.getInventory().setItemInMainHand(null);
        save();
        p.sendMessage("§aEingestellt für " + price + "$.");
    }

    void openAH(Player p) {
        Gui g = new Gui("AH", 54, "Auktionshaus");
        int slot = 0;
        for (String id : ids("ah")) {
            if (slot >= 45) break;
            String path = "ah." + id;
            ItemStack item = (ItemStack) data.get(path + ".item");
            if (item == null) continue;
            g.inv.setItem(slot, withLore(item, "§7Preis: §a" + data.getInt(path + ".price") + "$",
                    "§7Verkäufer: §f" + data.getString(path + ".name", "?"), "§eKlick zum Kaufen"));
            g.slots.put(slot, id);
            slot++;
        }
        p.openInventory(g.inv);
    }

    void buyAH(Player p, String id) {
        String path = "ah." + id;
        if (!data.contains(path)) { p.sendMessage("§cSchon verkauft."); return; }
        UUID me = p.getUniqueId();
        ItemStack item = (ItemStack) data.get(path + ".item");
        int price = data.getInt(path + ".price");
        String sellerId = data.getString(path + ".seller", "");
        if (!fits(p, item)) { p.sendMessage("§cNicht genug Platz im Inventar."); return; }
        if (sellerId.equals(me.toString())) {
            p.getInventory().addItem(item);
            data.set(path, null);
            p.sendMessage("§eAngebot zurückgenommen.");
        } else {
            if (money(me) < price) { p.sendMessage("§cNicht genug Geld."); return; }
            addMoney(me, -price);
            addMoney(UUID.fromString(sellerId), price);
            p.getInventory().addItem(item);
            data.set(path, null);
            p.sendMessage("§aGekauft für " + price + "$.");
        }
        save();
    }

    // ---------- /order ----------
    void newOrder(Player p, int amount, int price) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (amount < 1 || price < 1 || hand.getType().isAir()) {
            p.sendMessage("§cItem in die Hand, dann: /order new <menge> <preis pro Stück>");
            return;
        }
        long total = (long) amount * price;
        if (money(p.getUniqueId()) < total) { p.sendMessage("§cDu brauchst " + total + "$."); return; }
        addMoney(p.getUniqueId(), -(int) total);
        String path = "orders." + nextId();
        data.set(path + ".material", hand.getType().name());
        data.set(path + ".amount", amount);
        data.set(path + ".price", price);
        data.set(path + ".buyer", p.getUniqueId().toString());
        data.set(path + ".name", p.getName());
        save();
        p.sendMessage("§aOrder erstellt (" + total + "$ reserviert).");
    }

    void openOrders(Player p) {
        Gui g = new Gui("ORDER", 54, "Orders");
        int slot = 0;
        for (String id : ids("orders")) {
            if (slot >= 45) break;
            String path = "orders." + id;
            Material mat = Material.matchMaterial(data.getString(path + ".material", ""));
            if (mat == null) continue;
            boolean own = data.getString(path + ".buyer", "").equals(p.getUniqueId().toString());
            g.inv.setItem(slot, withLore(new ItemStack(mat),
                    "§7Gesucht: §f" + data.getInt(path + ".amount") + " Stück",
                    "§7Preis pro Stück: §a" + data.getInt(path + ".price") + "$",
                    "§7Von: §f" + data.getString(path + ".name", "?"),
                    own ? "§cKlick: Order abbrechen" : "§eKlick: liefern"));
            g.slots.put(slot, id);
            slot++;
        }
        p.openInventory(g.inv);
    }

    void orderClick(Player p, String id) {
        String path = "orders." + id;
        if (!data.contains(path)) { p.sendMessage("§cOrder ist schon weg."); return; }
        UUID me = p.getUniqueId();
        Material mat = Material.matchMaterial(data.getString(path + ".material", ""));
        int amount = data.getInt(path + ".amount");
        int price = data.getInt(path + ".price");
        if (mat == null) return;

        if (data.getString(path + ".buyer", "").equals(me.toString())) {
            addMoney(me, amount * price);
            data.set(path, null);
            save();
            p.sendMessage("§eOrder abgebrochen, Geld zurück.");
            openOrders(p);
            return;
        }

        ItemStack plain = new ItemStack(mat);
        int have = 0;
        for (ItemStack s : p.getInventory().getStorageContents())
            if (s != null && s.isSimilar(plain)) have += s.getAmount();
        int n = Math.min(have, amount);
        if (n <= 0) { p.sendMessage("§cDu hast kein " + mat.name() + " im Inventar."); return; }

        removeItems(p, plain, n);
        addMoney(me, n * price);
        giveOrClaim(UUID.fromString(data.getString(path + ".buyer")), new ItemStack(mat, n));
        if (n >= amount) data.set(path, null);
        else data.set(path + ".amount", amount - n);
        save();
        p.sendMessage("§a" + n + " geliefert für " + (n * price) + "$.");
        openOrders(p);
    }

    // ---------- Klicks ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Gui g) || g.kind.equals("SELL")) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int s = e.getRawSlot();
        switch (g.kind) {
            case "SHOP" -> {
                if (g.slots.get(s) instanceof String cat) openCategory(p, cat);
            }
            case "CAT" -> {
                if (g.slots.get(s) instanceof Offer of) openAmount(p, g.cat, of, 1);
                else if (g.slots.get(s) instanceof String) openShop(p);
            }
            case "AMOUNT" -> {
                int d = switch (s) {
                    case 9 -> -64;
                    case 10 -> -10;
                    case 11 -> -1;
                    case 15 -> 1;
                    case 16 -> 10;
                    case 17 -> 64;
                    default -> 0;
                };
                if (d != 0) openAmount(p, g.cat, g.offer, g.amount + d);
                else if (s == 21) openCategory(p, g.cat);
                else if (s == 23) { buy(p, g.offer, g.amount); openCategory(p, g.cat); }
            }
            case "AH" -> {
                if (g.slots.get(s) instanceof String id) { buyAH(p, id); openAH(p); }
            }
            case "ORDER" -> {
                if (g.slots.get(s) instanceof String id) orderClick(p, id);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui g && !g.kind.equals("SELL"))
            e.setCancelled(true);
    }

    // ---------- Scoreboard ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        List<?> raw = data.getList("claims." + p.getUniqueId());
        if (raw != null) {
            for (Object o : raw) if (o instanceof ItemStack it) give(p, it);
            data.set("claims." + p.getUniqueId(), null);
            save();
        }
        updateBoard(p);
    }

    @EventHandler
    public void onLeave(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }

    void updateBoard(Player p) {
        UUID u = p.getUniqueId();
        Scoreboard board = boards.computeIfAbsent(u, k -> Bukkit.getScoreboardManager().getNewScoreboard());
        Objective obj = board.getObjective("shop");
        if (obj == null) {
            obj = board.registerNewObjective("shop", Criteria.DUMMY, "§6§lSERVER");
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        }
        p.setScoreboard(board);

        int ah = 0;
        for (String id : ids("ah"))
            if (data.getString("ah." + id + ".seller", "").equals(u.toString())) ah++;
        int orders = 0;
        for (String id : ids("orders"))
            if (data.getString("orders." + id + ".buyer", "").equals(u.toString())) orders++;

        long left = 0;
        Long until = combat.get(u);
        if (until != null) {
            left = (until - System.currentTimeMillis() + 999) / 1000;
            if (left <= 0) { combat.remove(u); left = 0; }
        }

        String[] lines = {
                " ",
                "§7Geld: §a" + money(u) + "$",
                "§7/sell verdient: §a" + stat(u, "sold") + "$",
                "§7AH-Angebote: §b" + ah,
                "§7Orders: §e" + orders,
                "  ",
                "§7Kills: §a" + stat(u, "kills"),
                "§7Tode: §c" + stat(u, "deaths"),
                left > 0 ? "§cCombat: " + left + "s" : "§aKein Kampf"
        };
        for (int i = 0; i < lines.length; i++) setLine(board, obj, lines.length - i, lines[i]);
    }

    void setLine(Scoreboard board, Objective obj, int score, String text) {
        String entry = ChatColor.values()[score].toString();
        Team t = board.getTeam("l" + score);
        if (t == null) {
            t = board.registerNewTeam("l" + score);
            t.addEntry(entry);
        }
        t.setPrefix(text);
        obj.getScore(entry).setScore(score);
    }

    // ---------- Combat ----------
    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player d) attacker = d;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sh) attacker = sh;
        if (attacker == null || attacker.equals(victim)) return;
        long until = System.currentTimeMillis() + COMBAT_MS;
        combat.put(victim.getUniqueId(), until);
        combat.put(attacker.getUniqueId(), until);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        combat.remove(v.getUniqueId());
        addStat(v.getUniqueId(), "deaths", 1);
        if (v.getKiller() != null) addStat(v.getKiller().getUniqueId(), "kills", 1);
        save();
    }

    @EventHandler
    public void onCombatQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Long until = combat.remove(p.getUniqueId());
        if (until == null || until < System.currentTimeMillis()) return;
        Location loc = p.getLocation();
        for (ItemStack it : p.getInventory().getContents())
            if (it != null) loc.getWorld().dropItemNaturally(loc, it);
        p.getInventory().clear();
        p.setHealth(0);
        Bukkit.broadcastMessage("§c" + p.getName() + " hat sich im Kampf ausgeloggt!");
    }
}
