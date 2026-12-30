package com.sanitysubmissions;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.SkullIcon;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Draws the icon of someone's bingo team above their head. */
class HeadIconOverlay extends Overlay
{
	/** How far above a head the Player Indicators plugin writes the name, with the clan rank next to it. */
	private static final int NAME_HEIGHT = 40;
	/** How far above a head the game starts with the skull and the prayer, and the pixels each of them takes. */
	private static final int GAME_ICON_HEIGHT = 15;
	private static final int GAME_ICON_PIXELS = 25;
	private static final int GAP = 2;

	private final Client client;
	private final SanitySubmissionsConfig config;
	private final TeamIcons teamIcons;

	@Inject
	HeadIconOverlay(Client client, SanitySubmissionsConfig config, TeamIcons teamIcons)
	{
		this.client = client;
		this.config = config;
		this.teamIcons = teamIcons;
		setPosition(OverlayPosition.DYNAMIC);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		WorldView world = client.getTopLevelWorldView();
		if (!config.headIcons() || !teamIcons.isShowing() || world == null)
		{
			return null;
		}
		draw(graphics, world);
		// Boats are worlds of their own
		for (WorldView boat : world.worldViews())
		{
			draw(graphics, boat);
		}
		return null;
	}

	private void draw(Graphics2D graphics, WorldView world)
	{
		for (Player player : world.players())
		{
			BufferedImage icon = player == null ? null : teamIcons.of(player.getName());
			LocalPoint place = icon == null ? null : player.getLocalLocation();
			if (place != null && world.contains(place))
			{
				draw(graphics, player, icon);
			}
		}
	}

	/** Above the name and above what the game shows there itself, so nothing is covered. */
	private static void draw(Graphics2D graphics, Player player, BufferedImage icon)
	{
		Point name = player.getCanvasTextLocation(graphics, "", player.getLogicalHeight() + NAME_HEIGHT);
		Point gameIcons = player.getCanvasTextLocation(graphics, "", player.getLogicalHeight() + GAME_ICON_HEIGHT);
		if (name == null || gameIcons == null)
		{
			return;
		}
		int count = (player.getOverheadIcon() == null ? 0 : 1) + (player.getSkullIcon() == SkullIcon.NONE ? 0 : 1);
		int bottom = name.getY() - graphics.getFontMetrics().getHeight();
		if (count > 0)
		{
			bottom = Math.min(bottom, gameIcons.getY() - count * GAME_ICON_PIXELS - GAP);
		}
		graphics.drawImage(icon, name.getX() - icon.getWidth() / 2, bottom - GAP - icon.getHeight(), null);
	}
}
