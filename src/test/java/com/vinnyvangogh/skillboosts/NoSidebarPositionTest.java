package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;

/** RuneLite's drag order is the only sidebar control; the old setting must not return. */
public class NoSidebarPositionTest
{
	private static String read(String name) throws IOException
	{
		return new String(Files.readAllBytes(
			Paths.get("src", "main", "java", "com", "vinnyvangogh", "skillboosts", name)),
			StandardCharsets.UTF_8);
	}

	@Test
	public void configHasNoSidebarPositionKey() throws IOException
	{
		assertFalse(read("SkillBoostsConfig.java").contains("sidebarPosition"));
	}

	@Test
	public void pluginNeverRebuildsNavButtonOnConfigChange() throws IOException
	{
		String plugin = read("SkillBoostsPlugin.java");
		assertFalse(plugin.contains("sidebarPosition"));
		assertFalse(plugin.contains("rebuildNav"));
	}
}
