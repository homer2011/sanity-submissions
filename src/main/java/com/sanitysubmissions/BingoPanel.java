package com.sanitysubmissions;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;
import net.runelite.http.api.item.ItemPrice;

/**
 * The bingo tab of the side panel: a team's board, and the items of the tile that was clicked.
 * Only used on the Swing thread.
 */
class BingoPanel extends JPanel
{
	private static final String WEBSITE = "https://sanityosrs.com/bingo/?event=";
	private static final int REFRESH_MILLIS = 2 * 60 * 1000;
	private static final int WIDTH = 205;
	private static final int GAP = 2;
	private static final int HIDDEN_LEVEL_HEIGHT = 16;
	private static final int ICON_SIZE = 32;

	private static final Color DONE = new Color(0x25845C);
	private static final Color STARTED = new Color(0xE9B949);
	private static final Color LINK = new Color(0x4A9BE8);
	private static final Color EMPTY = new Color(0x1E1E1E);
	private static final Color[] MEDALS = {new Color(0xE4C56A), new Color(0xC5C9D0), new Color(0xC4894A)};

	private final ClanWebsite website;
	private final ItemManager itemManager;
	private final SanitySubmissionsConfig config;

	private final JComboBox<BingoBoard.Event> events = new JComboBox<>();
	private final JComboBox<BingoBoard.Team> teams = new JComboBox<>();
	private final JPanel content = column();
	private final JButton refresh = new JButton("Refresh");
	private final JButton open = new JButton("Website");
	private final Timer timer = new Timer(REFRESH_MILLIS, e -> refreshIfVisible());
	private final Map<String, BufferedImage> images = new HashMap<>();

	private BingoBoard board;
	private String playerName = "";
	/** What the user chose, or null for the running bingo and their own team. */
	private Integer chosenEvent;
	private Integer chosenTeam;
	private Integer selectedTile;
	/** The item of that tile whose drops are listed. */
	private String selectedItem;
	/** Filling the lists also fires their listeners. */
	private boolean filling;
	/** Answers to anything but the last request are ignored. */
	private int lastRequest;

	@Inject
	BingoPanel(ClanWebsite website, ItemManager itemManager, SanitySubmissionsConfig config)
	{
		this.website = website;
		this.itemManager = itemManager;
		this.config = config;

		setLayout(new BorderLayout(0, 6));
		setOpaque(false);
		JPanel choices = new JPanel(new GridLayout(0, 1, 0, 4));
		choices.setOpaque(false);
		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		buttons.add(refresh);
		buttons.add(open);
		choices.add(events);
		choices.add(teams);
		choices.add(buttons);
		add(choices, BorderLayout.NORTH);
		add(content, BorderLayout.CENTER);

		// A long name must not make the side panel wider
		events.setRenderer(SubmissionPanel.plain(new DefaultListCellRenderer()));
		teams.setRenderer(SubmissionPanel.plain(new DefaultListCellRenderer()));
		events.setPreferredSize(new Dimension(0, events.getPreferredSize().height));
		teams.setPreferredSize(new Dimension(0, teams.getPreferredSize().height));
		events.addActionListener(e ->
		{
			if (!filling && events.getSelectedItem() != null)
			{
				chosenEvent = ((BingoBoard.Event) events.getSelectedItem()).id;
				chosenTeam = null;
				selectedTile = null;
				load();
			}
		});
		teams.addActionListener(e ->
		{
			if (!filling && teams.getSelectedItem() != null)
			{
				chosenTeam = ((BingoBoard.Team) teams.getSelectedItem()).id;
				show(board);
			}
		});
		refresh.addActionListener(e ->
		{
			// Also what decides which drops are for the bingo
			website.updateBingo();
			load();
		});
		open.addActionListener(e -> LinkBrowser.browse(WEBSITE + board.event.id));
		show(null);
	}

	void start()
	{
		timer.start();
	}

	void stop()
	{
		timer.stop();
	}

	/** Decides whose team is shown first. */
	void setPlayer(String name)
	{
		if (!Names.same(name, playerName))
		{
			playerName = name;
			show(board);
		}
	}

	/** Forgets the board, for when the website is turned on or off. */
	void reset()
	{
		lastRequest++;
		chosenEvent = null;
		chosenTeam = null;
		selectedTile = null;
		show(null);
		refreshIfVisible();
	}

	private void refreshIfVisible()
	{
		if (isShowing())
		{
			load();
		}
	}

	void load()
	{
		if (!config.updateList())
		{
			return;
		}
		int request = ++lastRequest;
		refresh.setEnabled(false);
		refresh.setText("Loading");
		website.bingo(chosenEvent, answer -> SwingUtilities.invokeLater(() ->
		{
			if (request != lastRequest)
			{
				return;
			}
			show(answer != null ? answer : board);
			if (answer == null)
			{
				content.add(small("Could not load the bingo. Try again in a moment.", ColorScheme.PROGRESS_ERROR_COLOR), 0);
			}
		}));
	}

	private void show(@Nullable BingoBoard newBoard)
	{
		board = newBoard;
		BingoBoard.Team team = board == null ? null : shownTeam();
		filling = true;
		events.removeAllItems();
		teams.removeAllItems();
		if (board != null)
		{
			board.events.forEach(events::addItem);
			board.events.stream().filter(e -> e.id == board.event.id).forEach(events::setSelectedItem);
			board.teams.forEach(teams::addItem);
			teams.setSelectedItem(team);
		}
		filling = false;
		events.setVisible(board != null);
		teams.setVisible(team != null);
		open.setEnabled(board != null);
		refresh.setEnabled(config.updateList());
		refresh.setText("Refresh");

		content.removeAll();
		if (!config.updateList())
		{
			content.add(small("Turn on \"Use the clan website\" in the settings to see the bingo.", ColorScheme.LIGHT_GRAY_COLOR));
		}
		else if (board != null)
		{
			content.add(small(ClanWebsite.describe(board.event), ColorScheme.LIGHT_GRAY_COLOR));
			if (team != null)
			{
				addScore(team);
			}
			content.add(Box.createVerticalStrut(4));
			addGrid(team);
			content.add(Box.createVerticalStrut(6));
			addTile(team);
		}
		content.revalidate();
		content.repaint();
	}

	/** The team that was chosen, or else the player's own, or else the best one. */
	@Nullable
	private BingoBoard.Team shownTeam()
	{
		return board.teams.stream().filter(t -> chosenTeam != null && t.id == chosenTeam).findFirst()
			.or(() -> board.teams.stream().filter(t -> t.names.stream().anyMatch(n -> Names.same(n, playerName))).findFirst())
			.or(() -> board.teams.stream().findFirst())
			.orElse(null);
	}

	private void addScore(BingoBoard.Team team)
	{
		String suffix = team.place == 1 ? "st" : team.place == 2 ? "nd" : team.place == 3 ? "rd" : "th";
		JLabel place = bold(team.place + suffix, team.place <= MEDALS.length ? MEDALS[team.place - 1] : Color.WHITE);
		content.add(line(place, bold(number(team.points) + "/" + number(board.maxPoints), Color.WHITE)));
		String level = !board.levels ? ""
			: team.levelsDone >= board.rows ? "All levels done" : "Level " + (team.levelsDone + 1) + " of " + board.rows;
		content.add(line(small(team.tilesDone + " of " + board.tileCount + " tiles", ColorScheme.LIGHT_GRAY_COLOR),
			small(level, ColorScheme.LIGHT_GRAY_COLOR)));
	}

	private void addGrid(@Nullable BingoBoard.Team team)
	{
		int size = (WIDTH - GAP * (board.cols - 1)) / board.cols;
		Map<Integer, BingoBoard.Tile> bySlot = board.tiles.stream()
			.collect(Collectors.toMap(tile -> tile.slot, tile -> tile, (first, second) -> first));
		for (int row = 0; row < board.rows; row++)
		{
			JPanel line = new JPanel(new GridLayout(1, 0, GAP, 0));
			line.setOpaque(false);
			boolean hidden = row >= board.revealed;
			if (hidden)
			{
				JLabel label = small("Level " + (row + 1) + ": not revealed yet", ColorScheme.MEDIUM_GRAY_COLOR);
				label.setHorizontalAlignment(SwingConstants.CENTER);
				label.setOpaque(true);
				label.setBackground(EMPTY);
				line.add(label);
			}
			for (int col = 0; !hidden && col < board.cols; col++)
			{
				BingoBoard.Tile tile = bySlot.get(row * board.cols + col);
				line.add(tile == null ? new JLabel() : new Cell(tile, size, team));
			}
			content.add(fixed(line, hidden ? HIDDEN_LEVEL_HEIGHT : size));
			content.add(Box.createVerticalStrut(GAP));
		}
	}

	private void addTile(@Nullable BingoBoard.Team team)
	{
		BingoBoard.Tile tile = board.tiles.stream()
			.filter(t -> selectedTile != null && t.id == selectedTile).findFirst().orElse(null);
		if (tile == null)
		{
			content.add(small(board.tiles.isEmpty() ? "There are no tiles yet." : "Click a tile to see its items.",
				ColorScheme.LIGHT_GRAY_COLOR));
			return;
		}
		content.add(bold(tile.name, Color.WHITE));
		if (!tile.description.isEmpty())
		{
			content.add(small(tile.description, ColorScheme.LIGHT_GRAY_COLOR));
		}
		BingoBoard.Progress progress = team == null ? new BingoBoard.Progress() : team.on(tile);
		content.add(line(small(status(tile, team) + " - " + number(progress.value) + "/" + number(tile.needed)
			+ (tile.type.equals("Unique") ? "" : " " + tile.type), color(tile, team, ColorScheme.LIGHT_GRAY_COLOR)),
			small(number(tile.points) + " pts", MEDALS[0])));
		for (BingoBoard.Item item : tile.items)
		{
			content.add(Box.createVerticalStrut(4));
			List<BingoBoard.Drop> drops = progress.drops.stream()
				.filter(drop -> item.name.equals(drop.item)).collect(Collectors.toList());
			content.add(itemCard(item, drops));
			if (item.name.equals(selectedItem))
			{
				drops.forEach(drop -> content.add(dropLine(drop)));
			}
		}
	}

	/** The number, the players and a link to the proof. Names that do not fit are in the tooltip. */
	private static JComponent dropLine(BingoBoard.Drop drop)
	{
		JLabel players = plain("#" + drop.id + " " + drop.players, ColorScheme.LIGHT_GRAY_COLOR);
		players.setToolTipText(SubmissionPanel.wrap("#" + drop.id + " " + drop.players));
		JPanel line = new JPanel(new BorderLayout(6, 0));
		line.setOpaque(false);
		line.setBorder(BorderFactory.createEmptyBorder(3, 4, 0, 8));
		line.add(players, BorderLayout.CENTER);
		if (drop.proof != null && drop.proof.startsWith("https://"))
		{
			JLabel proof = plain("Proof", LINK);
			proof.setFont(proof.getFont().deriveFont(Map.of(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)));
			proof.setToolTipText(drop.proof);
			onPress(proof, () -> LinkBrowser.browse(drop.proof));
			line.add(proof, BorderLayout.EAST);
		}
		return fixed(line, line.getPreferredSize().height);
	}

	private static void onPress(JComponent component, Runnable action)
	{
		component.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		component.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				action.run();
			}
		});
	}

	private JComponent itemCard(BingoBoard.Item item, List<BingoBoard.Drop> drops)
	{
		JPanel card = new JPanel(new BorderLayout(6, 0));
		card.setBackground(EMPTY);
		card.setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 8));
		JLabel icon = new JLabel("", SwingConstants.CENTER);
		icon.setPreferredSize(new Dimension(ICON_SIZE, ICON_SIZE));
		itemManager.search(item.name).stream()
			.filter(found -> DropCatalog.key(found.getName()).equals(DropCatalog.key(item.name)))
			.mapToInt(ItemPrice::getId).findFirst()
			.ifPresent(id -> itemManager.getImage(id).addTo(icon));
		card.add(icon, BorderLayout.WEST);
		String worth = item.points > 0 ? " (" + number(item.points) + ")" : "";
		card.add(plain(item.name + worth, Color.WHITE), BorderLayout.CENTER);
		card.add(bold(String.valueOf(drops.size()), drops.isEmpty() ? ColorScheme.MEDIUM_GRAY_COLOR : DONE), BorderLayout.EAST);
		card.setToolTipText("<html>" + SubmissionPanel.escape(item.name) + "<br>" + (drops.isEmpty() ? "Nobody got it yet"
			: drops.stream().map(drop -> SubmissionPanel.escape(drop.players)).collect(Collectors.joining("<br>"))
				+ "<br>Click for the proof") + "</html>");
		if (!drops.isEmpty())
		{
			onPress(card, () ->
			{
				selectedItem = item.name.equals(selectedItem) ? null : item.name;
				show(board);
			});
		}
		return fixed(card, ICON_SIZE + 6);
	}

	private boolean locked(BingoBoard.Tile tile, @Nullable BingoBoard.Team team)
	{
		return board.levels && team != null && tile.level > team.levelsDone;
	}

	private String status(BingoBoard.Tile tile, @Nullable BingoBoard.Team team)
	{
		if (locked(tile, team))
		{
			return "Level locked";
		}
		Color color = color(tile, team, EMPTY);
		return color == DONE ? "Completed" : color == STARTED ? "In progress" : "Not started";
	}

	private static Color color(BingoBoard.Tile tile, @Nullable BingoBoard.Team team, Color notStarted)
	{
		if (team == null || team.on(tile).drops.isEmpty())
		{
			return notStarted;
		}
		return team.on(tile).value >= tile.needed ? DONE : STARTED;
	}

	private static String number(double value)
	{
		return String.valueOf(Math.round(value));
	}

	private static JPanel column()
	{
		JPanel panel = new JPanel();
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setOpaque(false);
		return panel;
	}

	private static JLabel bold(String text, Color color)
	{
		JLabel label = small(text, color);
		label.setFont(FontManager.getRunescapeBoldFont());
		return label;
	}

	private static JLabel small(String text, Color color)
	{
		// Short texts stay plain, because a wrapped one always takes the full width
		JLabel label = plain(text, color);
		if (text.length() > 30)
		{
			label.putClientProperty("html.disable", null);
			label.setText(SubmissionPanel.wrap(text));
		}
		return label;
	}

	private static JLabel plain(String text, Color color)
	{
		JLabel label = SubmissionPanel.plain(new JLabel());
		label.setText(text);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		return label;
	}

	/** One text on the left and one on the right. */
	private static JComponent line(JLabel left, JLabel right)
	{
		JPanel line = new JPanel(new BorderLayout());
		line.setOpaque(false);
		line.add(left, BorderLayout.WEST);
		line.add(right, BorderLayout.EAST);
		return fixed(line, line.getPreferredSize().height);
	}

	private static JComponent fixed(JComponent component, int height)
	{
		component.setAlignmentX(LEFT_ALIGNMENT);
		component.setPreferredSize(new Dimension(WIDTH, height));
		component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
		return component;
	}

	private class Cell extends JLabel
	{
		/** The size is part of it, because a board with more columns has smaller tiles. */
		private final String picture;
		private final BingoBoard.Tile tile;

		private Cell(BingoBoard.Tile tile, int size, @Nullable BingoBoard.Team team)
		{
			this.tile = tile;
			picture = size + tile.image;
			setFont(FontManager.getDefaultFont().deriveFont(9f));
			setOpaque(true);
			setBackground(locked(tile, team) ? EMPTY : color(tile, team, EMPTY));
			setBorder(BorderFactory.createLineBorder(
				selectedTile != null && selectedTile == tile.id ? Color.WHITE : getBackground()));
			setToolTipText("<html>" + SubmissionPanel.escape(tile.name) + "<br>" + status(tile, team) + "</html>");
			setEnabled(!locked(tile, team));
			onPress(this, () ->
			{
				selectedTile = tile.id;
				selectedItem = null;
				BingoPanel.this.show(board);
			});

			if (tile.image != null && !images.containsKey(picture))
			{
				// Remembered as missing until it is there, so it is asked for once
				images.put(picture, null);
				website.picture(tile.image, answer -> SwingUtilities.invokeLater(() ->
				{
					images.put(picture, answer == null ? null : ImageUtil.resizeImage(answer, size - 4, size - 4, true));
					content.repaint();
				}));
			}
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			BufferedImage image = images.get(picture);
			if (image != null)
			{
				g.drawImage(isEnabled() ? image : ImageUtil.alphaOffset(image, 0.25f),
					(getWidth() - image.getWidth()) / 2, (getHeight() - image.getHeight()) / 2, null);
			}
			else if (tile.image == null)
			{
				drawName(g);
			}
		}

		/** For a tile without a picture. An HTML label would wrap it, but places it too low. */
		private void drawName(Graphics g)
		{
			FontMetrics metrics = g.getFontMetrics();
			List<String> lines = new ArrayList<>();
			for (String word : tile.name.split(" "))
			{
				String longer = lines.isEmpty() ? word : lines.get(lines.size() - 1) + " " + word;
				if (!lines.isEmpty() && metrics.stringWidth(longer) <= getWidth() - 2)
				{
					lines.set(lines.size() - 1, longer);
				}
				else
				{
					lines.add(word);
				}
			}
			g.setColor(!isEnabled() ? ColorScheme.MEDIUM_GRAY_COLOR : getBackground() == STARTED ? Color.BLACK : Color.WHITE);
			int y = (getHeight() - lines.size() * metrics.getHeight()) / 2 + metrics.getAscent();
			for (String line : lines)
			{
				g.drawString(line, Math.max(1, (getWidth() - metrics.stringWidth(line)) / 2), y);
				y += metrics.getHeight();
			}
		}
	}
}
