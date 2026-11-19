package org.Cry_Legende.sHTitres.title;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Titres et groupes chargés, dans l'ordre de titles.yml. */
public final class TitleRegistry {

    private final Map<String, Title> titles;
    private final List<TitleGroup> groups;

    public TitleRegistry(List<Title> titles, List<TitleGroup> groups) {
        Map<String, Title> map = new LinkedHashMap<>();
        for (Title title : titles) {
            map.put(title.id(), title);
        }
        this.titles = Collections.unmodifiableMap(map);
        this.groups = List.copyOf(groups);
    }

    /** Groupes d'une catégorie, dans l'ordre de titles.yml ; vide : catégorie sans rangement par groupes. */
    public List<TitleGroup> groups(String category) {
        List<TitleGroup> list = new ArrayList<>();
        for (TitleGroup group : groups) {
            if (group.category().equals(category)) {
                list.add(group);
            }
        }
        return list;
    }

    public Title get(String id) {
        return id == null ? null : titles.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Title> all() {
        return titles.values();
    }

    public List<Title> inCategory(String category) {
        List<Title> list = new ArrayList<>();
        for (Title title : titles.values()) {
            if (title.category().equals(category)) {
                list.add(title);
            }
        }
        return list;
    }

    public int size() {
        return titles.size();
    }
}
