package org.Cry_Legende.sHTitres.menu;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import me.clip.placeholderapi.PlaceholderAPI;
import org.Cry_Legende.sHTitres.SHTitres;
import org.Cry_Legende.sHTitres.config.Messages;
import org.Cry_Legende.sHTitres.config.Settings;
import org.Cry_Legende.sHTitres.player.Selections;
import org.Cry_Legende.sHTitres.render.Colors;
import org.Cry_Legende.sHTitres.render.Rendering;
import org.Cry_Legende.sHTitres.title.Title;
import org.Cry_Legende.sHTitres.title.TitleGroup;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Menu des titres d'un joueur : une catégorie, une page. Les titres animés le sont aussi dans le menu.
 */
public final class TitleMenu implements InventoryHolder {

    /** Groupe des titres d'une catégorie rangée par groupes qui n'ont pas de groupe connu. */
    private static final String OTHERS = "";

    private final SHTitres plugin;
    private final Player viewer;
    private final List<String> categoryOrder;
    private String category;
    /**
     * Catégorie rangée par groupes (groups de titles.yml) : groupe ouvert, null pour le choix du groupe. Sans groupes
     * dans la catégorie : toujours null.
     */
    private String group;
    private int page;
    private int pages = 1;
    /** Icône de groupe de chaque case du choix du groupe. */
    private final Map<Integer, String> groupSlots = new HashMap<>();
    /** Ce que montre un titre non possédé de la catégorie affichée. */
    private Settings.Unowned unowned = Settings.Unowned.BUY;
    /** Affichage choisi par le joueur : tous les titres, ou seulement les siens. */
    private Settings.Filter filter = Settings.Filter.ALL;
    /** L'objet « aucun titre » est affiché (affichage « mes titres » vide). */
    private boolean emptyShown;
    private Inventory inventory;
    /** Titre affiché dans chaque case (possédé ou en vente ; pas les barrières). */
    private final Map<Integer, Title> slots = new HashMap<>();
    private final Map<Integer, Boolean> ownedSlots = new HashMap<>();
    /** Ligne d'aperçu, placeholders du joueur déjà résolus ({titre} reste à remplacer). */
    private String preview;
    private int adaptiveColor = -1;

    private TitleMenu(SHTitres plugin, Player viewer, String category, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.categoryOrder = new ArrayList<>(plugin.settings().categories.keySet());
        this.category = categoryOrder.contains(category) ? category : categoryOrder.getFirst();
        this.page = Math.max(0, page);
    }

    public static void open(SHTitres plugin, Player player, String category, int page) {
        open(plugin, player, category, null, page);
    }

    /** @param group groupe à ouvrir dans une catégorie rangée par groupes, null pour le choix du groupe */
    public static void open(SHTitres plugin, Player player, String category, String group, int page) {
        TitleMenu menu = new TitleMenu(plugin, player, category, page);
        menu.group = group;
        menu.build();
        player.openInventory(menu.inventory);
        plugin.playSound(player, plugin.settings().soundOpen);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public Player viewer() {
        return viewer;
    }

    private Messages messages() {
        return plugin.messages();
    }

    private Settings settings() {
        return plugin.settings();
    }

    private void build() {
        String template = messages().raw("menu.preview");
        preview = plugin.hasPlaceholderApi() ? PlaceholderAPI.setPlaceholders(viewer, template) : template;
        String placeholder = settings().adaptiveColorPlaceholder;
        if (!placeholder.isEmpty() && plugin.hasPlaceholderApi()) {
            adaptiveColor = Colors.lastColor(PlaceholderAPI.setPlaceholders(viewer, placeholder));
        }

        List<Title> visible = new ArrayList<>();
        for (Title title : plugin.titles().inCategory(category)) {
            if (!title.hidden() || viewer.hasPermission(title.permission())) {
                visible.add(title);
            }
        }
        Settings.Category current = settings().categories.get(category);
        unowned = current == null ? Settings.Unowned.BUY : current.unowned();
        filter = plugin.filter(viewer);
        boolean ownedOnly = filter == Settings.Filter.OWNED;
        ItemStack border = pane(settings().borderMaterial, false);
        ItemStack accent = pane(settings().accentMaterial, current != null && current.accentGlint());
        slots.clear();
        ownedSlots.clear();
        groupSlots.clear();
        emptyShown = false;

        List<Group> groups = groups(visible);
        if (ownedOnly && !groups.isEmpty()) {
            // « Mes titres » : seulement les groupes où le joueur a au moins un titre
            groups.removeIf(g -> owned(g.titles()).isEmpty());
        }
        if (groups.isEmpty()) {
            group = null;
        } else if (group != null) {
            Group shown = groups.stream().filter(g -> g.id().equals(group)).findFirst().orElse(null);
            if (shown == null) {
                group = null;
            } else {
                visible = shown.titles();
            }
        }
        if (!groups.isEmpty() && group == null) {
            buildChoice(groups, border, accent);
            return;
        }
        if (ownedOnly) {
            // Titres du joueur seulement, les uns à la suite des autres
            visible = owned(visible);
        }

        int perPage = Math.max(1, settings().titleSlots.size());
        pages = Math.max(1, (visible.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        String menuTitle;
        Map<String, String> placeholders = Map.of("{page}", Integer.toString(page + 1), "{pages}", Integer.toString(pages));
        if (group == null) {
            String key = pages > 1 ? "menu.title-pages" : "menu.title";
            menuTitle = Messages.apply(Messages.apply(messages().raw(key), Map.of("{categorie}", categoryName(category))), placeholders);
        } else {
            String key = pages > 1 ? "menu.title-group-pages" : "menu.title-group";
            String fallback = pages > 1 ? "&8&lTitres &8| {groupe} ({page}/{pages})" : "&8&lTitres &8| {groupe}";
            String raw = messages().raw(key);
            menuTitle = Messages.apply(Messages.apply(raw.isBlank() ? fallback : raw, Map.of("{groupe}", groupTitle())), placeholders);
        }
        inventory = Bukkit.createInventory(this, settings().size(), Messages.component(menuTitle));
        for (int slot : settings().borderSlots) {
            inventory.setItem(slot, border);
        }
        for (int slot : settings().accentSlots) {
            inventory.setItem(slot, accent);
        }
        List<Integer> titleSlots = settings().titleSlots;
        for (int i = 0; i < titleSlots.size(); i++) {
            int index = page * perPage + i;
            if (index < visible.size()) {
                placeTitle(titleSlots.get(i), visible.get(index));
            }
        }
        if (page > 0) {
            inventory.setItem(settings().previousSlot, pageItem("menu.previous", page));
        }
        if (page < pages - 1) {
            inventory.setItem(settings().nextSlot, pageItem("menu.next", page + 2));
        }
        int emptySlot = settings().emptySlot;
        if (ownedOnly && visible.isEmpty() && emptySlot >= 0 && emptySlot < settings().size()) {
            inventory.setItem(emptySlot, emptyItem());
            emptyShown = true;
        }
        addButtons();
    }

    /** Titres de la liste que le joueur possède, dans le même ordre. */
    private List<Title> owned(List<Title> titles) {
        List<Title> out = new ArrayList<>();
        for (Title title : titles) {
            if (viewer.hasPermission(title.permission())) {
                out.add(title);
            }
        }
        return out;
    }

    /** Boutons communs : retirer, affichage, catégorie suivante, retour. */
    private void addButtons() {
        int bonus = settings().bonusSlot;
        if (bonus >= 0 && bonus < settings().size()) {
            inventory.setItem(bonus, bonusItem());
        }
        if (hasFilter()) {
            inventory.setItem(settings().filterSlot, filterItem());
        }
        inventory.setItem(settings().removeSlot, removeItem());
        if (categoryOrder.size() > 1) {
            inventory.setItem(settings().switchSlot, switchItem());
        }
        int back = settings().backSlot;
        if (hasBack() || (group != null && back >= 0 && back < settings().size())) {
            inventory.setItem(back, backItem());
        }
    }

    /** Un titre dans une case : le titre, ou une barrière pour un titre non possédé d'une catégorie « locked ». */
    private void placeTitle(int slot, Title title) {
        boolean owned = viewer.hasPermission(title.permission());
        if (!owned && unowned == Settings.Unowned.LOCKED) {
            inventory.setItem(slot, lockedItem());
            return;
        }
        slots.put(slot, title);
        ownedSlots.put(slot, owned);
        inventory.setItem(slot, titleItem(title, owned, false));
    }

    /**
     * Groupe affiché dans le choix d'une catégorie rangée par groupes : le groupe de titles.yml (null pour les titres
     * sans groupe connu) et ses titres visibles du joueur.
     */
    private record Group(String id, TitleGroup definition, List<Title> titles) {
    }

    /** Groupes de la catégorie qui ont au moins un titre visible, dans l'ordre de titles.yml ; vide sans groupes. */
    private List<Group> groups(List<Title> visible) {
        List<TitleGroup> definitions = plugin.titles().groups(category);
        if (definitions.isEmpty()) {
            return List.of();
        }
        Map<String, List<Title>> byGroup = new LinkedHashMap<>();
        for (TitleGroup definition : definitions) {
            byGroup.put(definition.id(), new ArrayList<>());
        }
        List<Title> others = new ArrayList<>();
        for (Title title : visible) {
            List<Title> list = title.group() == null ? null : byGroup.get(title.group());
            (list == null ? others : list).add(title);
        }
        List<Group> out = new ArrayList<>();
        for (TitleGroup definition : definitions) {
            List<Title> list = byGroup.get(definition.id());
            if (!list.isEmpty()) {
                out.add(new Group(definition.id(), definition, list));
            }
        }
        if (!others.isEmpty()) {
            out.add(new Group(OTHERS, null, others));
        }
        return out;
    }

    /**
     * Choix du groupe : une icône par groupe sur la ligne du milieu, séparées par des vitres d'accent, le reste en
     * bordure. Un clic sur une icône ouvre les titres du groupe.
     */
    private void buildChoice(List<Group> groups, ItemStack border, ItemStack accent) {
        pages = 1;
        page = 0;
        String menuTitle = Messages.apply(messages().raw("menu.title"), Map.of("{categorie}", categoryName(category)));
        inventory = Bukkit.createInventory(this, settings().size(), Messages.component(menuTitle));
        for (int slot = 0; slot < settings().size(); slot++) {
            inventory.setItem(slot, border);
        }
        List<Integer> places = choiceSlots(groups.size());
        if (places.size() > 1 && places.get(places.size() - 1) - places.getFirst() < 9) {
            for (int slot = places.getFirst() + 1; slot < places.get(places.size() - 1); slot++) {
                inventory.setItem(slot, accent);
            }
        }
        for (int i = 0; i < groups.size() && i < places.size(); i++) {
            inventory.setItem(places.get(i), groupItem(groups.get(i)));
            groupSlots.put(places.get(i), groups.get(i).id());
        }
        addButtons();
    }

    /**
     * Cases des icônes de groupe : menu.group-slots, sinon centrées sur la ligne du milieu (une case d'écart jusqu'à
     * quatre groupes, côte à côte jusqu'à sept), puis les cases intérieures restantes.
     */
    private List<Integer> choiceSlots(int count) {
        List<Integer> configured = settings().groupSlots;
        if (!configured.isEmpty()) {
            return configured;
        }
        int rows = settings().rows;
        int middle = (rows / 2) * 9;
        List<Integer> out = new ArrayList<>();
        if (count <= 4) {
            for (int i = 0; i < count; i++) {
                out.add(middle + 4 - (count - 1) + 2 * i);
            }
        } else if (count <= 7) {
            for (int i = 0; i < count; i++) {
                out.add(middle + 4 - (count - 1) / 2 + i);
            }
        } else {
            for (int row = 1; row < rows - 1; row++) {
                for (int column = 1; column < 8; column++) {
                    out.add(row * 9 + column);
                }
            }
        }
        return out;
    }

    private ItemStack groupItem(Group group) {
        int owned = 0;
        for (Title title : group.titles()) {
            if (viewer.hasPermission(title.permission())) {
                owned++;
            }
        }
        Map<String, String> placeholders = Map.of("{obtenus}", Integer.toString(owned),
                "{total}", Integer.toString(group.titles().size()));
        TitleGroup definition = group.definition();
        ItemStack item = definition == null ? new ItemStack(settings().groupOtherMaterial) : plugin.icons().group(definition);
        ItemMeta meta = item.getItemMeta();
        String name = definition == null ? messages().raw("menu.group-other") : definition.name();
        meta.displayName(Messages.itemText(Messages.apply(name.isBlank() ? "&7&lAutres" : name, placeholders)));
        List<String> lore = new ArrayList<>();
        if (definition != null) {
            for (String text : definition.lore()) {
                lore.add(Messages.apply(papi(text), placeholders));
            }
        }
        List<String> click = messages().rawList("menu.group-open");
        if (click.isEmpty()) {
            // messages.yml d'avant la 1.3
            click = List.of("", "&7&o(( &e&oCliquez pour voir &7&o))");
        }
        for (String text : click) {
            lore.add(Messages.apply(papi(text), placeholders));
        }
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        if (definition == null || definition.glint()) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Nom du groupe affiché, sans couleurs, pour le nom du menu. */
    private String groupTitle() {
        TitleGroup definition = plugin.titles().groups(category).stream()
                .filter(g -> g.id().equals(group)).findFirst().orElse(null);
        String name = definition == null ? messages().raw("menu.group-other") : definition.name();
        if (name.isBlank()) {
            name = "Autres";
        }
        return name.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]", "");
    }

    private String categoryName(String id) {
        String name = messages().raw("menu.categories." + id);
        return name.isEmpty() ? id : name;
    }

    private String nextCategory() {
        int index = categoryOrder.indexOf(category);
        return categoryOrder.get((index + 1) % categoryOrder.size());
    }

    /** Recalcule les titres animés de la page (appelé à chaque image d'animation). */
    public void tick() {
        for (Map.Entry<Integer, Title> entry : slots.entrySet()) {
            Title title = entry.getValue();
            if (title.animated()) {
                inventory.setItem(entry.getKey(), titleItem(title, ownedSlots.get(entry.getKey()), true));
            }
        }
    }

    private ItemStack titleItem(Title title, boolean owned, boolean animatedFrame) {
        Rendering main = title.rendering();
        String mainText = animatedFrame ? main.current() : main.still();
        Selections.Worn worn = plugin.selections().worn(viewer.getUniqueId());
        boolean wearing = owned && worn != null && worn.owned() && worn.titleId().equals(title.id());

        List<String> lore = new ArrayList<>();
        addLines(lore, "menu.lore-preview", Map.of("{apercu}", previewLine(mainText)));
        String variantLabel = variantLabel(title);
        if (title.hasVariant()) {
            Rendering variant = title.rendering(true, adaptiveColor);
            String variantText = animatedFrame ? variant.current() : variant.still();
            addLines(lore, "menu.lore-variant", Map.of("{variant}", variantLabel, "{apercu_variant}", previewLine(variantText)));
        }
        if (!title.obtain().isEmpty()) {
            for (String line : messages().rawList("menu.lore-obtain")) {
                if (line.contains("{obtention}")) {
                    lore.addAll(title.obtain());
                } else {
                    lore.add(line);
                }
            }
        }
        Map<String, String> variantValues = Map.of(
                "{variant_lower}", variantLabel.toLowerCase(Locale.ROOT), "{variant}", variantLabel);
        if (wearing) {
            // Un clic sur le titre porté le retire ; le clic droit change de version quand le titre en a deux
            boolean wornVariant = worn.variant() && title.hasVariant();
            addLines(lore, "menu.lore-worn", Map.of());
            addLines(lore, wornVariant ? "menu.lore-apply" : "menu.lore-remove", Map.of());
            if (title.hasVariant()) {
                addLines(lore, wornVariant ? "menu.lore-remove-variant" : "menu.lore-apply-variant", variantValues);
            }
        } else if (owned) {
            addLines(lore, "menu.lore-apply", Map.of());
            if (title.hasVariant()) {
                addLines(lore, "menu.lore-apply-variant", variantValues);
            }
        } else if (unowned == Settings.Unowned.SHOW) {
            if (messages().rawList("menu.lore-not-owned").isEmpty()) {
                // messages.yml d'avant la 1.3 : pas de texte, on prend celui des compagnons
                lore.add("");
                lore.add("&c✖ &7Non obtenu");
            } else {
                addLines(lore, "menu.lore-not-owned", Map.of());
            }
        } else {
            addLines(lore, "menu.lore-buy", Map.of());
        }

        ItemStack item = plugin.icons().icon(title);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(Messages.apply(messages().raw("menu.item-name"), Map.of("{titre}", mainText))));
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        if (title.glint() || wearing) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    private String variantLabel(Title title) {
        if (title.variantKind() == Title.VariantKind.ADAPTIVE) {
            return messages().raw("menu.variant-adaptive");
        }
        String label = title.variantLabel();
        return label == null || label.isBlank() ? messages().raw("menu.variant-alternate") : label;
    }

    private String previewLine(String titleText) {
        return preview.replace("{titre}", titleText);
    }

    private void addLines(List<String> lore, String key, Map<String, String> placeholders) {
        for (String line : messages().rawList(key)) {
            // Placeholders PlaceholderAPI du texte de messages.yml d'abord : les valeurs insérées ensuite ne sont pas relues
            lore.add(Messages.apply(papi(line), placeholders));
        }
    }

    private String papi(String text) {
        return plugin.hasPlaceholderApi() && text.indexOf('%') >= 0 ? PlaceholderAPI.setPlaceholders(viewer, text) : text;
    }

    private ItemStack lockedItem() {
        ItemStack item = new ItemStack(settings().lockedMaterial);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(messages().raw("menu.locked-item.name")));
        meta.lore(Messages.itemLines(messages().rawList("menu.locked-item.lore")));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    /** Fiole d'information : ce que rapporte chaque cosmétique équipé en exp de network. */
    private ItemStack bonusItem() {
        ItemStack item = new ItemStack(settings().bonusMaterial);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(papi(messages().raw("menu.bonus.name"))));
        List<String> lore = new ArrayList<>();
        addLines(lore, "menu.bonus.lore", Map.of());
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack removeItem() {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setPlayerProfile(viewer.getPlayerProfile());
        Title shown = plugin.selections().shownTitle(viewer.getUniqueId());
        meta.displayName(Messages.itemText(messages().raw("menu.remove.name")));
        if (shown == null) {
            List<String> lore = new ArrayList<>();
            addLines(lore, "menu.remove.lore-none", Map.of());
            meta.lore(Messages.itemLines(lore));
        } else {
            Rendering rendering = plugin.selections().rendering(viewer.getUniqueId());
            String text = rendering == null ? shown.rendering().still() : rendering.still();
            List<String> lore = new ArrayList<>();
            addLines(lore, "menu.remove.lore", Map.of("{titre}", text));
            meta.lore(Messages.itemLines(lore));
        }
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack pageItem(String key, int targetPage) {
        ItemStack item = new ItemStack(settings().pageMaterial);
        ItemMeta meta = item.getItemMeta();
        Map<String, String> placeholders = Map.of("{page}", Integer.toString(targetPage), "{pages}", Integer.toString(pages));
        meta.displayName(Messages.itemText(Messages.apply(messages().raw(key + ".name"), placeholders)));
        List<String> lore = new ArrayList<>();
        addLines(lore, key + ".lore", placeholders);
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private boolean hasFilter() {
        int slot = settings().filterSlot;
        return slot >= 0 && slot < settings().size();
    }

    /** Bouton d'affichage : tous les titres, ou seulement ceux du joueur (enchanté quand il ne montre que les siens). */
    private ItemStack filterItem() {
        boolean ownedOnly = filter == Settings.Filter.OWNED;
        String key = ownedOnly ? "menu.filter.owned" : "menu.filter.all";
        ItemStack item = new ItemStack(settings().filterMaterial);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(papi(messages().raw(key + ".name"))));
        List<String> lore = new ArrayList<>();
        addLines(lore, key + ".lore", Map.of());
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        if (ownedOnly) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Objet du milieu quand l'affichage « mes titres » ne montre rien ; un clic remet tous les titres. */
    private ItemStack emptyItem() {
        ItemStack item = new ItemStack(settings().emptyMaterial);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(papi(messages().raw("menu.empty.name"))));
        List<String> lore = new ArrayList<>();
        addLines(lore, "menu.empty.lore", Map.of());
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    /** Change l'affichage du joueur (gardé pour ses prochaines ouvertures) et rouvre le menu sur la première page. */
    private void setFilter(Settings.Filter newFilter) {
        plugin.setFilter(viewer, newFilter);
        reopen(category, 0, settings().soundFilter);
    }

    /** Bouton de retour : affiché quand une case et au moins une commande sont configurées. */
    private boolean hasBack() {
        Settings settings = settings();
        return settings.backSlot >= 0 && settings.backSlot < settings.size() && !settings.backCommands.isEmpty();
    }

    private ItemStack backItem() {
        ItemStack item = new ItemStack(settings().backMaterial);
        ItemMeta meta = item.getItemMeta();
        // messages.yml d'avant la 1.2 : pas de texte pour ce bouton, on prend celui des autres menus du serveur
        String name = messages().raw("menu.back.name");
        meta.displayName(Messages.itemText(name.isBlank() ? "&c⤾ Retour &7(Clic)" : name));
        List<String> lore = new ArrayList<>();
        addLines(lore, "menu.back.lore", Map.of());
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack switchItem() {
        String target = categoryName(nextCategory());
        Map<String, String> placeholders = Map.of("{categorie}", target, "{categorie_lower}", target.toLowerCase(Locale.ROOT));
        ItemStack item = new ItemStack(settings().switchMaterial);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.itemText(Messages.apply(messages().raw("menu.switch.name"), placeholders)));
        List<String> lore = new ArrayList<>();
        addLines(lore, "menu.switch.lore", placeholders);
        meta.lore(Messages.itemLines(lore));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack pane(Material material, boolean glint) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setHideTooltip(true);
        if (glint) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Clic dans le menu (déjà annulé). */
    public void click(int slot, ClickType click) {
        Settings settings = settings();
        Title title = slots.get(slot);
        if (title != null) {
            if (!Boolean.TRUE.equals(ownedSlots.get(slot)) && unowned == Settings.Unowned.SHOW) {
                return;
            }
            if (Boolean.TRUE.equals(ownedSlots.get(slot))) {
                boolean variant = click.isRightClick() && title.hasVariant();
                Selections.Worn current = plugin.selections().worn(viewer.getUniqueId());
                if (current != null && current.owned() && current.titleId().equals(title.id()) && current.variant() == variant) {
                    removeWorn();
                    return;
                }
                viewer.closeInventory();
                plugin.selections().select(viewer, title, variant).whenComplete((ignored, error) -> {
                    if (error != null) {
                        messages().send(viewer, "storage-error");
                        return;
                    }
                    Rendering rendering = title.rendering(variant, adaptiveColor);
                    messages().send(viewer, "selected", Map.of("{titre}", rendering.still(), "{nom}", title.name()));
                    plugin.playSound(viewer, settings.soundSelect);
                });
            } else {
                viewer.closeInventory();
                messages().send(viewer, "buy");
                plugin.runBuyCommands(viewer);
            }
            return;
        }
        String clickedGroup = groupSlots.get(slot);
        if (clickedGroup != null) {
            group = clickedGroup;
            reopen(category, 0);
            return;
        }
        if (hasFilter() && slot == settings.filterSlot) {
            setFilter(filter == Settings.Filter.OWNED ? Settings.Filter.ALL : Settings.Filter.OWNED);
            return;
        }
        if (emptyShown && slot == settings.emptySlot) {
            setFilter(Settings.Filter.ALL);
            return;
        }
        if (slot == settings.removeSlot) {
            removeWorn();
            return;
        }
        if (slot == settings.previousSlot && page > 0 && groupSlots.isEmpty()) {
            reopen(category, page - 1);
        } else if (slot == settings.nextSlot && page < pages - 1 && groupSlots.isEmpty()) {
            reopen(category, page + 1);
        } else if (slot == settings.switchSlot && categoryOrder.size() > 1) {
            group = null;
            reopen(nextCategory(), 0);
        } else if (slot == settings.backSlot && group != null) {
            // titres d'un groupe : retour au choix du groupe
            group = null;
            reopen(category, 0);
        } else if (slot == settings.backSlot && hasBack()) {
            // Au tick suivant : la commande ouvre un autre menu (sans bruit à son ouverture), ce qui ne se fait pas pendant le clic
            plugin.playSound(viewer, settings.soundPage);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (viewer.isOnline()) {
                    plugin.runBackCommands(viewer);
                }
            });
        }
    }

    /** Retire le titre porté (bouton de retrait, ou clic sur le titre porté). */
    private void removeWorn() {
        Selections.Worn worn = plugin.selections().worn(viewer.getUniqueId());
        if (worn == null) {
            return;
        }
        Title shown = plugin.selections().shownTitle(viewer.getUniqueId());
        Rendering rendering = plugin.selections().rendering(viewer.getUniqueId());
        String text = rendering != null ? rendering.still() : shown != null ? shown.rendering().still() : "";
        viewer.closeInventory();
        plugin.selections().clear(viewer).whenComplete((ignored, error) -> {
            if (error != null) {
                messages().send(viewer, "storage-error");
                return;
            }
            messages().send(viewer, "removed", Map.of("{titre}", text));
            plugin.playSound(viewer, settings().soundRemove);
        });
    }

    private void reopen(String newCategory, int newPage) {
        reopen(newCategory, newPage, settings().soundPage);
    }

    private void reopen(String newCategory, int newPage, String sound) {
        category = newCategory;
        page = newPage;
        build();
        viewer.openInventory(inventory);
        plugin.playSound(viewer, sound);
    }

    /** Icônes des titres : matériau ou tête « basehead-&lt;texture&gt; ». */
    public static final class Icons {

        private final Map<String, ItemStack> cache = new HashMap<>();
        private final Map<String, ItemStack> groups = new HashMap<>();

        public void clear() {
            cache.clear();
            groups.clear();
        }

        public ItemStack icon(Title title) {
            return cache.computeIfAbsent(title.id(), id -> create(title.icon())).clone();
        }

        public ItemStack group(TitleGroup group) {
            return groups.computeIfAbsent(group.id(), id -> create(group.icon())).clone();
        }

        private static ItemStack create(String spec) {
            if (spec != null && spec.startsWith("basehead-")) {
                String texture = spec.substring("basehead-".length());
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), null);
                profile.setProperty(new ProfileProperty("textures", texture));
                meta.setPlayerProfile(profile);
                head.setItemMeta(meta);
                return head;
            }
            Material material = spec == null ? null : Material.matchMaterial(spec);
            return new ItemStack(material == null || !material.isItem() ? Material.NAME_TAG : material);
        }
    }
}
