package com.example.hadooploganalyzer.web;

import com.example.hadooploganalyzer.parser.LogEntry;
import com.example.hadooploganalyzer.parser.LogParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class LogAnalysisService {
    private static final int DEFAULT_RESULT_LIMIT = 20;
    private static final DateTimeFormatter INPUT_FORMAT =
        DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);
    private static final DateTimeFormatter HOUR_BUCKET_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH':00'");
    private static final List<String> SUPPORTED_MODES;

    static {
        List<String> modes = new ArrayList<String>();
        modes.add("url");
        modes.add("ip");
        modes.add("status");
        modes.add("hour");
        SUPPORTED_MODES = Collections.unmodifiableList(modes);
    }

    public List<String> supportedModes() {
        return SUPPORTED_MODES;
    }

    public AnalysisResult analyze(MultipartFile file, String mode) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a non-empty log file.");
        }
        if (!SUPPORTED_MODES.contains(mode)) {
            throw new IllegalArgumentException("Invalid mode. Use one of: url, ip, status, hour.");
        }

        Map<String, Integer> counts = new HashMap<String, Integer>();
        long totalLines = 0L;
        long parsedLines = 0L;

        try (BufferedReader reader =
                 new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                totalLines++;
                Optional<LogEntry> parsed = LogParser.parse(line);
                if (!parsed.isPresent()) {
                    continue;
                }

                String key = keyForMode(parsed.get(), mode);
                if (key == null || key.isEmpty()) {
                    continue;
                }

                parsedLines++;
                Integer current = counts.get(key);
                counts.put(key, current == null ? 1 : current + 1);
            }
        }

        int totalDistinctKeys = counts.size();
        List<ResultRow> rows = counts.entrySet()
            .stream()
            .map(entry -> new ResultRow(entry.getKey(), entry.getValue()))
            .sorted((a, b) -> {
                int byCount = Integer.compare(b.getCount(), a.getCount());
                if (byCount != 0) {
                    return byCount;
                }
                return a.getKey().compareTo(b.getKey());
            })
            .limit(DEFAULT_RESULT_LIMIT)
            .collect(Collectors.toList());

        return new AnalysisResult(
            mode,
            totalLines,
            parsedLines,
            totalLines - parsedLines,
            rows,
            totalDistinctKeys,
            DEFAULT_RESULT_LIMIT
        );
    }

    private String keyForMode(LogEntry entry, String mode) {
        if ("url".equals(mode)) {
            return entry.getUrl();
        }
        if ("ip".equals(mode)) {
            return entry.getIp();
        }
        if ("status".equals(mode)) {
            return Integer.toString(entry.getStatusCode());
        }
        if ("hour".equals(mode)) {
            return toHourBucket(entry.getTimestamp());
        }
        return null;
    }

    private String toHourBucket(String timestamp) {
        try {
            OffsetDateTime offsetDateTime = OffsetDateTime.parse(timestamp, INPUT_FORMAT);
            LocalDateTime localDateTime = offsetDateTime.toLocalDateTime();
            return HOUR_BUCKET_FORMAT.format(localDateTime);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public static final class AnalysisResult {
        private final String mode;
        private final long totalLines;
        private final long parsedLines;
        private final long skippedLines;
        private final List<ResultRow> rows;
        private final int totalDistinctKeys;
        private final int resultLimit;

        AnalysisResult(String mode,
                       long totalLines,
                       long parsedLines,
                       long skippedLines,
                       List<ResultRow> rows,
                       int totalDistinctKeys,
                       int resultLimit) {
            this.mode = mode;
            this.totalLines = totalLines;
            this.parsedLines = parsedLines;
            this.skippedLines = skippedLines;
            this.rows = rows;
            this.totalDistinctKeys = totalDistinctKeys;
            this.resultLimit = resultLimit;
        }

        public String getMode() {
            return mode;
        }

        public long getTotalLines() {
            return totalLines;
        }

        public long getParsedLines() {
            return parsedLines;
        }

        public long getSkippedLines() {
            return skippedLines;
        }

        public List<ResultRow> getRows() {
            return rows;
        }

        public int getTotalDistinctKeys() {
            return totalDistinctKeys;
        }

        public int getResultLimit() {
            return resultLimit;
        }
    }

    public static final class ResultRow {
        private final String key;
        private final int count;

        ResultRow(String key, int count) {
            this.key = key;
            this.count = count;
        }

        public String getKey() {
            return key;
        }

        public int getCount() {
            return count;
        }
    }
}
