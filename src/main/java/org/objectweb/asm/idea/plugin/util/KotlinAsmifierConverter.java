/*
 *
 *  Copyright 2026 Kamiel
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 * /
 */

package org.objectweb.asm.idea.plugin.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort translator from the Java source that ASM's {@code ASMifier} produces into
 * equivalent Kotlin source.
 * <p>
 * ASMifier's output isn't arbitrary Java; it's machine-generated from a small, fixed set of
 * statement shapes (bare/initialized local declarations, {@code new Xxx(...)} constructor
 * calls, {@code new T[]{...}} array literals, plus the class/dump() method scaffolding), so a
 * line-oriented rewrite tuned to exactly those shapes is reliable here even though a general
 * Java-to-Kotlin translator would not be. This is not a general-purpose converter and should
 * only be fed ASMifier's own output.
 */
public final class KotlinAsmifierConverter {

    private static final Pattern CLASS_DECL =
            Pattern.compile("^(\\s*)public class (\\w+) implements Opcodes \\{\\s*$");
    private static final Pattern DUMP_METHOD_DECL =
            Pattern.compile("^(\\s*)public static byte\\[] dump\\(\\) throws Exception \\{\\s*$");
    private static final Pattern BARE_DECL =
            Pattern.compile("^(\\s*)([A-Za-z_][\\w.]*)\\s+(\\w+);\\s*$");
    private static final Pattern INIT_DECL =
            Pattern.compile("^(\\s*)([A-Za-z_][\\w.]*)\\s+(\\w+)\\s*=\\s*(.*);\\s*$");
    private static final Pattern INT_ARRAY_LITERAL =
            Pattern.compile("new int\\[]\\s*\\{([^}]*)}");
    private static final Pattern STRING_ARRAY_LITERAL =
            Pattern.compile("new String\\[]\\s*\\{([^}]*)}");
    private static final Pattern OBJECT_ARRAY_LITERAL =
            Pattern.compile("new Object\\[]\\s*\\{([^}]*)}");
    private static final Pattern NEW_CALL =
            Pattern.compile("\\bnew\\s+([\\w.]+)\\(");
    private static final Pattern LEADING_WHITESPACE =
            Pattern.compile("^(\\s*)");

    private KotlinAsmifierConverter() {
    }

    public static String convert(String javaSource) {
        String[] lines = javaSource.split("\n", -1);

        int lastNonBlank = lines.length - 1;
        while (lastNonBlank > 0 && lines[lastNonBlank].trim().isEmpty()) {
            lastNonBlank--;
        }

        List<String> out = new ArrayList<>(lines.length + 4);
        boolean insideInvokeDynamic = false;

        for (int i = 0; i < lines.length; i++) {
            String line = sanitizeLine(lines[i]);
            String trimmed = line.trim();

            if (trimmed.equals("import org.objectweb.asm.Opcodes;")) {
                // Unlike Java, "class Foo : Opcodes" does NOT expose Opcodes' constants
                // (ACC_PUBLIC, ALOAD, ...) unqualified in Kotlin; a wildcard import of its
                // members is the Kotlin equivalent of Java's "implements Opcodes" trick here.
                // ASMifier also occasionally emits qualified references like
                // "Opcodes.H_INVOKESTATIC" (inside Handle(...) calls), so the plain import of
                // the type itself still needs to stay alongside the wildcard one.
                out.add("import org.objectweb.asm.Opcodes");
                out.add("import org.objectweb.asm.Opcodes.*");
                continue;
            }

            if (trimmed.startsWith("package ") || trimmed.startsWith("import ")) {
                out.add(stripTrailingSemicolon(line));
                continue;
            }

            Matcher classMatcher = CLASS_DECL.matcher(line);
            if (classMatcher.matches()) {
                out.add(classMatcher.group(1) + "class " + classMatcher.group(2) + " {");
                continue;
            }

            // ASMifier always emits exactly one member ("dump()"), so wrapping it in a
            // companion object is enough to reproduce Java's "public static" call semantics.
            Matcher dumpMatcher = DUMP_METHOD_DECL.matcher(line);
            if (dumpMatcher.matches()) {
                String indent = dumpMatcher.group(1);
                out.add(indent + "companion object {");
                out.add(indent + "    @JvmStatic");
                out.add(indent + "    fun dump(): ByteArray {");
                continue;
            }

            // ASMifier wraps repeated local variable names (annotationVisitor1, etc.) in bare
            // { } blocks purely for Java scoping; Kotlin has no equivalent for a bare block used
            // as a statement, so turn it into a `run { }` to keep each block's locals isolated.
            if (trimmed.equals("{")) {
                out.add(indentOf(line) + "run {");
                continue;
            }

            if (trimmed.contains("visitInvokeDynamicInsn(")) {
                insideInvokeDynamic = true;
            }

            if (insideInvokeDynamic) {
                Matcher objArray = OBJECT_ARRAY_LITERAL.matcher(line);
                if (objArray.find()) {
                    // The trailing Object[] argument of visitInvokeDynamicInsn is a Java vararg
                    // parameter; Kotlin requires the array to be spread, not passed as one value.
                    String replaced = objArray.replaceFirst(
                            "*arrayOf<Any>(" + Matcher.quoteReplacement(objArray.group(1)) + ")");
                    out.add(convertStatement(replaced));
                    if (trimmed.endsWith(");")) {
                        insideInvokeDynamic = false;
                    }
                    continue;
                }
                if (trimmed.endsWith(");")) {
                    insideInvokeDynamic = false;
                }
            }

            out.add(convertStatement(line));

            if (i == lastNonBlank - 1 && trimmed.equals("}")) {
                // this closes dump(); immediately close the companion object wrapping it too
                out.add(indentOf(line).substring(0, Math.max(0, indentOf(line).length() - 4)) + "}");
            }
        }
        return String.join("\n", out);
    }

    private static String convertStatement(String line) {
        Matcher bare = BARE_DECL.matcher(line);
        if (bare.matches() && isKnownAsmType(bare.group(2))) {
            return bare.group(1) + "lateinit var " + bare.group(3) + ": " + bare.group(2);
        }
        Matcher init = INIT_DECL.matcher(line);
        if (init.matches() && isKnownAsmType(init.group(2))) {
            return init.group(1) + "val " + init.group(3) + " = " + convertExpression(init.group(4));
        }
        return convertExpression(stripTrailingSemicolon(line));
    }

    private static String convertExpression(String text) {
        text = INT_ARRAY_LITERAL.matcher(text).replaceAll("intArrayOf($1)");
        text = STRING_ARRAY_LITERAL.matcher(text).replaceAll("arrayOf($1)");
        text = OBJECT_ARRAY_LITERAL.matcher(text).replaceAll("arrayOf<Any>($1)");
        text = NEW_CALL.matcher(text).replaceAll("$1(");
        return text;
    }

    private static boolean isKnownAsmType(String type) {
        return type.endsWith("Visitor") || type.equals("Label") || type.equals("ClassWriter")
                || type.equals("Handle") || type.equals("Type");
    }

    private static String stripTrailingSemicolon(String line) {
        int end = line.length();
        while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) {
            end--;
        }
        if (end > 0 && line.charAt(end - 1) == ';') {
            return line.substring(0, end - 1);
        }
        return line;
    }

    private static String indentOf(String line) {
        Matcher m = LEADING_WHITESPACE.matcher(line);
        m.find();
        return m.group(1);
    }

    /**
     * Applies the two fixups that need to know whether a character sits inside a string
     * literal, in a single pass:
     * <ul>
     *     <li>Unlike Java, Kotlin string literals treat {@code $} as the start of a template
     *     expression. ASMifier freely emits {@code $} as a literal character (e.g. binary names
     *     of inner classes, like {@code "java/lang/invoke/MethodHandles$Lookup"}), so every
     *     {@code $} inside a double-quoted string literal must be escaped to {@code \$}.</li>
     *     <li>Unlike Java, Kotlin's {@code Int} does not overload {@code |} as bitwise-or (it
     *     only has the infix function {@code or}). ASMifier always writes access-flag
     *     combinations as {@code FLAG_A | FLAG_B} with a single space on each side, so replacing
     *     the {@code |} character itself with {@code or} is enough to produce {@code FLAG_A or
     *     FLAG_B} outside of string literals.</li>
     * </ul>
     */
    private static String sanitizeLine(String line) {
        if (line.indexOf('$') < 0 && line.indexOf('|') < 0) {
            return line;
        }
        StringBuilder sb = new StringBuilder(line.length() + 8);
        boolean inString = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && !isEscaped(line, i)) {
                inString = !inString;
                sb.append(c);
            } else if (c == '$' && inString) {
                sb.append("\\$");
            } else if (c == '|' && !inString) {
                sb.append("or");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isEscaped(String line, int quoteIndex) {
        int backslashes = 0;
        int i = quoteIndex - 1;
        while (i >= 0 && line.charAt(i) == '\\') {
            backslashes++;
            i--;
        }
        return backslashes % 2 == 1;
    }
}
