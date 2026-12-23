package damp.ekeko.gui;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.widgets.Display;

/** The little that the REPL view has to know about the syntax of Clojure. */
class ClojureSyntax {

	private static final String OPENING = "([{";
	private static final String CLOSING = ")]}";

	private enum Kind { OPEN, CLOSE, CALLED, KEYWORD, STRING, COMMENT, OTHER }

	private static class Token {
		final Kind kind;
		final int start;
		final int end;
		final boolean terminated;

		Token(Kind kind, int start, int end, boolean terminated) {
			this.kind = kind;
			this.start = start;
			this.end = end;
			this.terminated = terminated;
		}
	}

	private static boolean isDelimiter(char c) {
		return Character.isWhitespace(c) || c == ',' || c == '"' || c == ';' || OPENING.indexOf(c) >= 0
				|| CLOSING.indexOf(c) >= 0;
	}

	private static List<Token> tokenize(String code) {
		List<Token> tokens = new ArrayList<Token>();
		boolean afterParenthesis = false;
		int i = 0;
		while (i < code.length()) {
			char c = code.charAt(i);
			int start = i;
			if (Character.isWhitespace(c) || c == ',') {
				i++;
				continue;
			}
			if (c == ';') {
				while (i < code.length() && code.charAt(i) != '\n')
					i++;
				tokens.add(new Token(Kind.COMMENT, start, i, true));
				continue;
			}
			if (c == '"') {
				i++;
				while (i < code.length() && code.charAt(i) != '"')
					i += code.charAt(i) == '\\' ? 2 : 1;
				boolean terminated = i < code.length();
				i = Math.min(i + 1, code.length());
				tokens.add(new Token(Kind.STRING, start, i, terminated));
			} else if (OPENING.indexOf(c) >= 0) {
				i++;
				tokens.add(new Token(Kind.OPEN, start, i, true));
				afterParenthesis = c == '(';
				continue;
			} else if (CLOSING.indexOf(c) >= 0) {
				i++;
				tokens.add(new Token(Kind.CLOSE, start, i, true));
			} else {
				// A character literal, such as \( or \", includes whatever follows the backslash.
				i += c == '\\' ? 2 : 1;
				i = Math.min(i, code.length());
				while (i < code.length() && !isDelimiter(code.charAt(i)))
					i++;
				Kind kind = c == ':' ? Kind.KEYWORD : afterParenthesis ? Kind.CALLED : Kind.OTHER;
				tokens.add(new Token(kind, start, i, true));
			}
			afterParenthesis = false;
		}
		return tokens;
	}

	/** Whether all brackets and strings are closed (or too many are, which evaluation will report). */
	static boolean isComplete(String code) {
		int depth = 0;
		boolean any = false;
		for (Token token : tokenize(code)) {
			if (!token.terminated)
				return false;
			if (token.kind == Kind.OPEN)
				depth++;
			else if (token.kind == Kind.CLOSE)
				depth--;
			any |= token.kind != Kind.COMMENT;
		}
		return any && depth <= 0;
	}

	/** Colours for code that is shown from the given offset on. */
	static StyleRange[] highlight(String code, int offset) {
		Display display = Display.getCurrent();
		List<StyleRange> ranges = new ArrayList<StyleRange>();
		for (Token token : tokenize(code)) {
			Color color;
			switch (token.kind) {
			case OPEN:
			case CLOSE:
				color = new Color(display, 176, 128, 64);
				break;
			case CALLED:
				color = new Color(display, 127, 0, 85);
				break;
			case KEYWORD:
				color = new Color(display, 0, 0, 255);
				break;
			case STRING:
				color = new Color(display, 42, 0, 255);
				break;
			case COMMENT:
				color = new Color(display, 63, 127, 95);
				break;
			default:
				continue;
			}
			ranges.add(new StyleRange(offset + token.start, token.end - token.start, color, null));
		}
		return ranges.toArray(new StyleRange[ranges.size()]);
	}
}
