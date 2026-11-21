package com.vinnyvangogh.skillboosts;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Item-name handling: boosts are matched by name, doses ignored. */
final class Names
{
	private static final Pattern DOSE = Pattern.compile("\\((\\d+)\\)\\s*$");

	private Names()
	{
	}

	/** Lower case, trailing "(4)" dose suffix removed, whitespace collapsed. */
	static String normalize(String name)
	{
		if (name == null)
		{
			return "";
		}
		String n = DOSE.matcher(name.trim()).replaceFirst("");
		return n.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	/** The dose count in "Super attack(3)", or 1 when the name carries none. */
	static int doses(String name)
	{
		if (name == null)
		{
			return 1;
		}
		Matcher m = DOSE.matcher(name.trim());
		return m.find() ? Integer.parseInt(m.group(1)) : 1;
	}
}
