package dev.cwhead.GravesXProxy.config;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Brings an outdated proxy config.yml up to the bundled template while keeping the admin's values.
 * <p>
 * The template's text (comments, order, new settings) is kept; every setting the admin already had replaces the
 * template default. Map sections keep extra keys the template does not have (custom messages, database options).
 * Lists and maps are written in flow style ({@code [a, b]}, {@code {k: v}}) on the key's line.
 * </p>
 */
final class ProxyConfigUpdater {
    private static final Pattern KEY_LINE = Pattern.compile("^(\\s*)(\"[^\"]*\"|'[^']*'|[^\\s#'\"-][^:#]*?):(?:\\s+(.*))?$");

    /**
     * A section key and its indentation while walking the template.
     *
     * @param indent number of spaces before the key
     * @param key the section key
     */
    private record Frame(int indent, String key) {}

    /**
     * Static helper; not instantiated.
     */
    private ProxyConfigUpdater() {}

    /**
     * Merges the admin's settings into the bundled template: the template's text, comments and new settings
     * are kept, and every setting the admin already had replaces the template default.
     *
     * @param template the bundled default config text
     * @param user the admin's parsed config
     * @param version the version to write into config-version
     * @return the merged config text
     */
    static String merge(String template, Map<?, ?> user, int version) {
        Object templateRoot = new Yaml().load(template);
        Map<?, ?> templateMap = templateRoot instanceof Map<?, ?> m ? m : Map.of();

        Yaml dumper = flowDumper();
        List<String> out = new ArrayList<>();
        List<Frame> stack = new ArrayList<>();
        int skipListIndent = -1;

        for (String line : template.split("\\R", -1)) {
            String trimmed = line.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                out.add(line);
                continue;
            }

            int indent = line.length() - line.stripLeading().length();

            if (trimmed.startsWith("-")) {
                // Template list items under a key whose list was replaced by the admin's list.
                if (skipListIndent >= 0 && indent >= skipListIndent)
                    continue;
                out.add(line);
                continue;
            }
            skipListIndent = -1;

            Matcher matcher = KEY_LINE.matcher(line);
            if (!matcher.matches()) {
                out.add(line);
                continue;
            }

            String rawKey = matcher.group(2);
            String key = unquote(rawKey);
            String rest = matcher.group(3) == null ? "" : matcher.group(3);

            while (!stack.isEmpty() && stack.get(stack.size() - 1).indent() >= indent) {
                stack.remove(stack.size() - 1);
            }

            List<String> path = new ArrayList<>();
            for (Frame f : stack) path.add(f.key());
            path.add(key);

            String[] valueAndComment = splitComment(rest);
            String value = valueAndComment[0];
            String comment = valueAndComment[1];
            String prefix = " ".repeat(indent) + rawKey + ":";

            if (path.size() == 1 && key.equals("config-version")) {
                out.add(prefix + " " + version + comment);
                continue;
            }

            Lookup found = lookup(user, path);

            if (value.isEmpty()) {
                // Section header or block list.
                stack.add(new Frame(indent, key));

                if (found.present() && found.value() instanceof Collection<?> list) {
                    out.add(prefix + " " + dump(dumper, list) + comment);
                    skipListIndent = indent;
                    continue;
                }

                out.add(line);

                if (found.present() && found.value() instanceof Map<?, ?> userSection
                        && lookup(templateMap, path).value() instanceof Map<?, ?> templateSection) {
                    String childIndent = " ".repeat(indent + 2);
                    for (Map.Entry<?, ?> e : userSection.entrySet()) {
                        if (!containsKey(templateSection, e.getKey())) {
                            out.add(childIndent + dump(dumper, e.getKey()) + ": " + dump(dumper, e.getValue()));
                        }
                    }
                }
                continue;
            }

            if (found.present()) {
                out.add(prefix + " " + dump(dumper, found.value()) + comment);
            } else {
                out.add(line);
            }
        }

        return String.join(System.lineSeparator(), out);
    }

    /**
     * Result of a path lookup: whether the path exists, and its value.
     *
     * @param present whether the path exists
     * @param value the value at the path, or null
     */
    private record Lookup(boolean present, Object value) {}

    /**
     * Finds the value at a key path in parsed YAML.
     *
     * @param root the parsed YAML
     * @param path the keys from the top level down
     * @return whether the path exists, and its value
     */
    private static Lookup lookup(Map<?, ?> root, List<String> path) {
        Object current = root;
        for (String part : path) {
            if (!(current instanceof Map<?, ?> map))
                return new Lookup(false, null);

            boolean hit = false;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getKey() != null && e.getKey().toString().equals(part)) {
                    current = e.getValue();
                    hit = true;
                    break;
                }
            }
            if (!hit)
                return new Lookup(false, null);
        }
        return new Lookup(true, current);
    }

    /**
     * Checks whether a map has a key, comparing keys as text.
     *
     * @param map the map to search
     * @param key the key to find
     * @return true if the map has the key
     */
    private static boolean containsKey(Map<?, ?> map, Object key) {
        for (Object k : map.keySet()) {
            if (k != null && key != null && k.toString().equals(key.toString())) return true;
        }
        return false;
    }

    /**
     * Splits "value   # comment" into the value and the comment including the whitespace before it.
     *
     * @param rest the text after {@code key:} on a line
     * @return the value, and the comment including the whitespace before it (empty if none)
     */
    private static String[] splitComment(String rest) {
        boolean single = false, dbl = false;
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '\'' && !dbl) single = !single;
            else if (c == '"' && !single) dbl = !dbl;
            else if (c == '#' && !single && !dbl && i > 0 && Character.isWhitespace(rest.charAt(i - 1))) {
                int start = i;
                while (start > 0 && Character.isWhitespace(rest.charAt(start - 1))) start--;
                return new String[]{rest.substring(0, start).trim(), rest.substring(start)};
            }
        }
        return new String[]{rest.trim(), ""};
    }

    /**
     * Removes the quotes around a quoted YAML key.
     *
     * @param key the key as written in the file
     * @return the key without quotes
     */
    private static String unquote(String key) {
        if (key.length() >= 2 && (key.startsWith("\"") && key.endsWith("\"") || key.startsWith("'") && key.endsWith("'")))
            return key.substring(1, key.length() - 1);
        return key;
    }

    /**
     * Creates a YAML writer that puts lists and maps on one line.
     *
     * @return the YAML writer
     */
    private static Yaml flowDumper() {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.FLOW);
        options.setAllowUnicode(true);
        options.setWidth(Integer.MAX_VALUE);
        options.setSplitLines(false);
        return new Yaml(options);
    }

    /**
     * Writes a value as single-line YAML.
     *
     * @param dumper the writer from {@link #flowDumper()}
     * @param value the value to write
     * @return the value as YAML text
     */
    private static String dump(Yaml dumper, Object value) {
        return dumper.dump(value).trim();
    }
}
