package io.github.steaf23.bingoreloadedcompanion.network;

import net.minecraft.network.RegistryFriendlyByteBuf;

public class PayloadHelper {

	public static String readString(RegistryFriendlyByteBuf buf) {
		short strSize = buf.readShort();
		byte[] bytes = new byte[strSize];
		for (int j = 0; j < strSize; j++) {
			bytes[j] = buf.readByte();
		}
		return new String(bytes);
	}
}
