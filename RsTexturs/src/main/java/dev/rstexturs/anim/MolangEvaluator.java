package dev.rstexturs.anim;

import java.util.Locale;

public final class MolangEvaluator {
    private final String expr;
    private final int len;
    private int pos;
    private final double animTime;
    private final double animLength;

    private MolangEvaluator(String expr, double animTime, double animLength) {
        this.expr = expr;
        this.len = expr.length();
        this.pos = 0;
        this.animTime = animTime;
        this.animLength = animLength;
    }

    public static float eval(String expression, float animTimeSec, float animLengthSec) {
        if (expression != null && !expression.isBlank()) {
            String trimmed = expression.trim();

            try {
                return Float.parseFloat(trimmed);
            } catch (NumberFormatException var7) {
                try {
                    double result = new MolangEvaluator(trimmed, animTimeSec, animLengthSec).parseExpression();
                    return Double.isFinite(result) ? (float)result : 0.0F;
                } catch (Exception ignored) {
                    return 0.0F;
                }
            }
        } else {
            return 0.0F;
        }
    }

    private double parseExpression() {
        return this.parseTernary();
    }

    private double parseTernary() {
        double cond = this.parseOr();
        this.skipWs();
        if (this.match('?')) {
            double trueVal = this.parseTernary();
            this.skipWs();
            if (this.match(':')) {
                double falseVal = this.parseTernary();
                return cond != 0.0 ? trueVal : falseVal;
            } else {
                return cond != 0.0 ? trueVal : 0.0;
            }
        } else {
            return cond;
        }
    }

    private double parseOr() {
        double val = this.parseAnd();

        while (true) {
            this.skipWs();
            if (!this.matchStr("||")) {
                return val;
            }

            double rhs = this.parseAnd();
            val = val == 0.0 && rhs == 0.0 ? 0.0 : 1.0;
        }
    }

    private double parseAnd() {
        double val = this.parseEquality();

        while (true) {
            this.skipWs();
            if (!this.matchStr("&&")) {
                return val;
            }

            double rhs = this.parseEquality();
            val = val != 0.0 && rhs != 0.0 ? 1.0 : 0.0;
        }
    }

    private double parseEquality() {
        double val = this.parseComparison();

        while (true) {
            this.skipWs();
            if (this.matchStr("==")) {
                double rhs = this.parseComparison();
                val = Math.abs(val - rhs) < 1.0E-6 ? 1.0 : 0.0;
            } else {
                if (!this.matchStr("!=")) {
                    return val;
                }

                double rhs = this.parseComparison();
                val = Math.abs(val - rhs) >= 1.0E-6 ? 1.0 : 0.0;
            }
        }
    }

    private double parseComparison() {
        double val = this.parseAdditive();

        while (true) {
            this.skipWs();
            if (this.matchStr(">=")) {
                val = val >= this.parseAdditive() ? 1.0 : 0.0;
            } else if (this.matchStr("<=")) {
                val = val <= this.parseAdditive() ? 1.0 : 0.0;
            } else if (this.match('>')) {
                val = val > this.parseAdditive() ? 1.0 : 0.0;
            } else {
                if (!this.match('<')) {
                    return val;
                }

                val = val < this.parseAdditive() ? 1.0 : 0.0;
            }
        }
    }

    private double parseAdditive() {
        double val = this.parseMultiplicative();

        while (true) {
            this.skipWs();
            if (this.match('+')) {
                val += this.parseMultiplicative();
            } else {
                if (!this.match('-')) {
                    return val;
                }

                val -= this.parseMultiplicative();
            }
        }
    }

    private double parseMultiplicative() {
        double val = this.parseUnary();

        while (true) {
            this.skipWs();
            if (this.match('*')) {
                val *= this.parseUnary();
            } else if (this.match('/')) {
                double denom = this.parseUnary();
                val = Math.abs(denom) < 1.0E-12 ? 0.0 : val / denom;
            } else {
                if (!this.match('%')) {
                    return val;
                }

                double denom = this.parseUnary();
                val = Math.abs(denom) < 1.0E-12 ? 0.0 : val % denom;
            }
        }
    }

    private double parseUnary() {
        this.skipWs();
        if (this.match('-')) {
            return -this.parseUnary();
        } else if (this.match('+')) {
            return this.parseUnary();
        } else if (this.match('!')) {
            return this.parseUnary() == 0.0 ? 1.0 : 0.0;
        } else {
            return this.parsePrimary();
        }
    }

    private double parsePrimary() {
        this.skipWs();
        if (this.match('(')) {
            double val = this.parseExpression();
            this.skipWs();
            this.match(')');
            return val;
        } else if (this.pos >= this.len || !Character.isDigit(this.expr.charAt(this.pos)) && this.expr.charAt(this.pos) != '.') {
            return this.pos >= this.len || !Character.isLetter(this.expr.charAt(this.pos)) && this.expr.charAt(this.pos) != '_'
                ? 0.0
                : this.parseIdentifierOrCall();
        } else {
            return this.parseNumber();
        }
    }

    private double parseNumber() {
        int start = this.pos;

        while (this.pos < this.len) {
            char c = this.expr.charAt(this.pos);
            if (!Character.isDigit(c) && c != '.') {
                if (c != 'e' && c != 'E' || this.pos + 1 >= this.len) {
                    break;
                }

                this.pos++;
                if (this.expr.charAt(this.pos) == '+' || this.expr.charAt(this.pos) == '-') {
                    this.pos++;
                }
            } else {
                this.pos++;
            }
        }

        try {
            return Double.parseDouble(this.expr.substring(start, this.pos));
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    private double parseIdentifierOrCall() {
        int start = this.pos;

        while (this.pos < this.len) {
            char c = this.expr.charAt(this.pos);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '.') {
                break;
            }

            this.pos++;
        }

        String ident = this.expr.substring(start, this.pos).toLowerCase(Locale.ROOT);
        this.skipWs();
        if (this.match('(')) {
            double[] args = this.parseArgs();
            return this.evalFunction(ident, args);
        } else {
            return this.evalVariable(ident);
        }
    }

    private double[] parseArgs() {
        this.skipWs();
        if (this.match(')')) {
            return new double[0];
        }

        double[] buf = new double[4];
        int count = 0;

        do {
            double arg = this.parseExpression();
            if (count == buf.length) {
                double[] grown = new double[buf.length * 2];
                System.arraycopy(buf, 0, grown, 0, count);
                buf = grown;
            }

            buf[count++] = arg;
            this.skipWs();
        } while (this.match(','));

        this.match(')');
        double[] var6 = new double[count];
        System.arraycopy(buf, 0, var6, 0, count);
        return var6;
    }

    private double evalVariable(String ident) {
        return switch (ident) {
            case "query.anim_time", "q.anim_time", "anim_time", "query.life_time", "q.life_time", "life_time", "time" -> this.animTime;
            case "query.anim_length", "q.anim_length", "anim_length" -> this.animLength;
            case "math.pi", "pi" -> Math.PI;
            case "true" -> 1.0;
            case "false" -> 0.0;
            default -> 0.0;
        };
    }

    private double evalFunction(String fn, double[] a) {
        return switch (fn) {
            case "math.sin", "sin" -> a.length > 0 ? Math.sin(Math.toRadians(a[0])) : 0.0;
            case "math.cos", "cos" -> a.length > 0 ? Math.cos(Math.toRadians(a[0])) : 0.0;
            case "math.tan", "tan" -> a.length > 0 ? Math.tan(Math.toRadians(a[0])) : 0.0;
            case "math.asin", "asin" -> a.length > 0 ? Math.toDegrees(Math.asin(clampUnit(a[0]))) : 0.0;
            case "math.acos", "acos" -> a.length > 0 ? Math.toDegrees(Math.acos(clampUnit(a[0]))) : 0.0;
            case "math.atan", "atan" -> a.length > 0 ? Math.toDegrees(Math.atan(a[0])) : 0.0;
            case "math.atan2", "atan2" -> a.length >= 2 ? Math.toDegrees(Math.atan2(a[0], a[1])) : 0.0;
            case "math.abs", "abs" -> a.length > 0 ? Math.abs(a[0]) : 0.0;
            case "math.floor", "floor" -> a.length > 0 ? Math.floor(a[0]) : 0.0;
            case "math.ceil", "ceil" -> a.length > 0 ? Math.ceil(a[0]) : 0.0;
            case "math.round", "round" -> a.length > 0 ? Math.rint(a[0]) : 0.0;
            case "math.trunc", "trunc" -> a.length > 0 ? (a[0] >= 0.0 ? Math.floor(a[0]) : Math.ceil(a[0])) : 0.0;
            case "math.sqrt", "sqrt" -> a.length > 0 && a[0] >= 0.0 ? Math.sqrt(a[0]) : 0.0;
            case "math.pow", "pow" -> a.length >= 2 ? Math.pow(a[0], a[1]) : 0.0;
            case "math.exp", "exp" -> a.length > 0 ? Math.exp(a[0]) : 0.0;
            case "math.ln", "ln" -> a.length > 0 && a[0] > 0.0 ? Math.log(a[0]) : 0.0;
            case "math.min", "min" -> a.length >= 2 ? Math.min(a[0], a[1]) : (a.length == 1 ? a[0] : 0.0);
            case "math.max", "max" -> a.length >= 2 ? Math.max(a[0], a[1]) : (a.length == 1 ? a[0] : 0.0);
            case "math.clamp", "clamp" -> a.length >= 3 ? Math.max(a[1], Math.min(a[2], a[0])) : 0.0;
            case "math.lerp", "lerp" -> a.length >= 3 ? a[0] + (a[1] - a[0]) * a[2] : 0.0;
            case "math.lerprotate", "lerprotate" -> a.length >= 3 ? lerpAngleDeg(a[0], a[1], a[2]) : 0.0;
            case "math.mod", "mod" -> a.length >= 2 && Math.abs(a[1]) > 1.0E-12 ? a[0] % a[1] : 0.0;
            case "math.hermite_blend", "hermite_blend" -> {
                if (a.length == 0) {
                    yield 0.0;
                } else {
                    double t = Math.max(0.0, Math.min(1.0, a[0]));
                    yield 3.0 * t * t - 2.0 * t * t * t;
                }
            }
            case "math.sign", "sign" -> a.length > 0 ? Math.signum(a[0]) : 0.0;
            default -> 0.0;
        };
    }

    private static double lerpAngleDeg(double a, double b, double t) {
        double diff = ((b - a + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return a + diff * t;
    }

    private static double clampUnit(double v) {
        return Math.max(-1.0, Math.min(1.0, v));
    }

    private void skipWs() {
        while (this.pos < this.len && Character.isWhitespace(this.expr.charAt(this.pos))) {
            this.pos++;
        }
    }

    private boolean match(char ch) {
        if (this.pos < this.len && this.expr.charAt(this.pos) == ch) {
            this.pos++;
            return true;
        } else {
            return false;
        }
    }

    private boolean matchStr(String s) {
        if (this.expr.startsWith(s, this.pos)) {
            this.pos = this.pos + s.length();
            return true;
        } else {
            return false;
        }
    }
}
