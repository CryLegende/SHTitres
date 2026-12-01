package org.Cry_Legende.sHTitres;

import org.Cry_Legende.sHTitres.command.AdminCommand;
import org.Cry_Legende.sHTitres.command.TitresCommand;
import org.Cry_Legende.sHTitres.config.Messages;
import org.Cry_Legende.sHTitres.config.Settings;
import org.Cry_Legende.sHTitres.config.TitleLoader;
import org.Cry_Legende.sHTitres.menu.MenuListener;
import org.Cry_Legende.sHTitres.menu.TitleMenu;
import org.Cry_Legende.sHTitres.papi.TitresExpansion;
import org.Cry_Legende.sHTitres.player.Selections;
import org.Cry_Legende.sHTitres.storage.Storage;
import org.Cry_Legende.sHTitres.title.TitleRegistry;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

public final class SHTitres extends JavaPlugin implements Listener {

    private Settings settings;
    private Messages messages;
    private TitleRegistry titles;
    private Storage storage;
    private Selections selections;
    private MenuListener menus;
    private final TitleMenu.Icons icons = new TitleMenu.Icons();
    private BukkitTask frameTask;
    private BukkitTask ownershipTask;
    private TitresExpansion expansion;
    /** Affichage choisi dans le menu (tous les titres / mes titres), gardé dans les données du joueur sur ce serveur. */
    private NamespacedKey filterKey;

    /** Fichiers lus d'un coup : rien n'est remplacé si l'un d'eux est invalide. */
    private record Loaded(Settings settings, Messages messages, TitleLoader.Result titles) {
    }

    @Override
    public void onEnable() {
        for (String file : List.of("config.yml", "titles.yml", "messages.yml")) {
            if (!new File(getDataFolder(), file).exists()) {
                saveResource(file, false);
            }
        }
        Loaded loaded;
        try {
            loaded = loadFiles();
        } catch (LoadException e) {
            getLogger().severe(e.file + " invalide : " + e.getMessage() + ". Plugin désactivé.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        apply(loaded);
        filterKey = new NamespacedKey(this, "affichage");

        try {
            storage = new Storage(settings.database);
        } catch (SQLException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Base de données injoignable, plugin désactivé", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        selections = new Selections(this);
        menus = new MenuListener(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(menus, this);

        TitresCommand titresCommand = new TitresCommand(this);
        PluginCommand titres = getCommand("titres");
        if (titres != null) {
            titres.setExecutor(titresCommand);
            titres.setTabCompleter(titresCommand);
        }
        AdminCommand adminCommand = new AdminCommand(this);
        PluginCommand admin = getCommand("shtitres");
        if (admin != null) {
            admin.setExecutor(adminCommand);
            admin.setTabCompleter(adminCommand);
        }

        if (hasPlaceholderApi()) {
            expansion = new TitresExpansion(this);
            expansion.register();
        } else {
            getLogger().warning("PlaceholderAPI absent : les titres ne seront affichés nulle part.");
        }
        startTasks();

        // Joueurs déjà connectés (chargement à chaud)
        for (Player player : Bukkit.getOnlinePlayers()) {
            selections.join(player);
        }

        getLogger().info(titles.size() + " titres chargés.");
    }

    @Override
    public void onDisable() {
        if (frameTask != null) {
            frameTask.cancel();
        }
        if (ownershipTask != null) {
            ownershipTask.cancel();
        }
        if (menus != null) {
            menus.closeAll();
        }
        if (expansion != null) {
            expansion.unregister();
        }
        if (storage != null) {
            storage.close();
        }
    }

    private void startTasks() {
        if (frameTask != null) {
            frameTask.cancel();
        }
        if (ownershipTask != null) {
            ownershipTask.cancel();
        }
        frameTask = Bukkit.getScheduler().runTaskTimer(this, menus::tick, settings.frameTicks, settings.frameTicks);
        long period = settings.ownershipCheckSeconds * 20L;
        ownershipTask = Bukkit.getScheduler().runTaskTimer(this, selections::refreshAll, period, period);
    }

    private static final class LoadException extends Exception {
        final String file;

        LoadException(String file, String message) {
            super(message);
            this.file = file;
        }
    }

    private Loaded loadFiles() throws LoadException {
        YamlConfiguration config = settingsFile("config.yml", "categories");
        Settings newSettings = new Settings(config, getLogger());

        YamlConfiguration messagesYaml = settingsFile("messages.yml", "menu.categories");
        Messages newMessages = new Messages(messagesYaml);

        YamlConfiguration titlesYaml = strict("titles.yml");
        long frameMillis = newSettings.frameTicks * 50L;
        TitleLoader.Result result = TitleLoader.read(titlesYaml, newSettings.categories.keySet(), frameMillis);
        if (result.registry().size() == 0) {
            throw new LoadException("titles.yml", "aucun titre valide");
        }
        return new Loaded(newSettings, newMessages, result);
    }

    private YamlConfiguration strict(String name) throws LoadException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(new File(getDataFolder(), name));
        } catch (IOException | InvalidConfigurationException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse("");
            throw new LoadException(name, message);
        }
        return yaml;
    }

    /** Fichier de réglages : options nouvelles du jar ajoutées au fichier du serveur, valeurs du jar par défaut. */
    private YamlConfiguration settingsFile(String name, String... contents) throws LoadException {
        try {
            return FichierConfig.charger(this, name, contents);
        } catch (IOException | InvalidConfigurationException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            if (message.startsWith(name + " : ")) {
                message = message.substring(name.length() + 3);
            }
            throw new LoadException(name, message.lines().findFirst().orElse(""));
        }
    }

    private void apply(Loaded loaded) {
        this.settings = loaded.settings();
        this.messages = loaded.messages();
        this.titles = loaded.titles().registry();
        icons.clear();
        for (String warning : loaded.titles().warnings()) {
            getLogger().warning(warning);
        }
    }

    /** /shtitres reload. */
    public void reload(CommandSender sender) {
        Loaded loaded;
        try {
            loaded = loadFiles();
        } catch (LoadException e) {
            messages.send(sender, "admin-reload-failed", Map.of("{file}", e.file, "{error}", e.getMessage()));
            return;
        }
        int oldFrameTicks = settings.frameTicks;
        int oldOwnership = settings.ownershipCheckSeconds;
        menus.closeAll();
        apply(loaded);
        if (oldFrameTicks != settings.frameTicks || oldOwnership != settings.ownershipCheckSeconds) {
            startTasks();
        }
        selections.refreshAll();
        messages.send(sender, "admin-reload", Map.of("{count}", Integer.toString(titles.size())));
        if (!loaded.titles().warnings().isEmpty()) {
            messages.send(sender, "admin-reload-warnings", Map.of("{count}", Integer.toString(loaded.titles().warnings().size())));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            selections.preload(event.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        selections.join(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        selections.quit(event.getPlayer().getUniqueId());
    }

    /** Joue un son de la config : clé Minecraft, ou clé;volume;hauteur (clé seule = volume et hauteur à 1). Vide ou none : rien. */
    public void playSound(Player player, String spec) {
        if (spec == null || spec.isBlank() || spec.trim().equalsIgnoreCase("none")) {
            return;
        }
        String[] parts = spec.split(";");
        float volume = 1f;
        float pitch = 1f;
        try {
            if (parts.length > 1) volume = Float.parseFloat(parts[1].trim());
            if (parts.length > 2) pitch = Float.parseFloat(parts[2].trim());
        } catch (NumberFormatException e) {
            getLogger().warning("Son illisible dans config.yml (menu.sounds) : " + spec);
            return;
        }
        player.playSound(player.getLocation(), parts[0].trim(), SoundCategory.MASTER, volume, pitch);
    }

    public void runBuyCommands(Player player) {
        runCommands(player, settings.buyCommands);
    }

    /** Commandes du bouton de retour du menu (menu.back-commands). */
    public void runBackCommands(Player player) {
        runCommands(player, settings.backCommands);
    }

    private void runCommands(Player player, List<String> lines) {
        for (String line : lines) {
            String command = line.replace("{player}", player.getName());
            if (command.startsWith("player:")) {
                player.performCommand(command.substring("player:".length()).trim());
            } else if (command.startsWith("console:")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.substring("console:".length()).trim());
            }
        }
    }

    /** Affichage du menu choisi par le joueur ; menu.filter-default s'il n'a jamais touché au bouton. */
    public Settings.Filter filter(Player player) {
        Settings.Filter stored = Settings.Filter.parse(player.getPersistentDataContainer().get(filterKey, PersistentDataType.STRING));
        return stored == null ? settings.filterDefault : stored;
    }

    public void setFilter(Player player, Settings.Filter filter) {
        player.getPersistentDataContainer().set(filterKey, PersistentDataType.STRING, filter.name().toLowerCase(Locale.ROOT));
    }

    public boolean hasPlaceholderApi() {
        return Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public TitleRegistry titles() {
        return titles;
    }

    public Storage storage() {
        return storage;
    }

    public Selections selections() {
        return selections;
    }

    public TitleMenu.Icons icons() {
        return icons;
    }
}
