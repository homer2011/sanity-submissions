package com.sanitysubmissions;

import com.google.common.collect.ImmutableMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.util.Text;

/**
 * Turns the game's completion messages into a {@link Completion}. The time and the kill count
 * arrive as separate messages, in either order, so one is held until the other turns up.
 */
class CompletionParser
{
	private static final String TIME = "(?<time>\\d+(?::\\d{2}){1,2}(?:\\.\\d{1,2})?)";

	private static final Pattern COX_TIME = Pattern.compile(
		"Congratulations - your raid is complete!.*?Team size: (?<size>Solo|\\d+)(?<open>\\+|-\\d+)?(?: players?)? Duration: " + TIME);
	// Both raids print a challenge and a total time. Clan rule: ToB counts the challenge time, ToA the total.
	private static final Pattern RAID_TIME = Pattern.compile(
		"(?:(?<tob>Theatre of Blood)(?:: \\w+ Mode)?(?: challenge)?|Tombs of Amascut(?:: \\w+ Mode)? total) completion time: " + TIME);
	private static final Pattern TFA_TIME = Pattern.compile(
		"The Fractured Archive: Total completion time: " + TIME);
	private static final Pattern BOSS_TIME = Pattern.compile("(?i)duration: " + TIME);
	private static final Pattern ROOM_TIME = Pattern.compile("^(?:Wave '|Challenge complete: )");
	private static final Pattern KILL_COUNT = Pattern.compile(
		"^Your (?:completion count for |completed )?(?<boss>.+?)(?: (?:kill|completion|success))?(?: count)? is: ?[\\d,]+");

	/** Game name to the name in the clan's boss list. Anything missing here is not a clan PB. */
	private static final Map<String, String> CLAN_BOSSES = ImmutableMap.<String, String>builder()
		.put("Chambers of Xeric", "Chambers of Xeric")
		.put("Chambers of Xeric Challenge Mode", "Chambers of Xeric (Challenge Mode)")
		.put("Theatre of Blood", "Theatre of Blood")
		.put("Theatre of Blood: Hard Mode", "Theatre of Blood (Hard Mode)")
		.put("Tombs of Amascut", "Tombs of Amascut")
		.put("Tombs of Amascut: Expert Mode", "Tombs of Amascut")
		.put("Fractured Archive", "The Fractured Archives")
		.put("Corrupted Gauntlet", "Corrupted Gauntlet")
		.put("Sol Heredit", "Fortis Colosseum")
		.put("TzKal-Zuk", "TzKal-Zuk")
		.put("TzTok-Jad", "TzTok-Jad")
		.put("TzHaar-Ket-Rak's Sixth Challenge", "6 Jads")
		.build();

	/** Raid messages name their raid, so they can safely wait longer for the other half. */
	private static final int RAID_WAIT_TICKS = 100;
	private static final int BOSS_WAIT_TICKS = 5;

	private String time;
	private Raid timeRaid;
	private int timeTeamSize;
	private boolean timeIsPb;
	private int timeTick;

	private String killedBoss;
	private int killTick;

	Optional<Completion> onMessage(String rawMessage, int tick)
	{
		String message = plain(rawMessage);
		if (readTime(message, tick) || readKill(message, tick))
		{
			return combine();
		}
		return Optional.empty();
	}

	void reset()
	{
		time = null;
		killedBoss = null;
	}

	private boolean readTime(String message, int tick)
	{
		Matcher cox = COX_TIME.matcher(message);
		if (cox.find())
		{
			String size = cox.group("size");
			// "11-15 players" is only a range, so the size has to come from the player list
			int teamSize = cox.group("open") != null ? 0 : size.equals("Solo") ? 1 : Integer.parseInt(size);
			setTime(cox, message, Raid.COX, teamSize, tick);
			return true;
		}

		Matcher raid = RAID_TIME.matcher(message);
		if (raid.find())
		{
			setTime(raid, message, raid.group("tob") != null ? Raid.TOB : Raid.TOA, 0, tick);
			return true;
		}

		Matcher archive = TFA_TIME.matcher(message);
		if (archive.find())
		{
			setTime(archive, message, Raid.TFA, 0, tick);
			return true;
		}

		Matcher boss = BOSS_TIME.matcher(message);
		if (boss.find() && !ROOM_TIME.matcher(message).find())
		{
			setTime(boss, message, null, 1, tick);
			return true;
		}
		return false;
	}

	private void setTime(Matcher matcher, String message, Raid raid, int teamSize, int tick)
	{
		time = formatTime(matcher.group("time"));
		timeRaid = raid;
		timeTeamSize = teamSize;
		timeIsPb = message.startsWith("(new personal best)", matcher.end("time") + 1);
		timeTick = tick;
	}

	private boolean readKill(String message, int tick)
	{
		Matcher matcher = KILL_COUNT.matcher(message);
		if (!message.contains(" count") || !matcher.find())
		{
			return false;
		}
		killedBoss = matcher.group("boss");
		killTick = tick;
		return true;
	}

	private Optional<Completion> combine()
	{
		if (time == null || killedBoss == null)
		{
			return Optional.empty();
		}

		Raid killedRaid = Raid.in(killedBoss);
		int wait = timeRaid != null ? RAID_WAIT_TICKS : BOSS_WAIT_TICKS;
		if (killedRaid != timeRaid || Math.abs(killTick - timeTick) > wait)
		{
			// The two halves belong to different fights: keep only the newer one
			if (killTick > timeTick)
			{
				time = null;
			}
			else
			{
				killedBoss = null;
			}
			return Optional.empty();
		}

		String clanBoss = CLAN_BOSSES.get(killedBoss);
		Completion completion = clanBoss == null ? null
			: new Completion(clanBoss, killedRaid, time, timeTeamSize, timeIsPb);
		reset();
		return Optional.ofNullable(completion);
	}

	/** Tags removed and every line break or double space turned into one space. */
	static String plain(String message)
	{
		return Text.removeTags(message.replace("<br>", " ")).replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
	}

	/** Converts "12:45", "12:45.6" or "1:02:45.60" to minutes:seconds.hundredths. */
	static String formatTime(String gameTime)
	{
		String[] clockAndFraction = gameTime.split("\\.");
		String[] clock = clockAndFraction[0].split(":");
		int minutes = Integer.parseInt(clock[clock.length - 2]);
		if (clock.length == 3)
		{
			minutes += Integer.parseInt(clock[0]) * 60;
		}
		String fraction = clockAndFraction.length > 1 ? clockAndFraction[1] : "";
		return String.format("%02d:%s.%s", minutes, clock[clock.length - 1], (fraction + "00").substring(0, 2));
	}
}
