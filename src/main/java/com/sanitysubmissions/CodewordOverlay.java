package com.sanitysubmissions;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;

/** Shows the bingo codeword and the time, so every screenshot proves when it was taken. */
class CodewordOverlay extends OverlayPanel
{
	private static final DateTimeFormatter TIME =
		DateTimeFormatter.ofPattern("d MMM yyyy HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

	private final SanitySubmissionsConfig config;

	@Inject
	CodewordOverlay(SanitySubmissionsConfig config)
	{
		this.config = config;
		setPosition(OverlayPosition.ABOVE_CHATBOX_RIGHT);
		// Wide enough for the time on one line
		panelComponent.setPreferredSize(new Dimension(150, 0));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		String codeword = config.bingoCodeword().trim();
		if (codeword.isEmpty())
		{
			return null;
		}
		panelComponent.getChildren().add(LineComponent.builder().left(codeword).leftColor(Color.ORANGE).build());
		panelComponent.getChildren().add(LineComponent.builder().left(TIME.format(Instant.now())).build());
		return super.render(graphics);
	}
}
