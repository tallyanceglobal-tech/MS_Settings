package com.deviris.mssettings.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class RtfDocument {

	public static final int PAGE_WIDTH = 10466;
	private static final String DARK = "\\red30\\green64\\blue175";
	private static final String WHITE = "\\red255\\green255\\blue255";
	private static final String LIGHT = "\\red238\\green242\\blue255";
	private static final String GREY = "\\red100\\green116\\blue139";
	private static final String YELLOW = "\\red254\\green243\\blue199";

	public static final int SHADE_DARK = 1;
	public static final int SHADE_LIGHT = 3;
	public static final int SHADE_YELLOW = 5;

	private final StringBuilder body = new StringBuilder();
	private final boolean landscape;

	public RtfDocument() {
		this(false);
	}

	public RtfDocument(boolean landscape) {
		this.landscape = landscape;
	}

	public record Cell(String text, int width, boolean strong, char align, int shade, int size) {

		public static Cell of(String text, int width) {
			return new Cell(text, width, false, 'l', 0, 0);
		}

		public Cell bold() {
			return new Cell(text, width, true, align, shade, size);
		}

		public Cell right() {
			return new Cell(text, width, strong, 'r', shade, size);
		}

		public Cell center() {
			return new Cell(text, width, strong, 'c', shade, size);
		}

		public Cell shade(int value) {
			return new Cell(text, width, strong, align, value, size);
		}

		public Cell size(int value) {
			return new Cell(text, width, strong, align, shade, value);
		}
	}

	public int width() {
		return landscape ? 15398 : PAGE_WIDTH;
	}

	public RtfDocument heading(String text, int halfPoints, char align) {
		body.append("\\pard\\sa120").append(alignment(align)).append("\\b\\fs").append(halfPoints).append(' ')
				.append(escape(text)).append("\\b0\\fs20\\par\n");
		return this;
	}

	public RtfDocument coloredHeading(String text, int halfPoints, char align) {
		body.append("\\pard\\sa80").append(alignment(align)).append("\\cf1\\b\\fs").append(halfPoints).append(' ')
				.append(escape(text)).append("\\b0\\cf0\\fs20\\par\n");
		return this;
	}

	public RtfDocument paragraph(String text) {
		return paragraph(text, 'l', false, 20);
	}

	public RtfDocument paragraph(String text, char align, boolean bold, int halfPoints) {
		body.append("\\pard\\sa80").append(alignment(align)).append("\\fs").append(halfPoints)
				.append(bold ? "\\b " : " ").append(escape(text)).append(bold ? "\\b0" : "").append("\\fs20\\par\n");
		return this;
	}

	public RtfDocument muted(String text, char align) {
		body.append("\\pard\\sa60").append(alignment(align)).append("\\cf4\\fs18 ").append(escape(text))
				.append("\\cf0\\fs20\\par\n");
		return this;
	}

	public RtfDocument space() {
		body.append("\\pard\\sa60\\fs12\\par\\fs20\n");
		return this;
	}

	public RtfDocument row(List<Cell> cells) {
		return row(cells, true);
	}

	public RtfDocument row(List<Cell> cells, boolean borders) {
		body.append("\\trowd\\trgaph70\\trleft0\\trqc");
		int edge = 0;
		for (Cell cell : cells) {
			edge += cell.width();
			if (borders) {
				body.append("\\clbrdrt\\brdrs\\brdrw10\\brdrcf4\\clbrdrl\\brdrs\\brdrw10\\brdrcf4")
						.append("\\clbrdrb\\brdrs\\brdrw10\\brdrcf4\\clbrdrr\\brdrs\\brdrw10\\brdrcf4");
			}
			if (cell.shade() > 0) {
				body.append("\\clcbpat").append(cell.shade());
			}
			body.append("\\clvertalc\\cellx").append(edge);
		}
		body.append('\n');
		for (Cell cell : cells) {
			body.append("\\pard\\intbl").append(alignment(cell.align()));
			if (cell.shade() == SHADE_DARK) {
				body.append("\\cf2");
			}
			body.append("\\fs").append(cell.size() > 0 ? cell.size() : 18);
			body.append(cell.strong() ? "\\b " : " ");
			body.append(escape(cell.text()));
			body.append(cell.strong() ? "\\b0" : "");
			body.append("\\cf0\\cell\n");
		}
		body.append("\\row\n");
		return this;
	}

	public RtfDocument table(int[] widths, List<String> header, List<List<String>> rows, char[] aligns) {
		List<Cell> head = new ArrayList<>();
		for (int i = 0; i < widths.length; i++) {
			head.add(Cell.of(i < header.size() ? header.get(i) : "", widths[i]).bold().center().shade(SHADE_DARK));
		}
		row(head);
		for (List<String> values : rows) {
			List<Cell> cells = new ArrayList<>();
			for (int i = 0; i < widths.length; i++) {
				char align = aligns != null && i < aligns.length ? aligns[i] : 'l';
				cells.add(new Cell(i < values.size() ? values.get(i) : "", widths[i], false, align, 0, 0));
			}
			row(cells);
		}
		return this;
	}

	public RtfDocument pageBreak() {
		body.append("\\page\n");
		return this;
	}

	public byte[] bytes() {
		StringBuilder out = new StringBuilder();
		out.append("{\\rtf1\\ansi\\ansicpg1252\\deff0\\uc1");
		out.append("{\\fonttbl{\\f0\\fswiss\\fcharset0 Arial;}}");
		out.append("{\\colortbl;").append(DARK).append(';').append(WHITE).append(';').append(LIGHT).append(';')
				.append(GREY).append(';').append(YELLOW).append(";}\n");
		if (landscape) {
			out.append("\\paperw16838\\paperh11906\\landscape");
		} else {
			out.append("\\paperw11906\\paperh16838");
		}
		out.append("\\margl720\\margr720\\margt720\\margb720\\f0\\fs20\n");
		out.append(body);
		out.append("}");
		return out.toString().getBytes(StandardCharsets.US_ASCII);
	}

	public static int[] split(int total, int... parts) {
		int sum = 0;
		for (int part : parts) {
			sum += part;
		}
		int[] widths = new int[parts.length];
		int used = 0;
		for (int i = 0; i < parts.length; i++) {
			widths[i] = i == parts.length - 1 ? total - used : Math.round((float) total * parts[i] / sum);
			used += widths[i];
		}
		return widths;
	}

	static String escape(String raw) {
		if (raw == null) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c == '\\' || c == '{' || c == '}') {
				out.append('\\').append(c);
			} else if (c == '\n') {
				out.append("\\line ");
			} else if (c == '\r') {
				continue;
			} else if (c < 128) {
				out.append(c);
			} else {
				out.append("\\u").append((int) (short) c).append('?');
			}
		}
		return out.toString();
	}

	private static String alignment(char align) {
		return switch (align) {
			case 'r' -> "\\qr";
			case 'c' -> "\\qc";
			case 'j' -> "\\qj";
			default -> "\\ql";
		};
	}
}
