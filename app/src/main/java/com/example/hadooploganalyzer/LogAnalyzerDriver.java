package com.example.hadooploganalyzer;

import com.example.hadooploganalyzer.mapper.HourCountMapper;
import com.example.hadooploganalyzer.mapper.IpCountMapper;
import com.example.hadooploganalyzer.mapper.StatusCodeCountMapper;
import com.example.hadooploganalyzer.mapper.UrlCountMapper;
import com.example.hadooploganalyzer.reducer.SumReducer;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.Path;
import org.apache.hadoop.io.IntWritable;
import org.apache.hadoop.io.Text;
import org.apache.hadoop.mapreduce.Job;
import org.apache.hadoop.mapreduce.Mapper;
import org.apache.hadoop.mapreduce.lib.input.FileInputFormat;
import org.apache.hadoop.mapreduce.lib.output.FileOutputFormat;

public class LogAnalyzerDriver {
    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("Usage: LogAnalyzerDriver <mode:url|ip|status|hour> <input> <output>");
            System.exit(1);
        }

        String mode = args[0];
        Class<? extends Mapper> mapperClass = mapperClassForMode(mode);
        if (mapperClass == null) {
            System.err.println("Invalid mode: " + mode + ". Supported modes: url, ip, status, hour");
            System.exit(1);
        }

        Configuration conf = new Configuration();
        Job job = Job.getInstance(conf, "log-analyzer-" + mode);
        job.setJarByClass(LogAnalyzerDriver.class);
        job.setMapperClass(mapperClass);
        job.setCombinerClass(SumReducer.class);
        job.setReducerClass(SumReducer.class);
        job.setOutputKeyClass(Text.class);
        job.setOutputValueClass(IntWritable.class);

        FileInputFormat.addInputPath(job, new Path(args[1]));
        FileOutputFormat.setOutputPath(job, new Path(args[2]));

        System.exit(job.waitForCompletion(true) ? 0 : 2);
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends Mapper> mapperClassForMode(String mode) {
        switch (mode) {
            case "url":
                return UrlCountMapper.class;
            case "ip":
                return IpCountMapper.class;
            case "status":
                return StatusCodeCountMapper.class;
            case "hour":
                return HourCountMapper.class;
            default:
                return null;
        }
    }
}
