package com.sanitysubmissions;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import lombok.Value;

/** The clan's list of items with a pinned value. */
class DropCatalog
{
	@Value
	static class Entry
	{
		String name;
		int value;
	}

	private final Map<String, Entry> entries = new ConcurrentHashMap<>();

	DropCatalog()
	{
		try (InputStream in = DropCatalog.class.getResourceAsStream("drops.txt");
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = reader.readLine()) != null)
			{
				if (line.isEmpty() || line.startsWith("#"))
				{
					continue;
				}
				String[] parts = line.split("\\|");
				Entry entry = new Entry(parts[0].trim(), Integer.parseInt(parts[1].trim()));
				entries.put(key(entry.name), entry);
				if (parts.length > 2)
				{
					for (String alias : parts[2].split(";"))
					{
						entries.put(key(alias), entry);
					}
				}
			}
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	/** Takes over names and values from the website, including for the aliases of a known item. */
	void update(List<Entry> fromWebsite)
	{
		for (Entry updated : fromWebsite)
		{
			if (updated.name == null || updated.name.trim().isEmpty() || updated.value <= 0)
			{
				continue;
			}
			String key = key(updated.name);
			Entry old = entries.put(key, updated);
			if (old != null)
			{
				entries.replaceAll((k, entry) -> entry.equals(old) ? updated : entry);
			}
		}
	}

	@Nullable
	Entry find(String itemName)
	{
		return itemName == null ? null : entries.get(key(itemName));
	}

	/** "Scythe of Vitur (uncharged)" and "scythe of vitur" are the same drop. */
	static String key(String name)
	{
		return name.toLowerCase(Locale.ROOT)
			.replace("(uncharged)", "")
			.replace("'", "")
			.replace("\u2019", "")
			.replaceAll("\\s+", " ")
			.trim();
	}
}
