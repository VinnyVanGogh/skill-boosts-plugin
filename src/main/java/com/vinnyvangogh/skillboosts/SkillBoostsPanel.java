package com.vinnyvangogh.skillboosts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * The sidebar panel: filters on top, one card per (boost, skill) below.
 * Reads the latest evaluated rows and computes nothing about the game itself.
 * Every method runs on the Swing thread. All rendered text is plain ASCII.
 */
final class SkillBoostsPanel extends PluginPanel
{
	static final String ALL_SKILLS = "All skills";
	static final String ANY_BOOST = "Any boost";
	/** Text width inside a card; the sidebar is 225px wide with padding and an icon. */
	static final int TEXT_WIDTH = 120;
	/** Width of the sidebar content area: 225px minus the 10px padding either side. */
	static final int CONTENT_WIDTH = 205;

	private static final String[] MIN_BOOST_CHOICES = {
		ANY_BOOST, "+1", "+2", "+3", "+4", "+5", "+6", "+8", "+10", "+12", "+15", "+20"
	};
	private static final Pattern QUERY_BOOST = Pattern.compile("(?:^|\\s)\\+(\\d+)(?=\\s|$)");

	private final ItemManager itemManager;
	private final JComboBox<String> skillBox = new JComboBox<>();
	private final JComboBox<StatusFilter> statusBox = new JComboBox<>(StatusFilter.values());
	private final JComboBox<String> minBoostBox = new JComboBox<>(MIN_BOOST_CHOICES);
	private final JTextField search = new JTextField();
	private final JPanel list = new JPanel();
	private final JLabel note = new JLabel();

	private List<BoostRow> rows = Collections.emptyList();
	private Map<String, Integer> icons = Collections.emptyMap();
	private boolean loggedIn;

	SkillBoostsPanel(ItemManager itemManager, List<String> skills)
	{
		this.itemManager = itemManager;
		setLayout(new BorderLayout(0, 6));

		skillBox.addItem(ALL_SKILLS);
		for (String skill : skills)
		{
			skillBox.addItem(BoostEvaluator.title(skill));
		}
		skillBox.setToolTipText("Show one skill's boosts");
		statusBox.setToolTipText("Have: in bank, inventory or worn. Can make: you hold every ingredient and level. Can obtain: a shop, drop, spawn or random event gives it. Missing: neither held nor makeable.");
		minBoostBox.setEditable(true);
		minBoostBox.setToolTipText("Minimum boost needed (pick or type e.g. +3)");
		search.setToolTipText("Search boost, item, skill, or +N (e.g. +3)");

		JPanel filters = new JPanel(new GridLayout(0, 1, 0, 4));
		filters.add(search);
		filters.add(skillBox);
		filters.add(statusBox);
		filters.add(minBoostBox);

		note.setFont(FontManager.getRunescapeSmallFont());
		note.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		JPanel top = new JPanel(new BorderLayout(0, 4));
		top.add(filters, BorderLayout.NORTH);
		top.add(note, BorderLayout.SOUTH);

		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		add(top, BorderLayout.NORTH);
		add(list, BorderLayout.CENTER);

		skillBox.addActionListener(e -> refresh());
		statusBox.addActionListener(e -> refresh());
		minBoostBox.addActionListener(e -> refresh());
		DocumentListener onEdit = new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				refresh();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				refresh();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				refresh();
			}
		};
		search.getDocument().addDocumentListener(onEdit);
		if (minBoostBox.getEditor().getEditorComponent() instanceof JTextField)
		{
			((JTextField) minBoostBox.getEditor().getEditorComponent()).getDocument().addDocumentListener(onEdit);
		}
	}

	void update(List<BoostRow> rows, Map<String, Integer> icons, boolean loggedIn)
	{
		this.rows = rows;
		this.icons = icons;
		this.loggedIn = loggedIn;
		refresh();
	}

	/** Parses "+3" or "3" to 3; returns 0 for "Any boost", blank or non-numeric input. */
	static int parseMinBoost(String text)
	{
		if (text == null)
		{
			return 0;
		}
		String trimmed = text.trim();
		if (trimmed.isEmpty() || ANY_BOOST.equalsIgnoreCase(trimmed))
		{
			return 0;
		}
		if (trimmed.startsWith("+"))
		{
			trimmed = trimmed.substring(1).trim();
		}
		try
		{
			int value = Integer.parseInt(trimmed);
			return value > 0 ? value : 0;
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	/** Extracts any standalone "+N" boost requirement from a search query, or 0 if none. */
	static int queryMinBoost(String query)
	{
		if (query == null)
		{
			return 0;
		}
		Matcher m = QUERY_BOOST.matcher(query);
		int best = 0;
		while (m.find())
		{
			try
			{
				int v = Integer.parseInt(m.group(1));
				if (v > best)
				{
					best = v;
				}
			}
			catch (NumberFormatException ignored)
			{
				// Ignore out-of-range integer literals.
			}
		}
		return best;
	}

	private static String stripQueryBoost(String query)
	{
		if (query == null)
		{
			return "";
		}
		return QUERY_BOOST.matcher(query).replaceAll(" ").trim();
	}

	/** Whether a row passes the panel's three filters. Pure, so it is tested without Swing. */
	static boolean matches(BoostRow row, String skillChoice, StatusFilter status, String query)
	{
		if (!ALL_SKILLS.equals(skillChoice) && !row.skill.equalsIgnoreCase(skillChoice))
		{
			return false;
		}
		if (!status.accepts(row))
		{
			return false;
		}
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty())
		{
			return true;
		}
		if (row.boost.name.toLowerCase(Locale.ROOT).contains(q) || row.skill.toLowerCase(Locale.ROOT).contains(q))
		{
			return true;
		}
		for (String item : row.boost.items)
		{
			if (item.toLowerCase(Locale.ROOT).contains(q))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Filters rows by skill, status, text query and minimum needed boost (+N).
	 * When a minimum boost is active, sorts smallest sufficient boost first.
	 */
	static List<BoostRow> filterAndSort(List<BoostRow> rows, String skillChoice, StatusFilter status,
		String query, int minBoost)
	{
		int effectiveMin = Math.max(Math.max(0, minBoost), queryMinBoost(query));
		String textQuery = effectiveMin > 0 ? stripQueryBoost(query) : query;
		List<BoostRow> shown = new ArrayList<>();
		for (BoostRow r : rows)
		{
			if (matches(r, skillChoice, status, textQuery) && (effectiveMin == 0 || r.amount >= effectiveMin))
			{
				shown.add(r);
			}
		}
		if (effectiveMin > 0)
		{
			shown.sort(Comparator.comparing((BoostRow r) -> r.skill)
				.thenComparingInt(r -> r.amount)
				.thenComparing(r -> r.random)
				.thenComparing(r -> r.status)
				.thenComparing(r -> r.boost.name));
		}
		return shown;
	}

	/** Plain ASCII line shown when no boost matches a +N needed-boost search. */
	static String emptyMessage(String skillChoice, int minBoost)
	{
		if (minBoost > 0)
		{
			if (skillChoice == null || ALL_SKILLS.equals(skillChoice))
			{
				return "No boost gives +" + minBoost + ".";
			}
			return "No boost gives +" + minBoost + " for " + skillChoice + ".";
		}
		return "No matching boosts.";
	}

	/** Plain ASCII boost line showing amount, skill and resulting level, with no Unicode arrow. */
	static String boostLine(BoostRow r)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(BoostMath.signed(r.amount))
			.append(' ')
			.append(BoostEvaluator.title(r.skill))
			.append(" (to ")
			.append(r.levelAfter);
		if (r.random)
		{
			sb.append(", random");
		}
		if (r.invisible)
		{
			sb.append(", invisible");
		}
		sb.append(')');
		return sb.toString();
	}

	/** The four required detail lines for a boost, or "unknown" when unverified. */
	static List<String> detailLines(BoostData.Boost boost)
	{
		if (boost.details == null || !boost.details.verified)
		{
			return Arrays.asList(
				"Make: unknown",
				"Requires: unknown",
				"Where: unknown",
				"How: unknown"
			);
		}
		return Arrays.asList(
			"Make: " + boost.details.make,
			"Requires: " + boost.details.requires,
			"Where: " + boost.details.where,
			"How: " + boost.details.how
		);
	}

	/** Plain ASCII HTML tooltip with boost summary and the four acquisition details. */
	static String cardTooltip(BoostRow r)
	{
		StringBuilder sb = new StringBuilder("<html>");
		sb.append(escape(r.boost.name)).append("<br>").append(escape(boostLine(r)));
		for (String detail : detailLines(r.boost))
		{
			sb.append("<br>").append(escape(detail));
		}
		sb.append("</html>");
		return sb.toString();
	}

	private int selectedMinBoost()
	{
		Object item = minBoostBox.isEditable()
			? minBoostBox.getEditor().getItem()
			: minBoostBox.getSelectedItem();
		return parseMinBoost(item == null ? "" : String.valueOf(item));
	}

	private void refresh()
	{
		String skill = (String) skillBox.getSelectedItem();
		StatusFilter status = (StatusFilter) statusBox.getSelectedItem();
		String query = search.getText();
		int effectiveMin = Math.max(selectedMinBoost(), queryMinBoost(query));
		List<BoostRow> shown = filterAndSort(rows, skill, status, query, effectiveMin);

		note.setText(wrapped(loggedIn
			? shown.size() + " boosts. Bank is remembered from your last visit."
			: "Log in to see your levels and items.", CONTENT_WIDTH));
		list.removeAll();
		if (shown.isEmpty() && effectiveMin > 0)
		{
			list.add(line(emptyMessage(skill, effectiveMin), ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		else
		{
			String lastSkill = null;
			boolean expandDetails = effectiveMin > 0;
			for (BoostRow r : shown)
			{
				if (ALL_SKILLS.equals(skill) && !r.skill.equals(lastSkill))
				{
					list.add(header(BoostEvaluator.title(r.skill)));
					lastSkill = r.skill;
				}
				list.add(card(r, expandDetails));
				list.add(spacer());
			}
		}
		list.revalidate();
		list.repaint();
	}

	private static JLabel header(String text)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(ColorScheme.BRAND_ORANGE);
		label.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 0));
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	private static JPanel spacer()
	{
		JPanel p = new JPanel();
		p.setPreferredSize(new Dimension(1, 4));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 4));
		p.setOpaque(false);
		return p;
	}

	private JPanel card(BoostRow r, boolean expandDetails)
	{
		JPanel card = new JPanel(new BorderLayout(6, 0));
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		card.setAlignmentX(LEFT_ALIGNMENT);
		card.setToolTipText(cardTooltip(r));

		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(36, 32));
		Integer id = icons.get(r.boost.id);
		if (id != null && id > 0)
		{
			AsyncBufferedImage image = itemManager.getImage(id);
			image.addTo(icon);
		}
		icon.setVerticalAlignment(JLabel.TOP);
		card.add(icon, BorderLayout.WEST);

		JPanel text = new JPanel();
		text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
		text.setOpaque(false);
		text.add(line(r.boost.name, Color.WHITE, true));
		text.add(line(statusText(r), statusColor(r.status), false));
		if (r.obtainable)
		{
			text.add(line(obtainText(r.sources), ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		text.add(line(boostLine(r), Color.WHITE, false));
		if (!r.drawbacks.isEmpty())
		{
			text.add(line("Costs " + String.join(", ", r.drawbacks), ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		for (String why : r.unmet)
		{
			text.add(line("Needs " + why, ColorScheme.PROGRESS_ERROR_COLOR, false));
		}
		for (String why : r.missingIngredients)
		{
			text.add(line("Missing " + why, ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		if (!r.unlocks.isEmpty())
		{
			text.add(line("Unlocks " + String.join("; ", r.unlocks), ColorScheme.BRAND_ORANGE, false));
		}
		if (r.boost.where != null)
		{
			text.add(line("Only in " + r.boost.where, ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		if (r.boost.note != null)
		{
			text.add(line(r.boost.note, ColorScheme.LIGHT_GRAY_COLOR, false));
		}

		JPanel detailsPanel = new JPanel();
		detailsPanel.setLayout(new BoxLayout(detailsPanel, BoxLayout.Y_AXIS));
		detailsPanel.setOpaque(false);
		detailsPanel.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
		for (String detail : detailLines(r.boost))
		{
			detailsPanel.add(line(detail, ColorScheme.LIGHT_GRAY_COLOR, false));
		}
		detailsPanel.setVisible(expandDetails);

		JButton toggle = new JButton(expandDetails ? "[-] Details" : "[+] Details");
		toggle.setFont(FontManager.getRunescapeSmallFont());
		toggle.setForeground(ColorScheme.BRAND_ORANGE);
		toggle.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
		toggle.setContentAreaFilled(false);
		toggle.setFocusPainted(false);
		toggle.setAlignmentX(LEFT_ALIGNMENT);
		toggle.addActionListener(e ->
		{
			boolean next = !detailsPanel.isVisible();
			detailsPanel.setVisible(next);
			toggle.setText(next ? "[-] Details" : "[+] Details");
			list.revalidate();
			list.repaint();
		});
		text.add(toggle);
		text.add(detailsPanel);

		card.add(text, BorderLayout.CENTER);
		return card;
	}

	/** "Can obtain: shop Blue Moon Inn; drop Hill Giant", at most three sources. */
	static String obtainText(List<BoostData.Obtain> sources)
	{
		List<String> parts = new ArrayList<>();
		for (BoostData.Obtain o : sources)
		{
			if (parts.size() == 3)
			{
				break;
			}
			parts.add(o.type.replace('_', ' ') + " " + o.where);
		}
		return "Can obtain: " + String.join("; ", parts);
	}

	static String statusText(BoostRow r)
	{
		switch (r.status)
		{
			case HAVE:
				return "Have: " + r.held + (r.boost.kind.equals("potion") || r.boost.kind.equals("brew") ? " doses" : "");
			case CAN_MAKE:
				return "Can make: up to " + r.makeable;
			case LOCKED:
				return "Locked";
			default:
				return "Can get";
		}
	}

	private static Color statusColor(Status status)
	{
		switch (status)
		{
			case HAVE:
				return ColorScheme.PROGRESS_COMPLETE_COLOR;
			case CAN_MAKE:
				return ColorScheme.PROGRESS_INPROGRESS_COLOR;
			case LOCKED:
				return ColorScheme.PROGRESS_ERROR_COLOR;
			default:
				return ColorScheme.LIGHT_GRAY_COLOR;
		}
	}

	private static JLabel line(String text, Color color, boolean bold)
	{
		JLabel label = new JLabel(wrapped(text, TEXT_WIDTH));
		label.setFont(bold ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	/** HTML that wraps at a fixed pixel width instead of running past the panel edge. */
	static String wrapped(String text, int width)
	{
		return "<html><div style='width:" + width + "px'>" + escape(text) + "</div></html>";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
