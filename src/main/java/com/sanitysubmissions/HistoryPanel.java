package com.sanitysubmissions;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * What the user submitted before, with a coloured dot for whether it was reviewed. Also notices when
 * that changes. Empty when the website is turned off. Only used on the Swing thread.
 */
class HistoryPanel extends JPanel
{
	private static final int REFRESH_MILLIS = 60 * 1000;
	/** The bot needs a moment to read what was sent. */
	private static final int AFTER_SENDING_MILLIS = 5 * 1000;
	private static final int DOT_SIZE = 10;

	private final ClanWebsite website;
	private final SanitySubmissionsConfig config;
	/** Remembers what was still open, so a review while RuneLite was closed is noticed too. */
	private final ConfigManager settings;
	private final Consumer<PastSubmission> onReviewed;
	private final Map<PastSubmission.Status, ImageIcon> dots = new EnumMap<>(PastSubmission.Status.class);
	private final Timer timer = new Timer(REFRESH_MILLIS, e -> refresh());
	private final Timer afterSending = new Timer(AFTER_SENDING_MILLIS, e -> load());

	private String playerName = "";
	private boolean loaded;
	/** Something was sent or not reviewed yet, so its status is followed while the panel is closed. */
	private boolean waiting;
	/** Answers to anything but the last request are ignored. */
	private int lastRequest;

	HistoryPanel(ClanWebsite website, SanitySubmissionsConfig config, ConfigManager settings,
		Consumer<PastSubmission> onReviewed)
	{
		this.website = website;
		this.config = config;
		this.settings = settings;
		this.onReviewed = onReviewed;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		afterSending.setRepeats(false);
		for (PastSubmission.Status status : PastSubmission.Status.values())
		{
			dots.put(status, dot(status.color));
		}
	}

	void start()
	{
		timer.start();
	}

	void stop()
	{
		timer.stop();
		afterSending.stop();
	}

	void setPlayer(String name)
	{
		if (!Names.same(name, playerName))
		{
			playerName = name;
			reset();
		}
	}

	/** Forgets the list, for another player or when the website is turned on or off. */
	void reset()
	{
		lastRequest++;
		loaded = false;
		waiting = false;
		removeAll();
		redraw();
		load();
	}

	void loadAfterSending()
	{
		waiting = true;
		afterSending.restart();
	}

	private void refresh()
	{
		if (waiting || isShowing())
		{
			load();
		}
	}

	void load()
	{
		if (!config.updateList() || playerName.isEmpty())
		{
			return;
		}
		int request = ++lastRequest;
		website.submissions(playerName, answer -> SwingUtilities.invokeLater(() ->
		{
			// The old list is better than none when the website does not answer
			if (request == lastRequest && (answer != null || !loaded))
			{
				show(answer);
			}
			if (request == lastRequest && answer != null)
			{
				noticeReviews(answer);
			}
		}));
	}

	private void noticeReviews(PastSubmission[] submissions)
	{
		String setting = "waiting_" + Names.key(playerName).replace(' ', '_');
		String before = settings.getConfiguration(SanitySubmissionsConfig.GROUP, setting);
		Set<String> open = before == null ? Set.of() : Set.of(before.split(","));
		Arrays.stream(submissions).filter(s -> s.isReviewed() && open.contains(s.key())).forEach(onReviewed);

		String now = Arrays.stream(submissions).filter(s -> s.status != null && !s.isReviewed())
			.map(PastSubmission::key).collect(Collectors.joining(","));
		waiting = !now.isEmpty();
		if (!now.equals(before == null ? "" : before))
		{
			settings.setConfiguration(SanitySubmissionsConfig.GROUP, setting, now);
		}
	}

	private void show(PastSubmission[] submissions)
	{
		loaded = submissions != null;
		removeAll();
		JLabel title = new JLabel("Your submissions");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		title.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
		add(title);
		if (submissions == null)
		{
			add(text("Could not load them. Trying again in a minute."));
		}
		else if (submissions.length == 0)
		{
			add(text("None yet. Is something missing? Link this RSN with /changersn in Discord."));
		}
		else
		{
			Arrays.stream(submissions).filter(s -> s.status != null).map(this::row).forEach(this::add);
		}
		redraw();
	}

	private JLabel row(PastSubmission submission)
	{
		PastSubmission.Status status = submission.status;
		JLabel row = text("");
		row.setText("<html><body style='width:135px'><font color='white'>" + SubmissionPanel.escape(submission.toString())
			+ "</font><br>" + SubmissionPanel.escape(status.text) + "</body></html>");
		row.setIcon(dots.get(status));
		row.setIconTextGap(8);
		row.setVerticalTextPosition(SwingConstants.CENTER);
		row.setBorder(BorderFactory.createEmptyBorder(3, 2, 3, 0));
		row.setToolTipText("<html>Number " + submission.id + ", sent " + SubmissionPanel.escape(submission.date)
			+ (submission.isReviewed() && submission.reviewer != null ? "<br>Reviewed by " + SubmissionPanel.escape(submission.reviewer) : "")
			+ "</html>");
		return row;
	}

	private static JLabel text(String text)
	{
		JLabel label = new JLabel(SubmissionPanel.wrap(text));
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return label;
	}

	private static ImageIcon dot(Color color)
	{
		BufferedImage image = new BufferedImage(DOT_SIZE, DOT_SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(color);
		g.fillOval(0, 0, DOT_SIZE - 1, DOT_SIZE - 1);
		g.dispose();
		return new ImageIcon(image);
	}

	private void redraw()
	{
		revalidate();
		repaint();
	}
}
