package com.sanitysubmissions;

import java.util.Optional;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The messages are copied from the tests of RuneLite and Dink, which record real game output. */
public class MessageTest
{
	private final CompletionParser parser = new CompletionParser();

	private Optional<Completion> feed(String... messages)
	{
		Optional<Completion> last = Optional.empty();
		for (String message : messages)
		{
			last = parser.onMessage(message, 100);
		}
		return last;
	}

	@Test
	public void theatreUsesChallengeTimeNotTotal()
	{
		Completion c = feed(
			"Wave 'The Nylocas' (Normal Mode) complete!<br>Duration: <col=ff0000>3:01.20</col><br>Total: <col=ff0000>9:12.00</col>",
			"Wave 'The Final Challenge' (Normal Mode) complete!<br>Duration: <col=ff0000>6:37.80</col><br>Theatre of Blood completion time: <col=ff0000>19:26.40</col>. Personal best: 19:24.00",
			"Theatre of Blood total completion time: <col=ff0000>26:34.20</col> (new personal best)",
			"Your completed Theatre of Blood count is: <col=ff0000>73</col>.").get();
		assertEquals(new Completion("Theatre of Blood", Raid.TOB, "19:26.40", 0, false), c);
	}

	@Test
	public void theatreHardAndEntryMode()
	{
		assertEquals("Theatre of Blood (Hard Mode)", feed(
			"Theatre of Blood completion time: <col=ff0000>21:33.60</col> (new personal best)",
			"Your completed Theatre of Blood: Hard Mode count is: <col=ff0000>1</col>.").get().getBoss());
		assertFalse(feed(
			"Theatre of Blood completion time: <col=ff0000>21:33.60</col> (new personal best)",
			"Your completed Theatre of Blood: Entry Mode count is: <col=ff0000>1</col>.").isPresent());
	}

	@Test
	public void chambers()
	{
		Completion c = feed(
			"<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: <col=ff0000>5 players</col> Duration:</col> <col=ff0000>16:04.20</col> (new personal best)</col>",
			"Your completed Chambers of Xeric Challenge Mode count is: <col=ff0000>51</col>.").get();
		assertEquals(new Completion("Chambers of Xeric (Challenge Mode)", Raid.COX, "16:04.20", 5, true), c);

		c = feed(
			"<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: <col=ff0000>Solo</col> Duration:</col> <col=ff0000>46:31.80</col> Personal best: </col><col=ff0000>40:24.60</col>",
			"Your completed Chambers of Xeric count is: <col=ff0000>1,052</col>.").get();
		assertEquals(new Completion("Chambers of Xeric", Raid.COX, "46:31.80", 1, false), c);

		assertEquals(0, feed(
			"<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: <col=ff0000>11-15 players</col> Duration:</col> <col=ff0000>23:25.40</col> Personal best: </col><col=ff0000>20:19.20</col>",
			"Your completed Chambers of Xeric count is: <col=ff0000>52</col>.").get().getTeamSize());
	}

	@Test
	public void tombs()
	{
		Completion c = feed(
			"Challenge complete: The Wardens. Duration: <col=ef1020>9:40</col><br>Tombs of Amascut: Expert Mode challenge completion time: <col=ef1020>17:12.60</col>. Personal best: 16:31",
			"Tombs of Amascut: Expert Mode total completion time: <col=ef1020>25:00</col> (new personal best)",
			"Your completed Tombs of Amascut: Expert Mode count is: <col=ff0000>1</col>.").get();
		assertEquals(new Completion("Tombs of Amascut", Raid.TOA, "25:00.00", 0, true), c);
	}

	@Test
	public void archive()
	{
		Completion c = feed(
			"The Fractured Archive: Total completion time: <col=ff0000>13:08.40</col> (new personal best)",
			"Your completed Fractured Archive count is: <col=ff0000>2</col>.").get();
		assertEquals(new Completion("The Fractured Archives", Raid.TFA, "13:08.40", 0, true), c);
	}

	@Test
	public void soloBossesInEitherOrder()
	{
		Completion c = feed(
			"Your TzKal-Zuk kill count is: <col=ff0000>2</col>.",
			"Duration: <col=ff0000>1:04:31.20</col> (new personal best)").get();
		assertEquals(new Completion("TzKal-Zuk", null, "64:31.20", 1, true), c);

		c = feed(
			"Corrupted challenge duration: <col=ff0000>5:59</col>. Personal best: 5:31.",
			"Your Corrupted Gauntlet completion count is: <col=ff0000>4729</col>.").get();
		assertEquals(new Completion("Corrupted Gauntlet", null, "05:59.00", 1, false), c);
	}

	@Test
	public void unrelatedKillDoesNotBorrowATime()
	{
		assertFalse(feed("Fight duration: <col=ff0000>2:06</col>. Personal best: 1:19.",
			"Your Vorkath kill count is: <col=ff0000>12</col>.").isPresent());
		parser.onMessage("Fight duration: <col=ff0000>2:06</col>. Personal best: 1:19.", 100);
		assertFalse(parser.onMessage("Your TzTok-Jad kill count is: <col=ff0000>12</col>.", 200).isPresent());
	}

	@Test
	public void lootMessages()
	{
		assertEquals(new LootMessage("Iron Bob", "Scythe of vitur (uncharged)"),
			LootMessage.fromRaid("Iron Bob found something special: Scythe of vitur (uncharged)", Raid.TOB).get());
		assertEquals(new LootMessage("Iron Bob", "Twisted bow"),
			LootMessage.fromRaid("Iron Bob - Twisted bow", Raid.COX).get());
		assertFalse(LootMessage.fromRaid("Iron Bob - Twisted bow", Raid.TOB).isPresent());
		assertEquals(new LootMessage("Iron Bob", "Twisted buckler"),
			LootMessage.fromClan("Iron Bob received special loot from a raid: Twisted buckler.").get());
		assertEquals(new LootMessage("Iron Bob", "Olmlet"),
			LootMessage.fromClan("Iron Bob has a funny feeling like he's being followed: Olmlet at 50 completions.").get());
		assertFalse(LootMessage.fromClan("Iron Bob received a drop: Dragon claws").isPresent());
	}

	@Test
	public void catalog()
	{
		DropCatalog catalog = new DropCatalog();
		assertEquals(1000, catalog.find("Scythe of vitur").getValue());
		assertEquals("Twisted Kit", catalog.find("Twisted ancestral colour kit").getName());
		assertNull(catalog.find("Vial"));
		catalog.update(java.util.List.of(new DropCatalog.Entry("Twisted Kit", 30), new DropCatalog.Entry("New Thing", 12)));
		assertEquals(30, catalog.find("Twisted ancestral colour kit").getValue());
		assertEquals(12, catalog.find("new thing").getValue());
	}

	@Test
	public void names()
	{
		assertTrue(Names.same("Iron\u00A0Bob", "iron_bob"));
		assertTrue(Names.same("<img=2>Iron-Bob", "Iron Bob"));
	}

	@Test
	public void webhookMustBeDiscord()
	{
		assertNull(DiscordSender.webhook(""));
		assertNull(DiscordSender.webhook("https://example.com/api/webhooks/1/a"));
		assertNull(DiscordSender.webhook("https://evildiscord.com/api/webhooks/1/a"));
		assertNull(DiscordSender.webhook("http://discord.com/api/webhooks/1/a"));
		assertEquals("https://discord.com/api/webhooks/1/a?wait=true",
			DiscordSender.webhook(" https://discord.com/api/webhooks/1/a ").toString());
	}
}
