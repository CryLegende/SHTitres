package org.Cry_Legende.sHTitres.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/** config.yml. */
public final class Settings {

    public enum Unowned {
        /** Le titre, avec « Cliquez pour acheter ». */
        BUY,
        /** Une barrière « Titre non obtenu ». */
        LOCKED,
        /** Le titre et sa façon de l'obtenir, marqué « Non obtenu » ; le clic ne fait rien. */
        SHOW
    }

    public record Category(String id, Unowned unowned, boolean accentGlint) {
    }

    /** Ce que montre le menu : tous les titres, ou seulement ceux du joueur (bouton d'affichage). */
    public enum Filter {
        ALL,
        OWNED;

        /** all / owned (tous / obtenus acceptés), null si inconnu. */
        public static Filter parse(String text) {
            if (text == null) {
                return null;
            }
            return switch (text.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "all", "tous" -> ALL;
                case "owned", "obtenus" -> OWNED;
                default -> null;
            };
        }
    }

    public record Database(String host, int port, String name, String username, String password, int poolSize) {
    }

    public final Database database;
    public final String adaptiveColorPlaceholder;
    public final int frameTicks;
    public final int ownershipCheckSeconds;
    /** Catégories dans l'ordre du fichier. */
    public final Map<String, Category> categories;
    public final List<String> buyCommands;

    public final int rows;
    public final List<Integer> titleSlots;
    /** Cases des icônes du choix du groupe ; vide : centrées sur la ligne du milieu. */
    public final List<Integer> groupSlots;
    public final Material borderMaterial;
    public final List<Integer> borderSlots;
    public final Material accentMaterial;
    public final List<Integer> accentSlots;
    public final int previousSlot;
    public final int removeSlot;
    public final int nextSlot;
    public final int switchSlot;
    /** Case de la fiole « bonus d'exp de network » ; -1 : pas de fiole. */
    public final int bonusSlot;
    public final Material bonusMaterial;
    /** Case du bouton de retour ; -1 : pas de bouton. */
    public final int backSlot;
    public final Material backMaterial;
    public final List<String> backCommands;
    public final Material switchMaterial;
    /** Case du bouton d'affichage (tous les titres / mes titres) ; -1 : pas de bouton. */
    public final int filterSlot;
    public final Material filterMaterial;
    /** Affichage d'un joueur qui n'a encore jamais touché au bouton. */
    public final Filter filterDefault;
    /** Case et matériau de l'objet « aucun titre » quand l'affichage « mes titres » est vide. */
    public final int emptySlot;
    public final Material emptyMaterial;
    public final Material pageMaterial;
    /** Objet d'un titre non possédé d'une catégorie « locked ». */
    public final Material lockedMaterial;
    /** Icône du groupe des titres sans groupe connu. */
    public final Material groupOtherMaterial;
    public final String soundOpen;
    public final String soundSelect;
    public final String soundRemove;
    public final String soundPage;
    public final String soundFilter;

    public Settings(YamlConfiguration yaml, Logger logger) {
        ConfigurationSection db = yaml.getConfigurationSection("database");
        if (db == null) {
            db = yaml.createSection("database");
        }
        this.database = new Database(db.getString("host", "127.0.0.1"), db.getInt("port", 3306),
                db.getString("database", "Cosmetiques"), db.getString("username", "root"),
                db.getString("password", ""), Math.max(1, db.getInt("pool-size", 4)));
        this.adaptiveColorPlaceholder = yaml.getString("adaptive-color-placeholder", "");
        this.frameTicks = Math.max(1, yaml.getInt("animation.frame-ticks", 2));
        this.ownershipCheckSeconds = Math.max(5, yaml.getInt("ownership-check-seconds", 60));

        Map<String, Category> map = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("categories");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                String unowned = section.getString(id + ".unowned", "buy");
                Unowned mode = switch (unowned.toLowerCase(java.util.Locale.ROOT)) {
                    case "locked" -> Unowned.LOCKED;
                    case "show" -> Unowned.SHOW;
                    case "buy" -> Unowned.BUY;
                    default -> {
                        logger.warning("config.yml : categories." + id + ".unowned « " + unowned + " » inconnu (buy, locked, show), buy retenu");
                        yield Unowned.BUY;
                    }
                };
                map.put(id, new Category(id, mode, section.getBoolean(id + ".accent-glint", false)));
            }
        }
        if (map.isEmpty()) {
            map.put("titres", new Category("titres", Unowned.BUY, false));
        }
        this.categories = map;
        this.buyCommands = yaml.getStringList("buy-commands");

        this.rows = Math.clamp(yaml.getInt("menu.rows", 5), 1, 6);
        this.titleSlots = slots(yaml.getIntegerList("menu.title-slots"));
        this.groupSlots = slots(yaml.getIntegerList("menu.group-slots"));
        this.borderMaterial = material(yaml.getString("menu.border.material"), Material.BLACK_STAINED_GLASS_PANE, logger);
        this.borderSlots = slots(yaml.getIntegerList("menu.border.slots"));
        this.accentMaterial = material(yaml.getString("menu.accent.material"), Material.PURPLE_STAINED_GLASS_PANE, logger);
        this.accentSlots = slots(yaml.getIntegerList("menu.accent.slots"));
        this.previousSlot = yaml.getInt("menu.buttons.previous", 39);
        this.removeSlot = yaml.getInt("menu.buttons.remove", 40);
        this.nextSlot = yaml.getInt("menu.buttons.next", 41);
        this.switchSlot = yaml.getInt("menu.buttons.switch", 44);
        this.bonusSlot = yaml.getInt("menu.buttons.bonus", -1);
        this.bonusMaterial = material(yaml.getString("menu.bonus-material"), Material.EXPERIENCE_BOTTLE, logger);
        this.backSlot = yaml.getInt("menu.buttons.back", -1);
        this.backMaterial = material(yaml.getString("menu.back-material"), Material.PAPER, logger);
        this.backCommands = yaml.getStringList("menu.back-commands");
        this.switchMaterial = material(yaml.getString("menu.switch-material"), Material.END_CRYSTAL, logger);
        this.filterSlot = yaml.getInt("menu.buttons.filter", -1);
        this.filterMaterial = material(yaml.getString("menu.filter-material"), Material.HOPPER, logger);
        String filter = yaml.getString("menu.filter-default", "all");
        Filter parsed = Filter.parse(filter);
        if (parsed == null) {
            logger.warning("config.yml : menu.filter-default « " + filter + " » inconnu (all, owned), all retenu");
            parsed = Filter.ALL;
        }
        this.filterDefault = parsed;
        this.emptySlot = yaml.getInt("menu.empty-slot", 22);
        this.emptyMaterial = material(yaml.getString("menu.empty-material"), Material.GRAY_DYE, logger);
        this.pageMaterial = material(yaml.getString("menu.page-material"), Material.ARROW, logger);
        this.lockedMaterial = material(yaml.getString("menu.locked-material"), Material.BARRIER, logger);
        this.groupOtherMaterial = material(yaml.getString("menu.group-other-material"), Material.NAME_TAG, logger);
        this.soundOpen = yaml.getString("menu.sounds.open", "");
        this.soundSelect = yaml.getString("menu.sounds.select", "");
        this.soundRemove = yaml.getString("menu.sounds.remove", "");
        this.soundPage = yaml.getString("menu.sounds.page", "");
        this.soundFilter = yaml.getString("menu.sounds.filter", "");
    }

    public int size() {
        return rows * 9;
    }

    private List<Integer> slots(List<Integer> raw) {
        List<Integer> out = new ArrayList<>();
        for (Integer slot : raw) {
            if (slot != null && slot >= 0 && slot < rows * 9 && !out.contains(slot)) {
                out.add(slot);
            }
        }
        return out;
    }

    private static Material material(String name, Material fallback, Logger logger) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem()) {
            logger.warning("config.yml : matériau « " + name + " » inconnu, " + fallback.name() + " retenu");
            return fallback;
        }
        return material;
    }
}
