package com.sbrat.util;

/**
 * Small calculator for /sbrat calc. Supports + - * / % ^, parentheses,
 * and k/m/b/t suffixes (e.g. "1.5m * 64 - 20k").
 */
public final class Calc {
	private final String input;
	private int pos;

	private Calc(String input) {
		this.input = input.replace(",", "").replace(" ", "").toLowerCase(java.util.Locale.ROOT);
	}

	/**
	 * Longest expression accepted. The parser is recursive, so this also caps how deep "((((..." or "----..."
	 * can nest: no input can overflow the stack and crash the game.
	 */
	public static final int MAX_LENGTH = 256;

	public static double eval(String expression) {
		if (expression == null || expression.length() > MAX_LENGTH) throw new IllegalArgumentException("Expression too long");
		Calc calc = new Calc(expression);
		double value = calc.expression();
		if (calc.pos < calc.input.length()) {
			throw new IllegalArgumentException("Unexpected '" + calc.input.charAt(calc.pos) + "'");
		}
		return value;
	}

	private double expression() {
		double value = term();
		while (pos < input.length()) {
			char c = input.charAt(pos);
			if (c == '+') { pos++; value += term(); }
			else if (c == '-') { pos++; value -= term(); }
			else break;
		}
		return value;
	}

	private double term() {
		double value = power();
		while (pos < input.length()) {
			char c = input.charAt(pos);
			if (c == '*' || c == 'x') { pos++; value *= power(); }
			else if (c == '/') { pos++; value /= power(); }
			else if (c == '%') { pos++; value %= power(); }
			else break;
		}
		return value;
	}

	private double power() {
		double base = unary();
		if (pos < input.length() && input.charAt(pos) == '^') {
			pos++;
			return Math.pow(base, power());
		}
		return base;
	}

	private double unary() {
		if (pos < input.length() && input.charAt(pos) == '-') {
			pos++;
			return -unary();
		}
		if (pos < input.length() && input.charAt(pos) == '+') {
			pos++;
			return unary();
		}
		return atom();
	}

	private double atom() {
		if (pos >= input.length()) throw new IllegalArgumentException("Expression ended early");
		char c = input.charAt(pos);
		if (c == '(') {
			pos++;
			double v = expression();
			if (pos >= input.length() || input.charAt(pos) != ')') throw new IllegalArgumentException("Missing )");
			pos++;
			return suffix(v);
		}
		int start = pos;
		while (pos < input.length() && (Character.isDigit(input.charAt(pos)) || input.charAt(pos) == '.')) pos++;
		if (start == pos) throw new IllegalArgumentException("Expected a number at '" + c + "'");
		return suffix(Double.parseDouble(input.substring(start, pos)));
	}

	private double suffix(double v) {
		if (pos < input.length()) {
			switch (input.charAt(pos)) {
				case 'k' -> { pos++; return v * 1e3; }
				case 'm' -> { pos++; return v * 1e6; }
				case 'b' -> { pos++; return v * 1e9; }
				case 't' -> { pos++; return v * 1e12; }
				default -> { }
			}
		}
		return v;
	}
}
