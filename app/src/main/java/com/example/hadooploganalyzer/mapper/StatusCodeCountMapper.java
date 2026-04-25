package com.example.hadooploganalyzer.mapper;

import com.example.hadooploganalyzer.parser.LogEntry;
import com.example.hadooploganalyzer.parser.LogParser;
import java.io.IOException;
import java.util.Optional;
import org.apache.hadoop.io.IntWritable;
import org.apache.hadoop.io.LongWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Mapper;

public class StatusCodeCountMapper extends Mapper<LongWritable, Text, Text, IntWritable> {
    private static final IntWritable ONE = new IntWritable(1);
    private final Text outKey = new Text();

    @Override
    protected void map(LongWritable key, Text value, Context context) throws IOException, InterruptedException {
        Optional<LogEntry> parsed = LogParser.parse(value.toString());
        if (!parsed.isPresent()) {
            return;
        }

        outKey.set(String.valueOf(parsed.get().getStatusCode()));
        context.write(outKey, ONE);
    }
}
