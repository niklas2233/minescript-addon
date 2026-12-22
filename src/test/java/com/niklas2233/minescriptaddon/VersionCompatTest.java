package com.niklas2233.minescriptaddon;

import org.junit.jupiter.api.Test;

import java.lang.invoke.MethodType;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The reflective lookups that differ between 26.x versions resolve against the version CI builds for. */
class VersionCompatTest {
	@Test
	void alertLookupsResolve() {
		assertDoesNotThrow(MinescriptAlert::toastsGetter);
		var flash = assertDoesNotThrow(MinescriptAlert::flashMethod);
		if (flash.getParameterCount() == 2) assertDoesNotThrow(() -> flash.getDeclaringClass().getField("SDL_FLASH_UNTIL_FOCUSED"));
	}

	@Test
	void hudLookupsResolve() throws Exception {
		Class<?> hud = Compat.hudClass();
		assertEquals(net.minecraft.client.gui.components.ChatComponent.class, hud.getMethod("getChat").getReturnType());
		assertEquals(net.minecraft.client.gui.components.PlayerTabOverlay.class, hud.getMethod("getTabList").getReturnType());
		net.minecraft.client.gui.components.ChatComponent.class.getMethod("addClientSystemMessage", net.minecraft.network.chat.Component.class);
		if (Compat.HUD_FIELD == null) net.minecraft.client.Options.class.getField("hideGui");
		else hud.getMethod("isHidden");
		Class<?> screenOwner = Compat.HUD_FIELD == null ? net.minecraft.client.Minecraft.class : net.minecraft.client.gui.Gui.class;
		screenOwner.getMethod("setScreen", net.minecraft.client.gui.screens.Screen.class);
	}

	@Test
	void particlePacketGettersResolve() {
		assertDoesNotThrow(() -> MinescriptWorldEvents.COUNT); // getX()... up to 26.2, x()... (record) in 26.3
	}

	/** The HUD layer implements whichever extractRenderState this version's HudElement declares. */
	@Test
	void hudLayerImplementsHudElement() {
		for (var m : net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement.class.getMethods()) {
			if (!java.lang.reflect.Modifier.isAbstract(m.getModifiers())) continue;
			var impl = assertDoesNotThrow(() -> MinescriptHud.Layer.class.getMethod(m.getName(), m.getParameterTypes()));
			assertEquals(MinescriptHud.Layer.class, impl.getDeclaringClass());
		}
	}

	@Test
	void inputLookupsResolve() {
		assertEquals(MethodType.methodType(boolean.class, com.mojang.blaze3d.platform.Window.class, int.class),
				MinescriptInputs.IS_KEY_DOWN.type());
		assertDoesNotThrow(Compat::mouseStateMethod);
	}
}
