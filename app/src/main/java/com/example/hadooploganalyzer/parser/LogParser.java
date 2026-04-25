package com.example.hadooploganalyzer.parser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LogParser {
    private static final Pattern LOG_PATTERN = Pattern.compile(
        "^(\\S+)\\s+\\S+\\s+\\S+\\s+\\[([^\\]]+)]\\s+\"([A-Z]+)\\s+([^\\s\"]+)(?:\\s+[^\"]+)?\"\\s+(\\d{3})\\s+(\\d+|-).*$"
    );

    private LogParser() {
    }

    public static Optional<LogEntry> parse(String line) {
        if (line == null || line.isEmpty()) {
            return Optional.empty();
        }

        Matcher matcher = LOG_PATTERN.matcher(line);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        try {
            String ip = matcher.group(1);
            String timestamp = matcher.group(2);
            String method = matcher.group(3);
            String url = matcher.group(4);
            int statusCode = Integer.parseInt(matcher.group(5));
            String sizeRaw = matcher.group(6);
            long responseSize = "-".equals(sizeRaw) ? -1L : Long.parseLong(sizeRaw);

            return Optional.of(new LogEntry(ip, timestamp, method, url, statusCode, responseSize));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
