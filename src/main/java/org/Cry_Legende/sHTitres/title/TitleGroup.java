package org.Cry_Legende.sHTitres.title;

import java.util.List;

/**
 * Groupe de titles.yml : une rangée du menu d'une catégorie (Noël, Récompenses...), avec son icône en tête.
 *
 * @param id       identifiant (groups.&lt;id&gt; ; « group: &lt;id&gt; » dans un titre)
 * @param category catégorie du menu où le groupe s'affiche
 * @param icon     matériau ou tête « basehead-&lt;texture&gt; »
 * @param name     nom de l'icône, en codes &amp;
 * @param lore     description de l'icône ; {obtenus} et {total} = titres du groupe possédés et affichés
 * @param glint    icône enchantée
 */
public record TitleGroup(String id, String category, String icon, String name, List<String> lore, boolean glint) {

    public TitleGroup {
        lore = List.copyOf(lore);
    }
}
