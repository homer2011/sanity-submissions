package com.sanitysubmissions;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;

/** The side panel: one card per drop or time, newest first. Only used on the Swing thread. */
class SubmissionPanel extends PluginPanel
{
	private static final int MAX_PENDING = 10;

	private final List<Submission> pending = new ArrayList<>();
	private final Map<Submission, Card> cards = new HashMap<>();
	private final JLabel status = new JLabel();
	private final JLabel rankProgress = new JLabel();
	private final JPanel list = new JPanel();
	private final Consumer<Submission> onSubmit;
	private final Consumer<Submission> onRetake;
	/** Asks, off the Swing thread, whether a typed name is in the clan. */
	private final BiConsumer<String, Consumer<Boolean>> memberCheck;
	private final DropCatalog catalog;
	private final SanitySubmissionsConfig config;
	private final HistoryPanel history;
	private final BingoPanel bingo;
	private final SetupPanel setup;
	private final MaterialTab submissionsTab;
	private final MaterialTab bingoTab;
	private final MaterialTabGroup tabs;

	SubmissionPanel(SetupPanel setup, HistoryPanel history, BingoPanel bingo, DropCatalog catalog, SanitySubmissionsConfig config,
		Consumer<Submission> onSubmit, Consumer<Submission> onRetake, BiConsumer<String, Consumer<Boolean>> memberCheck)
	{
		this.setup = setup;
		this.history = history;
		this.bingo = bingo;
		this.catalog = catalog;
		this.config = config;
		this.memberCheck = memberCheck;
		this.onSubmit = onSubmit;
		this.onRetake = onRetake;

		setLayout(new BorderLayout(0, 8));
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		// Only set in the builds for testers, so a screenshot shows which one it is
		String version = getClass().getPackage().getImplementationVersion();
		JLabel title = new JLabel("Sanity Submissions" + (version == null ? "" : " v" + version));
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		status.setFont(FontManager.getRunescapeSmallFont());
		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		rankProgress.setFont(FontManager.getRunescapeSmallFont());
		rankProgress.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JPanel news = new JPanel(new BorderLayout(0, 4));
		news.setOpaque(false);
		news.add(rankProgress, BorderLayout.NORTH);
		news.add(status, BorderLayout.SOUTH);

		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		list.setOpaque(false);
		JPanel waiting = new JPanel(new BorderLayout(0, 8));
		waiting.setOpaque(false);
		waiting.add(news, BorderLayout.NORTH);
		waiting.add(list, BorderLayout.CENTER);
		JPanel submissions = new JPanel(new BorderLayout(0, 8));
		submissions.setOpaque(false);
		submissions.add(waiting, BorderLayout.NORTH);
		submissions.add(history, BorderLayout.CENTER);

		JPanel shown = new JPanel(new BorderLayout());
		shown.setOpaque(false);
		tabs = new MaterialTabGroup(shown);
		submissionsTab = new MaterialTab("", tabs, submissions);
		submissionsTab.setOnSelectEvent(() ->
		{
			history.load();
			return true;
		});
		bingoTab = new MaterialTab("Bingo", tabs, bingo);
		bingoTab.setOnSelectEvent(() ->
		{
			bingo.load();
			return true;
		});
		tabs.addTab(submissionsTab);
		tabs.addTab(bingoTab);
		tabs.select(submissionsTab);

		JPanel header = new JPanel(new BorderLayout(0, 4));
		header.setOpaque(false);
		header.add(title, BorderLayout.NORTH);
		header.add(setup, BorderLayout.CENTER);
		header.add(tabs, BorderLayout.SOUTH);
		add(header, BorderLayout.NORTH);
		add(shown, BorderLayout.CENTER);
		showStatus();
		setup.update();
	}

	/** The side panel was opened. */
	@Override
	public void onActivate()
	{
		setup.update();
		if (bingoTab.isSelected())
		{
			bingo.load();
		}
		else
		{
			history.load();
		}
	}

	/** Goes back to the submissions when the bingo is open. */
	void showSubmissions()
	{
		tabs.select(submissionsTab);
	}

	void add(Submission submission)
	{
		pending.add(0, submission);
		Card card = new Card(submission);
		cards.put(submission, card);
		list.add(card, 0);
		if (pending.size() > MAX_PENDING)
		{
			remove(pending.get(pending.size() - 1));
		}
		showStatus();
		redraw();
	}

	void remove(Submission submission)
	{
		pending.remove(submission);
		Card card = cards.remove(submission);
		if (card != null)
		{
			list.remove(card);
		}
		showStatus();
		redraw();
	}

	void refresh(Submission submission)
	{
		Card card = cards.get(submission);
		if (card != null)
		{
			card.update();
		}
	}

	/** Shows a send in progress, or the reason it failed. */
	void setSending(Submission submission, boolean sending, @Nullable String error)
	{
		Card card = cards.get(submission);
		if (card != null)
		{
			card.sending = sending;
			card.error = error;
			card.update();
		}
	}

	boolean isSending(Submission submission)
	{
		Card card = cards.get(submission);
		return card != null && card.sending;
	}

	@Nullable
	Submission newest()
	{
		return pending.isEmpty() ? null : pending.get(0);
	}

	/** The user's points and next rank, or null when they are not known. */
	void setRankProgress(@Nullable String text)
	{
		rankProgress.setText(text == null ? "" : wrap(text));
	}

	private void showStatus()
	{
		// The number is for when the bingo is open
		submissionsTab.setText("Submissions" + (pending.isEmpty() ? "" : " (" + pending.size() + ")"));
		status.setText(pending.isEmpty()
			? wrap("Nothing to submit yet. Drops and raid times show up here.")
			: pending.size() + " waiting");
	}

	private void redraw()
	{
		revalidate();
		repaint();
	}

	static String wrap(String text)
	{
		return "<html><body style='width:142px'>" + escape(text) + "</body></html>";
	}

	/** Swing reads a text that starts with an HTML tag as HTML, also when it is a name from the website. */
	static <T extends JComponent> T plain(T component)
	{
		component.putClientProperty("html.disable", true);
		return component;
	}

	static String escape(String text)
	{
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private class Card extends JPanel
	{
		private final Submission submission;
		private final JPanel team = new JPanel();
		/** "Who was there" with the number of clan members and others. */
		private final JLabel split = small("");
		private final JLabel source = small("");
		private final JToggleButton nearby = new JToggleButton();
		private final JToggleButton party = new JToggleButton();
		private final JLabel message = new JLabel();
		private final JLabel preview = new JLabel();
		private final JButton retake = new JButton("Retake screenshot");
		private final JButton submit = new JButton("Submit");
		private boolean sending;
		private String error;

		private Card(Submission submission)
		{
			this.submission = submission;
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setBackground(ColorScheme.DARKER_GRAY_COLOR);
			setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 8, 0, ColorScheme.DARK_GRAY_COLOR),
				BorderFactory.createEmptyBorder(8, 8, 8, 8)));

			boolean drop = submission.getType() == Submission.Type.DROP;
			row(heading(drop
				? submission.getRecipient() + " got a drop"
				: submission.getSource() + " " + submission.getTime()));
			if (drop)
			{
				row(source);
				addDropFields();
			}
			else if (submission.isNewPersonalBest())
			{
				row(small("New personal best for you"));
			}

			row(split);
			if (submission.getOtherTeam() != null)
			{
				addTeamChoice();
			}
			team.setLayout(new BoxLayout(team, BoxLayout.Y_AXIS));
			team.setOpaque(false);
			submission.getTeam().forEach(this::addTeammate);
			row(team);
			row(addPlayerField());

			row(small("Note (optional)"));
			row(textField(submission.getNote(), submission::setNote));
			row(preview);
			retake.setToolTipText("Replace the picture with what the game shows now");
			retake.addActionListener(e ->
			{
				// Without a screenshot it cannot be sent, so the old one never goes out by accident
				submission.setScreenshot(null);
				error = null;
				update();
				onRetake.accept(submission);
			});
			row(retake);

			message.setFont(FontManager.getRunescapeSmallFont());
			message.setForeground(ColorScheme.PROGRESS_ERROR_COLOR);
			row(message);

			JButton dismiss = new JButton("Dismiss");
			dismiss.addActionListener(e -> SubmissionPanel.this.remove(submission));
			submit.addActionListener(e -> onSubmit.accept(submission));
			JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
			buttons.setOpaque(false);
			buttons.add(submit);
			buttons.add(dismiss);
			row(buttons);
			update();
		}

		private void addDropFields()
		{
			JSpinner value = new JSpinner(
				new SpinnerNumberModel(Math.min(submission.getValue(), Submission.MAX_VALUE), 0, Submission.MAX_VALUE, 1));
			value.addChangeListener(e ->
			{
				submission.setValue((Integer) value.getValue());
				update();
			});

			row(small("Item"));
			row(textField(submission.getItem(), text ->
			{
				submission.setItem(text);
				DropCatalog.Entry entry = catalog.find(text);
				if (entry != null && entry.getValue() > submission.getValue())
				{
					value.setValue(entry.getValue());
				}
			}));
			row(small("Value in millions"));
			row(value);

			JCheckBox bingo = new JCheckBox("Bingo drop", submission.isBingo());
			bingo.setOpaque(false);
			bingo.setForeground(Color.WHITE);
			bingo.setToolTipText(wrap("Submits it for the clan bingo, like /bingo_submit"));
			bingo.addActionListener(e -> submission.setBingo(bingo.isSelected()));
			row(bingo);
		}

		/** The players nearby and the party differ, and only the user knows who took part. */
		private void addTeamChoice()
		{
			nearby.setToolTipText(wrap("The players who were fighting the same monster. Clanmates who were only close are listed unticked."));
			party.setToolTipText(wrap("Everyone in your RuneLite party who is logged in"));
			nearby.setMargin(new Insets(2, 2, 2, 2));
			party.setMargin(new Insets(2, 2, 2, 2));
			ButtonGroup group = new ButtonGroup();
			group.add(nearby);
			group.add(party);
			(submission.isTeamFromParty() ? party : nearby).setSelected(true);
			nearby.addActionListener(e -> chooseTeam(false));
			party.addActionListener(e -> chooseTeam(true));

			JPanel choice = new JPanel(new GridLayout(1, 2, 6, 0));
			choice.setOpaque(false);
			choice.add(nearby);
			choice.add(party);
			row(choice);
		}

		private void chooseTeam(boolean fromParty)
		{
			if (fromParty != submission.isTeamFromParty())
			{
				submission.switchTeam();
				team.removeAll();
				submission.getTeam().forEach(this::addTeammate);
				update();
			}
		}

		private void addTeammate(Teammate teammate)
		{
			JCheckBox box = plain(new JCheckBox());
			box.setText(teammate.getName() + (teammate.isClan() ? "" : " (not in clan)"));
			box.setSelected(teammate.isIncluded());
			box.setOpaque(false);
			if (!teammate.isClan())
			{
				box.setToolTipText(wrap("Counts in the split, but gets no points."
					+ (config.updateList()
						? " Registered alts are recognised by the name saved with the Sanity bot."
						: " Registered alt? Turn on \"Use the clan website\" in the settings.")));
			}
			box.setForeground(teammate.isClan() ? Color.WHITE : ColorScheme.LIGHT_GRAY_COLOR);
			box.addActionListener(e ->
			{
				teammate.setIncluded(box.isSelected());
				update();
			});
			box.setAlignmentX(LEFT_ALIGNMENT);
			team.add(box);
		}

		private JComponent addPlayerField()
		{
			JTextField name = new JTextField();
			name.setToolTipText("Type a name and press Enter to add someone who is missing");
			JButton add = new JButton("Add");
			Runnable addPlayer = () ->
			{
				String typed = Names.clean(name.getText());
				if (typed.isEmpty() || submission.getTeam().stream().anyMatch(t -> Names.same(t.getName(), typed)))
				{
					return;
				}
				memberCheck.accept(typed, clan ->
				{
					Teammate teammate = new Teammate(typed, clan, Teammate.Seen.ADDED, true);
					submission.getTeam().add(teammate);
					if (submission.getOtherTeam() != null)
					{
						submission.getOtherTeam().removeIf(t -> Names.same(t.getName(), typed));
						submission.getOtherTeam().add(teammate);
					}
					addTeammate(teammate);
					name.setText("");
					update();
				});
			};
			name.addActionListener(e -> addPlayer.run());
			add.addActionListener(e -> addPlayer.run());
			JPanel panel = new JPanel(new BorderLayout(4, 0));
			panel.setOpaque(false);
			panel.add(name, BorderLayout.CENTER);
			panel.add(add, BorderLayout.EAST);
			return panel;
		}

		private void update()
		{
			int clan = submission.clannies();
			int others = submission.nonClannies();
			if (submission.getType() == Submission.Type.DROP)
			{
				split.setText("Who was there: " + clan + " clan + " + others + " non-clan");
				KillCounts.KillCount kills = submission.getKillCount();
				source.setText(submission.getSource() + (kills == null ? "" : ", KC " + kills.getCount()));
			}
			else
			{
				split.setText("Who was there: " + submission.scale() + "-man" + (others > 0 ? ", not all in clan" : ""));
				split.setToolTipText(others == 0 ? null : wrap("Not in the clan: " + submission.nonClanNames()
					+ ". The bot only accepts this if that is a registered alt. Otherwise use /pbsubmission."));
			}
			split.setForeground(others > 0 ? ColorScheme.PROGRESS_INPROGRESS_COLOR : ColorScheme.LIGHT_GRAY_COLOR);
			if (submission.getOtherTeam() != null)
			{
				int other = (int) submission.getOtherTeam().stream().filter(Teammate::isIncluded).count();
				nearby.setText("Nearby (" + (submission.isTeamFromParty() ? other : submission.teamSize()) + ")");
				party.setText("Party (" + (submission.isTeamFromParty() ? submission.teamSize() : other) + ")");
			}

			Screenshot screenshot = submission.getScreenshot();
			if (screenshot != null)
			{
				preview.setIcon(new ImageIcon(screenshot.getPreview()));
			}
			retake.setEnabled(!sending && screenshot != null);
			String problem = error != null ? error : submission.problem();
			message.setText(problem == null ? "" : wrap(problem));
			submit.setText(sending ? "Sending" : "Submit");
			submit.setEnabled(!sending && submission.problem() == null);
			redraw();
		}

		private JTextField textField(String text, Consumer<String> changed)
		{
			JTextField field = new JTextField(text);
			field.getDocument().addDocumentListener(new DocumentListener()
			{
				@Override
				public void insertUpdate(DocumentEvent e)
				{
					changed.accept(field.getText());
					update();
				}

				@Override
				public void removeUpdate(DocumentEvent e)
				{
					insertUpdate(e);
				}

				@Override
				public void changedUpdate(DocumentEvent e)
				{
					insertUpdate(e);
				}
			});
			return field;
		}

		private JLabel heading(String text)
		{
			JLabel label = new JLabel(wrap(text));
			label.setFont(FontManager.getRunescapeBoldFont());
			label.setForeground(ColorScheme.BRAND_ORANGE);
			return label;
		}

		private JLabel small(String text)
		{
			JLabel label = plain(new JLabel());
			label.setText(text);
			label.setFont(FontManager.getRunescapeSmallFont());
			label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			return label;
		}

		private void row(JComponent component)
		{
			component.setAlignmentX(Component.LEFT_ALIGNMENT);
			add(component);
			add(Box.createRigidArea(new Dimension(0, 4)));
		}

		/** Fill the panel's width without stretching when there is spare height. */
		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	}
}
