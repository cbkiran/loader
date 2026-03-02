package com.tariff.loader.util;

import lombok.Value;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Utility for defining and parsing fixed-length flat-file records.
 *
 * Usage:
 * <pre>
 *   FixedLengthParser parser = FixedLengthParser.builder()
 *       .field("commodityCode",    0,  10)
 *       .field("hsCode",          10,   8)
 *       .field("description",     18, 100)
 *       .build();
 *
 *   Map<String, String> fields = parser.parse(line);
 * </pre>
 */
public class FixedLengthParser {

    private final List<FieldDefinition> fields;
    private final int expectedLineLength;

    private FixedLengthParser(List<FieldDefinition> fields, int expectedLineLength) {
        this.fields = fields;
        this.expectedLineLength = expectedLineLength;
    }

    /**
     * Parses a single fixed-length line into a field map.
     * Trims trailing whitespace from all values (AS400 pads with spaces).
     *
     * @param line raw line from file
     * @return ordered map of fieldName → trimmed value
     */
    public Map<String, String> parse(String line) {
        if (line == null) {
            throw new IllegalArgumentException("Line is null");
        }
        // Pad short lines rather than fail — handles files with stripped trailing spaces
        String safeLine = line.length() < expectedLineLength
                ? String.format("%-" + expectedLineLength + "s", line)
                : line;

        Map<String, String> result = new LinkedHashMap<>(fields.size());
        for (FieldDefinition fd : fields) {
            int end = Math.min(fd.getStart() + fd.getLength(), safeLine.length());
            String raw = safeLine.substring(fd.getStart(), end);
            result.put(fd.getName(), raw.trim());
        }
        return result;
    }

    public static Builder builder() {
        return new Builder();
    }

    // ── Builder ──────────────────────────────────────────────────────────────

    public static class Builder {
        private final List<FieldDefinition> fields = new ArrayList<>();
        private int totalLength = 0;

        /**
         * @param name   field name (matches TariffRecord property name)
         * @param start  0-based start position (inclusive)
         * @param length number of characters
         */
        public Builder field(String name, int start, int length) {
            fields.add(new FieldDefinition(name, start, length));
            totalLength = Math.max(totalLength, start + length);
            return this;
        }

        public FixedLengthParser build() {
            return new FixedLengthParser(new ArrayList<>(fields), totalLength);
        }
    }

    // ── Field Definition ─────────────────────────────────────────────────────

    @Value
    public static class FieldDefinition {
        String name;
        int    start;
        int    length;
    }
}
