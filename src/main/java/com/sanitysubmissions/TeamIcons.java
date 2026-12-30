package com.sanitysubmissions;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.IndexedSprite;
import net.runelite.api.MessageNode;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.ImageUtil;

/**
 * Knows the icon of everyone's bingo team, and puts it next to their rank in clan chat and in the
 * clan's member list. {@link HeadIconOverlay} draws it above their head. In the chat it shares the place the game has for the rank icon, so the text lines up as
 * usual. Based on the Valiance plugin, see valiance-license.txt. Only used on the client thread.
 */
@Singleton
class TeamIcons
{
	/** What fits on a line of chat. */
	private static final int HEIGHT = 13;
	private static final int GAP = 1;
	/** Lower than usual, or the icon sticks out above the name. */
	private static final int OFFSET_Y = 2;
	/** The team colors on the website, in its order. For the flags of teams that chose no icon. */
	private static final int[] COLORS = {0x22A7C0, 0xC98A0C, 0xE8587A, 0x8A72EE, 0x4FA35C, 0xB9653C};
	/** Pure black is not drawn in the chat. */
	private static final int OUTLINE = 0x010101;

	private static final Pattern IMG_TAG = Pattern.compile("<img=(\\d+)>");
	private static final String CHAT_MESSAGE_BUILDING = "chatMessageBuilding";
	/** Lays out a line of chat. The rank icon with its width and height are the first of its numbers. */
	private static final int CHAT_LINE_LAYOUT_SCRIPT = 4483;
	private static final int CHAT_LINE_LAYOUT_TEXTS = 3;
	private static final int CHAT_LINE_LAYOUT_NUMBERS = 14;
	/** Not used by the game or, as far as known, by another plugin. */
	private static final int FIRST_SPRITE_ID = -870_000;
	private static final int NO_RANK = -1;

	@Value
	private static class Icon
	{
		int chatIcon;
		BufferedImage image;
	}

	private final Client client;
	private final ClientThread clientThread;
	private final ChatIconManager chatIcons;
	private final SpriteManager sprites;

	/** By what the website sent, or by the color of a flag. Kept, because a chat icon cannot be removed. */
	private final Map<String, Icon> icons = new HashMap<>();
	private final Map<String, Icon> byPlayer = new HashMap<>();
	/** Rank and team icon drawn next to each other, by the two together. */
	private final Map<String, Integer> pairs = new HashMap<>();
	private final Map<Integer, BufferedImage> pairImages = new HashMap<>();
	private boolean nextToNames;

	@Inject
	TeamIcons(Client client, ClientThread clientThread, ChatIconManager chatIcons, SpriteManager sprites)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.chatIcons = chatIcons;
		this.sprites = sprites;
	}

	/** Null or no teams takes the icons away. Without next to names they are only known, for above the heads. */
	void show(@Nullable BingoTeams bingo, boolean nextToNames)
	{
		Map<String, Icon> players = new HashMap<>();
		if (bingo != null)
		{
			for (int i = 0; i < bingo.teams.size(); i++)
			{
				BingoTeams.Team team = bingo.teams.get(i);
				Color color = new Color(COLORS[i % COLORS.length]);
				Icon icon = icons.computeIfAbsent(team.picture == null ? color.toString() : team.icon, key ->
				{
					BufferedImage image = team.picture == null ? flag(color) : forChat(team.picture);
					return new Icon(chatIcons.registerChatIcon(image), image);
				});
				team.names.forEach(name -> players.put(Names.key(name), icon));
			}
		}
		players.remove("");
		if (!players.equals(byPlayer) || nextToNames != this.nextToNames)
		{
			this.nextToNames = nextToNames;
			byPlayer.clear();
			byPlayer.putAll(players);
			redraw();
		}
	}

	boolean isShowing()
	{
		return !byPlayer.isEmpty();
	}

	/** Null for someone without a team. */
	@Nullable
	BufferedImage of(@Nullable String player)
	{
		Icon icon = byPlayer.get(Names.key(player));
		return icon == null ? null : icon.getImage();
	}

	private void redraw()
	{
		// Later, because a new chat icon only gets its number then
		clientThread.invokeLater(() ->
		{
			markMemberList(InterfaceID.ClansSidepanel.PLAYERLIST);
			markMemberList(InterfaceID.ClansGuestSidepanel.PLAYERLIST);
			client.refreshChat();
		});
	}

	private void forgetPairs()
	{
		pairs.values().forEach(client.getSpriteOverrides()::remove);
		pairs.clear();
		pairImages.clear();
		if (client.getWidgetSpriteCache() != null)
		{
			client.getWidgetSpriteCache().reset();
		}
	}

	void shutDown()
	{
		show(null, false);
		forgetPairs();
	}

	/** The team icon as a tag in front of the name. If nothing else worked, that is how it would be shown. */
	void onScriptCallbackEvent(ScriptCallbackEvent event)
	{
		if (byPlayer.isEmpty() || !CHAT_MESSAGE_BUILDING.equals(event.getEventName()))
		{
			return;
		}
		MessageNode line = client.getMessages().get(client.getIntStack()[client.getIntStackSize() - 1]);
		if (line == null || line.getType() != ChatMessageType.CLAN_CHAT && line.getType() != ChatMessageType.CLAN_GUEST_CHAT)
		{
			return;
		}
		Object[] texts = client.getObjectStack();
		int name = client.getObjectStackSize() - 3;
		if (texts[name] instanceof String)
		{
			texts[name] = tag((String) texts[name]) + texts[name];
		}
	}

	/** Moves the icon from in front of the name to the place of the rank, next to the rank itself. */
	void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() != CHAT_LINE_LAYOUT_SCRIPT || byPlayer.isEmpty()
			|| client.getObjectStackSize() < CHAT_LINE_LAYOUT_TEXTS || client.getIntStackSize() < CHAT_LINE_LAYOUT_NUMBERS)
		{
			return;
		}
		Object[] texts = client.getObjectStack();
		int name = client.getObjectStackSize() - CHAT_LINE_LAYOUT_TEXTS + 1;
		Icon icon = texts[name] instanceof String ? iconIn((String) texts[name]) : null;
		if (icon == null)
		{
			return;
		}
		int[] numbers = client.getIntStack();
		int rank = client.getIntStackSize() - CHAT_LINE_LAYOUT_NUMBERS;
		Integer pair = pair(numbers[rank], icon);
		if (pair != null)
		{
			numbers[rank] = pair;
			numbers[rank + 1] = pairImages.get(pair).getWidth();
			numbers[rank + 2] = pairImages.get(pair).getHeight();
			texts[name] = withoutTeam((String) texts[name]);
		}
	}

	void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() == ScriptID.CLAN_SIDEPANEL_DRAW)
		{
			markMemberList(InterfaceID.ClansSidepanel.PLAYERLIST);
			markMemberList(InterfaceID.ClansGuestSidepanel.PLAYERLIST);
		}
	}

	/** Also takes the icons away again when there are no teams. */
	private void markMemberList(int list)
	{
		Widget widget = icons.isEmpty() ? null : client.getWidget(list);
		Widget[] children = widget == null ? null : widget.getChildren();
		if (children == null)
		{
			return;
		}
		for (Widget child : children)
		{
			// The world on the right of a name is text too
			if (child != null && child.getType() == WidgetType.TEXT && child.getText() != null
				&& child.getXTextAlignment() == WidgetTextAlignment.LEFT)
			{
				String name = withoutTeam(child.getText());
				String marked = tag(name) + name;
				if (!marked.equals(child.getText()))
				{
					child.setText(marked);
				}
			}
		}
	}

	/** Empty for someone without a team. */
	private String tag(String name)
	{
		Icon icon = nextToNames ? byPlayer.get(Names.key(name)) : null;
		int index = icon == null ? -1 : chatIcons.chatIconIndex(icon.getChatIcon());
		IndexedSprite[] loaded = client.getModIcons();
		if (index < 0 || loaded == null || index >= loaded.length || loaded[index] == null)
		{
			return "";
		}
		// RuneLite may have loaded them again
		loaded[index].setOffsetY(OFFSET_Y);
		return "<img=" + index + ">";
	}

	@Nullable
	private Icon iconIn(String name)
	{
		Matcher tag = IMG_TAG.matcher(name);
		while (tag.find())
		{
			Icon icon = iconAt(Integer.parseInt(tag.group(1)));
			if (icon != null)
			{
				return icon;
			}
		}
		return null;
	}

	private String withoutTeam(String name)
	{
		return IMG_TAG.matcher(name).replaceAll(tag -> iconAt(Integer.parseInt(tag.group(1))) == null ? tag.group() : "");
	}

	@Nullable
	private Icon iconAt(int index)
	{
		return icons.values().stream().filter(icon -> chatIcons.chatIconIndex(icon.getChatIcon()) == index).findFirst().orElse(null);
	}

	/** The number of a picture with both icons, or null when the rank's icon is not loaded yet or not the game's. */
	@Nullable
	private Integer pair(int rankSprite, Icon icon)
	{
		String key = rankSprite + ":" + icon.getChatIcon();
		if (!pairs.containsKey(key))
		{
			BufferedImage rank = rankSprite < 0 ? null : sprites.getSprite(rankSprite, 0);
			if (rank == null && rankSprite != NO_RANK)
			{
				return null;
			}
			int id = FIRST_SPRITE_ID - pairs.size();
			BufferedImage both = sideBySide(rank, icon.getImage());
			client.getSpriteOverrides().put(id, ImageUtil.getImageSpritePixels(both, client));
			pairs.put(key, id);
			pairImages.put(id, both);
		}
		return pairs.get(key);
	}

	private static BufferedImage sideBySide(@Nullable BufferedImage rank, BufferedImage team)
	{
		int start = rank == null ? 0 : rank.getWidth() + GAP;
		int height = Math.max(HEIGHT, rank == null ? 0 : rank.getHeight());
		BufferedImage both = new BufferedImage(start + team.getWidth(), height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = both.createGraphics();
		if (rank != null)
		{
			graphics.drawImage(rank, 0, (height - rank.getHeight()) / 2, null);
		}
		graphics.drawImage(team, start, (height - team.getHeight()) / 2, null);
		graphics.dispose();
		return both;
	}

	/** In the middle of the line, without what the chat cannot draw: half see-through pixels and pure black. */
	static BufferedImage forChat(BufferedImage picture)
	{
		BufferedImage image = new BufferedImage(picture.getWidth(), HEIGHT, BufferedImage.TYPE_INT_ARGB);
		int top = (HEIGHT - picture.getHeight()) / 2;
		for (int y = 0; y < picture.getHeight(); y++)
		{
			for (int x = 0; x < picture.getWidth(); x++)
			{
				Color color = new Color(picture.getRGB(x, y), true);
				if (color.getAlpha() >= 128)
				{
					int rgb = color.getRGB() & 0xFFFFFF;
					image.setRGB(x, top + y, 0xFF000000 | (rgb == 0 ? OUTLINE : rgb));
				}
			}
		}
		return image;
	}

	static BufferedImage flag(Color color)
	{
		BufferedImage flag = new BufferedImage(11, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = flag.createGraphics();
		graphics.setColor(new Color(OUTLINE));
		graphics.fillRect(0, 0, 3, HEIGHT);
		graphics.fillRect(2, 1, 9, 8);
		graphics.setColor(new Color(0xB08D57));
		graphics.fillRect(1, 1, 1, HEIGHT - 2);
		graphics.setColor(color);
		graphics.fillRect(3, 2, 7, 6);
		graphics.setColor(color.brighter());
		graphics.fillRect(3, 2, 7, 2);
		graphics.dispose();
		return flag;
	}
}
