package io.github.steaf23.bingoreloadedcompanion.client;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public record ShoppingRow(ItemStack icon, Component name, String count) {
	public ShoppingRow(Item item, int count) {
		this(new ItemStack(item), count);
	}

	private ShoppingRow(ItemStack icon, int count) {
		this(icon, icon.getHoverName(), "×" + count);
	}
}
