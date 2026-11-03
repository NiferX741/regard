package fr.niferx.regard;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/** The two item models the figure wears. The pixels live in the resource pack. */
final class Apparence {

    static final NamespacedKey CALM = new NamespacedKey("regard", "observateur");
    static final NamespacedKey SCREAM = new NamespacedKey("regard", "observateur_cri");

    private Apparence() {
    }

    static ItemStack item(NamespacedKey model) {
        ItemStack stack = ItemStack.of(Material.PAPER);
        stack.editMeta(meta -> meta.setItemModel(model));
        return stack;
    }
}
