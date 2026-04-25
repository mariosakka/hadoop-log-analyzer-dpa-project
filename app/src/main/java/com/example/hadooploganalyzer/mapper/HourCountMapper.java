package com.example.hadooploganalyzer.mapper;

import com.example.hadooploganalyzer.parser.LogEntry;
import com.example.hadooploganalyzer.parser.LogParser;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import org.apache.hadoop.io.IntWritable;
import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Mapper;

public class HourCountMapper extends Mapper<LongWritable, Text, Text, IntWritable> {
    private static final DateTimeFormatter INPUT_FORMAT =
        DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);
    private static final DateTimeFormatter OUTPUT_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH':00'");
    private static final IntWritable ONE = new IntWritable(1);
    private final Text outKey = new Text();

    @Override
    protected void map(LongWritable key, Text value, Context context) throws IOException, InterruptedException {
        Optional<LogEntry> parsed = LogParser.parse(value.toString());
        if (!parsed.isPresent()) {
            return;
        }

        String bucket = toHourBucket(parsed.get().getTimestamp());
        if (bucket == null) {
            return;
        }

        outKey.set(bucket);
        context.write(outKey, ONE);
    }

    private String toHourBucket(String timestamp) {
        try {
            OffsetDateTime offsetDateTime = OffsetDateTime.parse(timestamp, INPUT_FORMAT);
            // Keep the hour from the original log timestamp timezone.
            LocalDateTime localDateTime = offsetDateTime.toLocalDateTime();
            return OUTPUT_FORMAT.format(localDateTime);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
