package net.polysect.dropengine;

public final class ArithmeticExpression {
    private ArithmeticExpression() {
    }

    public static double evaluate(String expression) {
        return expression.isEmpty() ? 0.0 : new Parser(expression).parse();
    }

    private static final class Parser {
        private final String input;
        private int index;

        private Parser(String input) {
            this.input = input.replaceAll("\\s+", "");
            this.index = 0;
        }

        private double parse() {
            double value = parseExpression();
            if (index < input.length()) {
                throw new NumberFormatException("Unexpected trailing input at index " + index);
            }
            return value;
        }

        private double parseExpression() {
            double value = parseTerm();
            while (index < input.length()) {
                char operator = input.charAt(index);
                if (operator == '+') {
                    index++;
                    value += parseTerm();
                } else if (operator == '-') {
                    index++;
                    value -= parseTerm();
                } else {
                    break;
                }
            }
            return value;
        }

        private double parseTerm() {
            double value = parseUnary();
            while (index < input.length()) {
                char operator = input.charAt(index);
                if (operator == '*') {
                    index++;
                    value *= parseUnary();
                } else if (operator == '/') {
                    index++;
                    value /= parseUnary();
                } else {
                    break;
                }
            }
            return value;
        }

        private double parseUnary() {
            if (index < input.length() && input.charAt(index) == '-') {
                index++;
                return -parseUnary();
            }
            if (index < input.length() && input.charAt(index) == '+') {
                index++;
                return parseUnary();
            }
            return parsePrimary();
        }

        private double parsePrimary() {
            if (index < input.length() && input.charAt(index) == '(') {
                index++;
                double value = parseExpression();
                if (index >= input.length() || input.charAt(index) != ')') {
                    throw new NumberFormatException("Missing closing parenthesis");
                }
                index++;
                return value;
            }

            int start = index;
            while (index < input.length()) {
                char character = input.charAt(index);
                if ((character >= '0' && character <= '9') || character == '.') {
                    index++;
                    continue;
                }
                break;
            }

            if (start == index) {
                throw new NumberFormatException("Expected number at index " + index);
            }

            return Double.parseDouble(input.substring(start, index));
        }
    }

}
