package com.sanitysubmissions;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

/**
 * A drop or a time waiting for the user to check and send it. Two submissions are never equal, even
 * with the same contents, and the panel relies on that while the user edits them.
 */
@Getter
@Setter
@RequiredArgsConstructor
class Submission
{
	static final int MAX_VALUE = 9999;

	enum Type
	{
		DROP,
		PB
	}

	private final Type type;
	/** Boss, raid or activity it came from. For a time this is the name on the clan's boss list. */
	private final String source;
	private List<Teammate> team = new ArrayList<>();
	/** The team by the other way of telling, when the players nearby and the party differ. Null when there is no doubt. */
	@Nullable
	private List<Teammate> otherTeam;
	private boolean teamFromParty;
	private final long happenedAt = System.currentTimeMillis();
	private String note = "";

	// Drops
	private String item = "";
	private int value;
	private String recipient = "";
	private boolean bingo;
	/** The recipient's own kill count, or null when it is not known. */
	@Nullable
	private volatile KillCounts.KillCount killCount;

	// Times
	private String time = "";
	private boolean newPersonalBest;
	/** Team size stated by the game, or 0 when it has to be counted from the team list. */
	private int statedTeamSize;

	/** Written by the screenshot thread, read when sending. */
	@Nullable
	private volatile Screenshot screenshot;

	/** Switches between the players nearby and the party. Ticks are kept for when the user switches back. */
	void switchTeam()
	{
		List<Teammate> previous = team;
		team = otherTeam;
		otherTeam = previous;
		teamFromParty = !teamFromParty;
	}

	/** Everyone the plugin noticed in the game, ticked or not. Without the players the user typed in. */
	List<Teammate> seenInGame()
	{
		return (teamFromParty ? otherTeam : team).stream()
			.filter(t -> t.getSeen() != Teammate.Seen.ADDED).collect(Collectors.toList());
	}

	int teamSize()
	{
		return (int) team.stream().filter(Teammate::isIncluded).count();
	}

	int clannies()
	{
		return (int) team.stream().filter(t -> t.isIncluded() && t.isClan()).count();
	}

	int nonClannies()
	{
		return teamSize() - clannies();
	}

	int scale()
	{
		return statedTeamSize > 0 ? statedTeamSize : teamSize();
	}

	String teamNames()
	{
		return team.stream().filter(Teammate::isIncluded).map(Teammate::getName).collect(Collectors.joining(", "));
	}

	String nonClanNames()
	{
		return team.stream().filter(t -> t.isIncluded() && !t.isClan()).map(Teammate::getName)
			.collect(Collectors.joining(", "));
	}

	/** What still has to be fixed before this can be sent, or null when it is ready. */
	@Nullable
	String problem()
	{
		if (screenshot == null)
		{
			return "No screenshot yet";
		}
		if (type == Type.PB)
		{
			return teamSize() == scale() ? null
				: "It was a " + scale() + "-man, but " + teamSize() + " players are ticked";
		}
		if (item.trim().isEmpty())
		{
			return "Fill in the item name";
		}
		if (team.stream().noneMatch(t -> t.isIncluded() && Names.same(t.getName(), recipient)))
		{
			return recipient + " got the drop, so they must be ticked";
		}
		return null;
	}
}
