package com.niklas2233.minescriptaddon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Lookups that moved between 26.x versions. In 26.1 Gui owns the chat, tab list, titles and F1 state; 26.2
 * moved them to Gui.hud (class Hud), replaced Options.hideGui with Hud.isHidden() and moved Minecraft.setScreen to
 * Gui.setScreen. 26.3 went from GLFW to SDL. 26.4 renamed the Component visitors and dropped MouseHandler's button
 * getters. Checked by VersionCompatTest.
 */
final class Compat {
	static final Field HUD_FIELD = hudField(); // null in 26.1
	static final Method VISIT = visitMethod();

	/** The class that owns getChat()/getTabList()/the title fields: Gui in 26.1, Hud in 26.2+. */
	static Class<?> hudClass() {
		return HUD_FIELD == null ? Gui.class : HUD_FIELD.getType();
	}

	static Object hud(Minecraft mc) {
		try {
			return HUD_FIELD == null ? mc.gui : HUD_FIELD.get(mc.gui);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	static ChatComponent chat(Minecraft mc) {
		return (ChatComponent) call(hud(mc), "getChat");
	}

	static PlayerTabOverlay tabList(Minecraft mc) {
		return (PlayerTabOverlay) call(hud(mc), "getTabList");
	}

	/** True while the HUD is hidden with F1. */
	static boolean hudHidden(Minecraft mc) {
		if (HUD_FIELD != null) return (boolean) call(hud(mc), "isHidden");
		try {
			return Options.class.getField("hideGui").getBoolean(mc.options);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Minecraft.setScreen in 26.1, Gui.setScreen in 26.2+. */
	static void setScreen(Minecraft mc, Screen screen) {
		try {
			try {
				Gui.class.getMethod("setScreen", Screen.class).invoke(mc.gui, screen);
			} catch (NoSuchMethodException e) {
				Minecraft.class.getMethod("setScreen", Screen.class).invoke(mc, screen);
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Every styled piece of c in order: FormattedText.visit up to 26.3, visitWithoutResult (capped at 65536 pieces) in 26.4+. */
	static void visit(Component c, BiConsumer<Style, String> piece) {
		FormattedText.StyledContentConsumer<?> consumer = (style, text) -> {
			piece.accept(style, text);
			return Optional.empty();
		};
		try {
			VISIT.invoke(c, consumer, Style.EMPTY);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Method visitMethod() {
		for (String name : new String[] {"visitWithoutResult", "visit"}) {
			try {
				return FormattedText.class.getMethod(name, FormattedText.StyledContentConsumer.class, Style.class);
			} catch (NoSuchMethodException ignored) {
			}
		}
		throw new LinkageError("FormattedText has no styled visitor");
	}

	/** Whether mouse button b (the number in its InputConstants.Key) is physically down. Render thread only. */
	static boolean mouseDown(Minecraft mc, int b) throws ReflectiveOperationException {
		Method m = mouseStateMethod();
		if (m.getParameterTypes()[0] == long.class) {
			return (int) m.invoke(null, mc.getWindow().handle(), b) == 1; // GLFW_PRESS
		}
		return ((int) m.invoke(null, null, null) & 1 << (b - 1)) != 0; // a mask: SDL numbers buttons from 1
	}

	// 26.1-26.2 run on GLFW, 26.3+ on SDL; each ships only its own LWJGL module. Looked up without initializing.
	static Method mouseStateMethod() throws ReflectiveOperationException {
		var loader = Compat.class.getClassLoader();
		try {
			return Class.forName("org.lwjgl.glfw.GLFW", false, loader).getMethod("glfwGetMouseButton", long.class, int.class);
		} catch (ClassNotFoundException e) {
			return Class.forName("org.lwjgl.sdl.SDLMouse", false, loader).getMethod("SDL_GetMouseState", FloatBuffer.class, FloatBuffer.class);
		}
	}

	private static Object call(Object target, String method) {
		try {
			return hudClass().getMethod(method).invoke(target);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field hudField() {
		try {
			return Gui.class.getField("hud");
		} catch (NoSuchFieldException e) {
			return null;
		}
	}
}
