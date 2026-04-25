MapReduce Application Guide
===========================

This guide explains how the Java processing application reads access logs and produces aggregated counts.

Core application concepts
-------------------------

MapReduce  
MapReduce is a distributed processing model with two main stages: map (emit intermediate key-value pairs) and reduce (aggregate values per key).

Mapper  
A mapper reads one input record at a time and emits normalized keys with count value `1`.

Reducer  
A reducer receives grouped keys and sums values into final counts.

Combiner  
A combiner performs local pre-aggregation on mapper output before shuffle transfer, reducing network traffic.

Java Archive (JAR)  
Java Archive is the packaged application artifact submitted to the cluster runtime.

Driver logic
------------

Mode dispatch  
```java
Class<? extends Mapper> mapperClass = mapperClassForMode(mode);
```
Alternative:

```java
if ("url".equals(mode)) { ... } else if ("ip".equals(mode)) { ... }
```

The project uses a mode-to-class function for clean routing between analysis types.

Job configuration  
```java
job.setMapperClass(mapperClass);
job.setCombinerClass(SumReducer.class);
job.setReducerClass(SumReducer.class);
```
Alternative:

```java
job.setMapperClass(mapperClass);
job.setReducerClass(SumReducer.class);
```

Using the combiner reduces intermediate data volume because partial sums happen before transfer.

Log parsing model
-----------------

Pattern-based extraction  
```java
private static final Pattern LOG_PATTERN = Pattern.compile(...);
```
The parser extracts:
1. Internet Protocol address
2. timestamp
3. HyperText Transfer Protocol method
4. request path
5. status code
6. response size

Safe parse contract  
```java
public static Optional<LogEntry> parse(String line)
```
Alternative:

```java
public static LogEntry parse(String line) throws ParseException
```

`Optional` allows invalid lines to be skipped without crashing map tasks.

Mapper behavior by mode
-----------------------

Uniform emission shape  
```java
context.write(outKey, ONE);
```
Each mapper emits `key -> 1`, where key depends on mode:

1. `url`: request path
2. `ip`: Internet Protocol address
3. `status`: status code as text
4. `hour`: normalized hour bucket (`yyyy-MM-dd HH:00`)

Hour normalization  
```java
OffsetDateTime offsetDateTime = OffsetDateTime.parse(timestamp, INPUT_FORMAT);
LocalDateTime localDateTime = offsetDateTime.toLocalDateTime();
```
The hour mapper preserves the original log timezone hour and rounds to hour precision.

Reducer behavior
----------------

Summation reducer  
```java
for (IntWritable value : values) {
    sum += value.get();
}
```
Alternative:

```java
values.forEach(v -> sum += v.get());
```

The reducer outputs one row per key with total occurrences.

Execution lifecycle
-------------------

1. Input file in Hadoop Distributed File System is split into blocks.
2. Map tasks parse lines and emit mode-specific keys.
3. Shuffle and sort group all equal keys.
4. Combiner performs local partial sums.
5. Reducer computes final totals.
6. Output is written to Hadoop Distributed File System as `part-r-*` files.

Summary
-------

The application is intentionally minimal and robust: a single parser, four focused mappers, and one reusable summation reducer. This keeps behavior transparent while still demonstrating full distributed MapReduce execution on a real cluster.
