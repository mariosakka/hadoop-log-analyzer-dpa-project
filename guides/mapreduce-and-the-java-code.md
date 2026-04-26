# MapReduce and the Java Code

## What this guide covers

This guide explains the MapReduce programming model from first principles, using only concepts you already know. It then walks through every Java class in this project, showing the actual source code and explaining exactly what each piece does.

---

## What MapReduce is

MapReduce is a programming model — a pattern for processing large datasets by splitting the work across many machines. You write two functions (Map and Reduce), and the framework handles running them in parallel across a cluster of machines, shuffling data between them, and collecting the results.

It has two developer-written phases and one automatic phase in between:

1. **Map** — you write this
2. **Shuffle & Sort** — Hadoop does this automatically, no code needed
3. **Reduce** — you write this

Analogy: Think of SQL `SELECT url, COUNT(*) FROM logs GROUP BY url`. The database splits the table across partitions, counts rows in parallel within each partition, and then combines the partition-level counts into a final result. MapReduce does the same thing, but explicitly and distributed across a cluster of separate machines.

---

## A concrete example (before any Hadoop terms)

Forget Hadoop for a moment. Here is the pure data transformation that MapReduce performs, in plain pseudocode:

```
Input lines (raw text from a log file):
  "192.168.1.1 GET /login 200"
  "10.0.0.2 GET /api/users 404"
  "192.168.1.1 POST /login 200"

Map step (extract the URL from each line, emit a count of 1):
  ("/login",     1)
  ("/api/users", 1)
  ("/login",     1)

Group by key (happens automatically between Map and Reduce):
  "/login"     → [1, 1]
  "/api/users" → [1]

Reduce step (sum the list of counts for each key):
  "/login"     → 2
  "/api/users" → 1
```

That is all MapReduce is. The Map step transforms each input record into key-value pairs. The Group step (which Hadoop handles for you) collects all pairs that share the same key. The Reduce step aggregates the grouped values into a single output per key.

Everything else in Hadoop is infrastructure to make this work reliably across hundreds or thousands of machines.

---

## The Map phase

Each mapper receives one line of input text and emits zero or more key-value pairs. Many mappers run in parallel, each processing a different chunk of the input file (called an **input split** — explained below). You write the map logic; Hadoop handles running it in parallel and routing the output.

Analogy: Java streams `.map()` — a pure transformation function applied to each element. Except instead of one thread applying the function to every element sequentially, many machines each apply the function to their own portion of the data simultaneously.

A mapper can emit zero pairs (it skips the record), one pair (the common case in this project), or many pairs. Emitting zero pairs is how you filter out bad data — a mapper that cannot parse a log line simply returns without calling `context.write()`.

---

## Input splits

Hadoop automatically divides the input file into chunks and assigns one chunk to each mapper. Each mapper only ever sees its own chunk — it never reads the full file. The chunk size is typically the HDFS block size (128 MB by default).

Analogy: Dividing an array into sub-arrays and handing each thread one sub-array. This is exactly what `Arrays.parallelStream()` does across CPU cores, but Hadoop does it across separate machines on a network. Each machine reads its chunk from HDFS (the distributed filesystem), so there is no single machine that needs to hold the entire file in memory.

---

## The Shuffle & Sort phase

After all mappers finish, Hadoop automatically:

1. Collects every key-value pair emitted by every mapper across every machine.
2. Groups the pairs by key — all pairs with the same key end up together.
3. Sorts them within each group.
4. Routes each group to a reducer.

A reducer then receives exactly one key and an iterable of all values for that key. The developer writes **zero code** for this phase — Hadoop handles it completely, including the network transfers between machines.

Analogy: SQL `GROUP BY`. When you write `GROUP BY url`, the database engine figures out how to gather and sort the rows; you just write the aggregation logic. The Shuffle & Sort phase is Hadoop's `GROUP BY` engine.

---

## The Reduce phase

Each reducer receives one key and an iterable of all values for that key. It processes that group and writes final output. In this project, reducing means summing all the `1`s that the mappers emitted to produce a total count.

Analogy: Java streams `.reduce()` or `.collect(Collectors.summingInt(...))` — you fold a collection of values into a single result. The reducer is just that fold function, but Hadoop calls it once per unique key, passing in all the values for that key.

---

## The Combiner optimization

Sending data over a network is expensive. After the Map phase, every mapper's output must be sent to reducers on other machines. If many mappers emit the same key thousands of times, that is a lot of network traffic before the reducers even start.

A **Combiner** is a mini-reducer that runs locally on each mapper's machine, immediately after that mapper finishes, before any data is sent over the network. It does partial aggregation close to where the data was produced.

In this project, `SumReducer` is registered as both the Combiner and the final Reducer:

```
Without Combiner (Mapper A emits 5000 pairs for "/login"):
  Network sends: ("/login", 1), ("/login", 1), ... (5000 times)

With Combiner (Mapper A partially sums locally first):
  Network sends: ("/login", 5000)   — one pair instead of 5000
```

This works correctly because addition is **associative**: `(1+1) + (1+1+1) = 1+1+1+1+1`. Summing partial sums gives the same result as summing everything at once. Not all operations have this property — average, for example, cannot use a Combiner naively. Sum, max, and min can.

Analogy: A database doing partial aggregation at each shard before merging results at a central coordinator. Or like reducing within each thread before combining across threads in a parallel Java program — local work first, then a final merge.

---

## The four analysis modes

This project supports four analysis modes, each using a different mapper:

| Mode     | Mapper                   | Key emitted               |
|----------|--------------------------|---------------------------|
| `url`    | `UrlCountMapper`         | URL path (e.g. `/login`)  |
| `ip`     | `IpCountMapper`          | Client IP address         |
| `status` | `StatusCodeCountMapper`  | HTTP status code          |
| `hour`   | `HourCountMapper`        | Hour bucket (e.g. `2024-01-15 14:00`) |

All four modes use the identical reducer (`SumReducer`). Only the mapper changes — it extracts a different field from the parsed log line as the key. The rest of the MapReduce pipeline is identical.

---

## Java class walkthrough

### LogEntry

```java
public final class LogEntry {
    private final String ip;
    private final String timestamp;
    private final String method;
    private final String url;
    private final int statusCode;
    private final long responseSize;

    public LogEntry(String ip, String timestamp, String method, String url, int statusCode, long responseSize) {
        this.ip = ip;
        this.timestamp = timestamp;
        this.method = method;
        this.url = url;
        this.statusCode = statusCode;
        this.responseSize = responseSize;
    }
    // ... getters omitted for brevity
}
```

`LogEntry` is a plain Java data class — a POJO (Plain Old Java Object) or DTO (Data Transfer Object). It holds the parsed fields of one log line: the client IP, the timestamp, the HTTP method, the URL path, the status code, and the response size. There is no logic here — it is pure storage. All fields are `final`, so once constructed it cannot be modified.

Analogy: A row object from a database ORM (like a JPA entity without annotations), or any simple data transfer object you would write to pass structured data between layers of a Java application.

---

### LogParser

```java
private static final Pattern LOG_PATTERN = Pattern.compile(
    "^(\\S+)\\s+\\S+\\s+\\S+\\s+\\[([^\\]]+)]\\s+\"([A-Z]+)\\s+([^\\s\"]+)(?:\\s+[^\"]+)?\"\\s+(\\d{3})\\s+(\\d+|-).*$"
);

public static Optional<LogEntry> parse(String line) {
    if (line == null || line.isEmpty()) {
        return Optional.empty();
    }

    Matcher matcher = LOG_PATTERN.matcher(line);
    if (!matcher.matches()) {
        return Optional.empty();
    }
    // ... extract groups, construct LogEntry ...
}
```

`LogParser` takes a raw log line string, applies a compiled regex, and returns an `Optional<LogEntry>`. If the line is `null`, empty, or does not match the expected Apache log format, it returns an empty `Optional`. If parsing succeeds, it returns an `Optional` containing the populated `LogEntry`.

**What is `Optional<T>`?** It is a Java wrapper type that either contains a value of type `T` or is empty. It is a safe way to say "this function might not produce a result" without returning `null`. You check `optional.isPresent()` before calling `optional.get()`. It makes the possibility of a missing result explicit in the method signature — the caller cannot accidentally ignore it the way they might ignore a `null` check.

The regex captures six groups in order: IP address, timestamp, HTTP method, URL path, status code, and response size. The response size can be `-` (meaning unknown), which `LogParser` converts to `-1L`.

This is input validation at a system boundary — the same principle as validating an HTTP request body before processing it. Malformed input is rejected early with a clear "no result" signal, so the rest of the code never has to deal with partially valid data.

---

### UrlCountMapper

```java
public class UrlCountMapper extends Mapper<LongWritable, Text, Text, IntWritable> {
    private static final IntWritable ONE = new IntWritable(1);
    private final Text outKey = new Text();

    @Override
    protected void map(LongWritable key, Text value, Context context) throws IOException, InterruptedException {
        Optional<LogEntry> parsed = LogParser.parse(value.toString());
        if (!parsed.isPresent()) {
            return;
        }

        outKey.set(parsed.get().getUrl());
        context.write(outKey, ONE);
    }
}
```

Hadoop calls the `map()` method once per line of input. The `value` parameter is the raw log line as a `Text` object (Hadoop's serializable string — more on that in the glossary). The `key` parameter is the byte offset of the line in the file; in this project it is not used.

The mapper converts the `Text` value to a plain Java `String`, passes it to `LogParser.parse()`, and checks whether parsing succeeded. If the line is malformed, `parsed.isPresent()` is `false` and the method returns immediately — the line is silently skipped. If parsing succeeded, the mapper extracts the URL from the `LogEntry` and calls `context.write(outKey, ONE)` to emit the pair `(url, 1)`.

The `ONE` constant is reused across all calls to avoid allocating a new object per line. `outKey` is similarly reused and its value updated with `.set()`. This is a common Hadoop pattern to reduce garbage collection pressure when processing millions of records.

Analogy: One worker thread processing its assigned chunk of the input file, applying the same extract-and-emit function to each line in its chunk.

---

### IpCountMapper

```java
@Override
protected void map(LongWritable key, Text value, Context context) throws IOException, InterruptedException {
    Optional<LogEntry> parsed = LogParser.parse(value.toString());
    if (!parsed.isPresent()) {
        return;
    }

    outKey.set(parsed.get().getIp());
    context.write(outKey, ONE);
}
```

Identical structure to `UrlCountMapper`. The only difference is the single line that reads the key: instead of `getUrl()` it calls `getIp()`. The mapper emits `(ipAddress, 1)` for each valid log line. After shuffle and reduce, the output is the total request count per client IP address.

---

### StatusCodeCountMapper

```java
@Override
protected void map(LongWritable key, Text value, Context context) throws IOException, InterruptedException {
    Optional<LogEntry> parsed = LogParser.parse(value.toString());
    if (!parsed.isPresent()) {
        return;
    }

    outKey.set(String.valueOf(parsed.get().getStatusCode()));
    context.write(outKey, ONE);
}
```

Same pattern again. `getStatusCode()` returns an `int`, so `String.valueOf(...)` converts it to a string before storing it in the `Text` output key. The mapper emits `("200", 1)`, `("404", 1)`, etc. After reduce, the output is the total request count per HTTP status code.

---

### HourCountMapper

```java
private static final DateTimeFormatter INPUT_FORMAT =
    DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);
private static final DateTimeFormatter OUTPUT_FORMAT =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH':00'");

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
        LocalDateTime localDateTime = offsetDateTime.toLocalDateTime();
        return OUTPUT_FORMAT.format(localDateTime);
    } catch (DateTimeParseException ex) {
        return null;
    }
}
```

This mapper does more work than the others because it needs to transform the timestamp, not just read a field directly.

The `toHourBucket()` helper parses the Apache log timestamp format (`dd/MMM/yyyy:HH:mm:ss Z`, e.g. `26/Apr/2024:14:37:22 +0000`) into an `OffsetDateTime`, then reformats it as an hour-level bucket string (`yyyy-MM-dd HH:00`, e.g. `2024-04-26 14:00`). The time zone is stripped after parsing so that the bucket reflects the timestamp as written in the log, without converting to UTC.

If timestamp parsing fails (which can happen for unusual log entries), `toHourBucket()` returns `null` and the mapper skips the line — the same skip-on-bad-data pattern used in all four mappers.

The key emitted is the hour bucket string. Every log line that occurred within the same hour produces the same key, so after shuffle and reduce the output is the total request count per hour of the day across the entire log file.

---

### SumReducer

```java
public class SumReducer extends Reducer<Text, IntWritable, Text, IntWritable> {
    private final IntWritable outValue = new IntWritable();

    @Override
    protected void reduce(Text key, Iterable<IntWritable> values, Context context)
        throws IOException, InterruptedException {
        int sum = 0;
        for (IntWritable value : values) {
            sum += value.get();
        }
        outValue.set(sum);
        context.write(key, outValue);
    }
}
```

Hadoop calls `reduce()` once per unique key, passing in that key and an `Iterable` of all `IntWritable` values associated with it. The reducer iterates over the values and sums them, then emits `(key, totalCount)`.

This single class is used in **two roles**:

1. As the **Combiner** — it runs locally on each mapper's machine after that mapper finishes, summing the `1`s that mapper produced before sending data over the network. This produces one `(key, partialSum)` pair per unique key per mapper, instead of many `(key, 1)` pairs.

2. As the **final Reducer** — it runs once per unique key across the entire dataset, summing the partial sums produced by all the Combiners. Because addition is associative, the final result is identical to summing all the original `1`s directly.

Analogy: Java streams `.reduce(0, Integer::sum)` or `.collect(Collectors.summingInt(x -> x))`. The reducer is just that sum operation, applied once per unique key across the grouped values.

---

### LogAnalyzerDriver

```java
// Mode → Mapper lookup
private static Class<? extends Mapper> mapperClassForMode(String mode) {
    switch (mode) {
        case "url":    return UrlCountMapper.class;
        case "ip":     return IpCountMapper.class;
        case "status": return StatusCodeCountMapper.class;
        case "hour":   return HourCountMapper.class;
        default:       return null;
    }
}
```

```java
// Job configuration and submission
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
```

`LogAnalyzerDriver` contains the `main()` method. It is the entry point for the entire MapReduce job.

It does the following in sequence:

1. **Validates arguments** — expects exactly three: the mode (`url`/`ip`/`status`/`hour`), the HDFS input path, and the HDFS output path.
2. **Selects the Mapper class** — `mapperClassForMode()` maps the mode string to the correct `Mapper` subclass. If the mode is unrecognized, it exits with an error.
3. **Creates a Job object** — `Job.getInstance(conf, ...)` creates a new Hadoop job with the given configuration. The name `"log-analyzer-" + mode` appears in the Hadoop web UI and logs.
4. **Wires up the components** — registers the Mapper class, the Combiner class, and the Reducer class. Also declares the output key type (`Text`) and output value type (`IntWritable`) so Hadoop knows how to serialize and route the data.
5. **Sets the input and output paths** — these are HDFS paths, not local filesystem paths. The input is the log file (or directory of log files). The output directory must not exist before the job runs; Hadoop creates it and writes one result file per reducer.
6. **Submits the job and waits** — `job.waitForCompletion(true)` submits the job to the cluster, streams progress to the console (the `true` enables verbose output), and blocks until the job finishes. The exit code is `0` on success or `2` on failure.

Analogy: A dependency injection configuration class — it wires up all the components and starts the application. Or simply `main()` in any Java program — the entry point that connects everything together and kicks off execution. You do not put business logic here; you just configure and launch.

---

## Glossary

- **MapReduce** — A programming model for parallel data processing. Data is transformed by many Mappers in parallel, then aggregated by Reducers. The framework handles all scheduling, parallelism, and data routing.

- **Mapper** — A function that processes one input record and emits zero or more key-value pairs. Many mappers run in parallel on different chunks of the input. You write this.

- **Reducer** — A function that receives all values for one key and produces a final output. Runs after the Shuffle & Sort phase. You write this.

- **Combiner** — An optional local reducer that runs on each mapper's machine before data is sent over the network. Reduces network traffic. Must be safe to run multiple times — only valid for associative and commutative operations like sum, max, and min (not average, for example).

- **Shuffle & Sort** — The automatic Hadoop phase between Map and Reduce. Collects all key-value pairs from all mappers across all machines, groups them by key, and sorts them. No developer code needed.

- **Key-value pair** — The unit of data in MapReduce. Every mapper emits pairs like `("/login", 1)`. Keys are grouped together during Shuffle & Sort; each reducer processes one key at a time.

- **Input split** — A chunk of the input file assigned to one mapper. Hadoop divides the file automatically based on HDFS block boundaries. Each mapper only sees its own split.

- **Job** — One end-to-end MapReduce execution: input file → mappers → shuffle → reducers → output file. Submitted to the cluster and tracked as a single unit of work.

- **IntWritable** — Hadoop's serializable wrapper for Java `int`. Hadoop must serialize values to bytes to send them over the network between mappers and reducers; Java's primitive `int` cannot be serialized by Hadoop's framework. `IntWritable` wraps an `int` and implements Hadoop's `Writable` interface so the framework can read and write it.

- **Text** — Hadoop's serializable wrapper for Java `String`. Same reason as `IntWritable` — Hadoop needs to serialize keys and values to route them across the network, and Java's `String` is not a `Writable`.

- **Optional&lt;T&gt;** — A Java standard library type that either contains a value of type `T` or is empty. Used by `LogParser` to safely represent "this line might not parse correctly" without returning `null`. The caller is forced to check `isPresent()` before accessing the value, making the possibility of a missing result explicit.

- **Context** — The Hadoop object passed into `map()` and `reduce()` methods. It represents the connection to the framework — you call `context.write(key, value)` to emit output, and the framework handles routing that output to the next phase.
