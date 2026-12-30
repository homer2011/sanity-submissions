package com.sanitysubmissions;

import java.util.ArrayDeque;
import java.util.Queue;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModalMode;

/**
 * Shows the pop-up the game itself uses for a new collection log item, one after another. Based on
 * the Valiance plugin, see valiance-license.txt.
 */
@Singleton
class PopUps
{
	private static final int NOTIFICATION_DISPLAY_SCRIPT = 3343;
	private static final int FIXED_LAYOUT = 35913770;
	private static final int RESIZABLE_CLASSIC_LAYOUT = (161 << 16) | 13;
	private static final int RESIZABLE_MODERN_LAYOUT = (164 << 16) | 13;

	private static final int EMPTY_TICKS_BEFORE_NEXT = 2;
	private static final int MAX_TICKS_TO_APPEAR = 5;

	@Value
	private static class PopUp
	{
		String title;
		String text;
	}

	private final Client client;
	private final Queue<PopUp> waiting = new ArrayDeque<>();
	private int emptyTicks;
	/** Ticks since one was started that is not on the screen yet, or -1. */
	private int appearingTicks;

	@Inject
	PopUps(Client client)
	{
		this.client = client;
		reset();
	}

	/** The text may have the game's tags in it, so names from elsewhere have to be escaped first. */
	void add(String title, String text)
	{
		waiting.add(new PopUp(title, text));
	}

	void reset()
	{
		waiting.clear();
		emptyTicks = EMPTY_TICKS_BEFORE_NEXT;
		appearingTicks = -1;
	}

	void onTick()
	{
		if (isOnScreen())
		{
			emptyTicks = 0;
			appearingTicks = -1;
			return;
		}
		if (appearingTicks >= 0)
		{
			if (++appearingTicks < MAX_TICKS_TO_APPEAR)
			{
				return;
			}
			appearingTicks = -1;
			emptyTicks = EMPTY_TICKS_BEFORE_NEXT;
		}
		else
		{
			emptyTicks++;
		}
		if (!waiting.isEmpty() && emptyTicks >= EMPTY_TICKS_BEFORE_NEXT)
		{
			show(waiting.poll());
		}
	}

	/** Also true for the game's own pop-ups, which must not be replaced. */
	private boolean isOnScreen()
	{
		return isShown(client.getWidget(InterfaceID.NotificationDisplay.CONTAINER))
			|| isShown(client.getWidget(InterfaceID.NotificationDisplay.CONTENT));
	}

	private static boolean isShown(Widget box)
	{
		return box != null && !box.isHidden() && box.getWidth() > 0 && box.getHeight() > 0;
	}

	private void show(PopUp popUp)
	{
		if (client.getWidget(InterfaceID.NotificationDisplay.UNIVERSE) == null)
		{
			int layout = !client.isResized() ? FIXED_LAYOUT
				: client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 1 ? RESIZABLE_MODERN_LAYOUT
				: RESIZABLE_CLASSIC_LAYOUT;
			client.openInterface(layout, InterfaceID.NOTIFICATION_DISPLAY, WidgetModalMode.MODAL_CLICKTHROUGH);
		}
		client.runScript(NOTIFICATION_DISPLAY_SCRIPT, popUp.getTitle(), popUp.getText(), -1);
		appearingTicks = 0;
		emptyTicks = 0;
	}
}
