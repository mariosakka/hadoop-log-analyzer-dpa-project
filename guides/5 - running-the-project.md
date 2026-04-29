# Running the Project

## What this guide covers

This guide explains how to run the Hadoop log analyzer project from start to finish, walking through every command in sequence and explaining what each one does under the hood — no prior Hadoop experience required.

---

## Docker Compose

Docker Compose is a tool for starting multiple Docker containers at once from a single configuration file (`docker-compose.yml`). This project uses it to spin up the entire 6-container Hadoop cluster locally on your machine — no cloud account or remote server needed.

Analogy: Like running `docker-compose up` to start a local development environment with a web server, database, and cache — except here the "environment" is a full Hadoop cluster, complete with a distributed filesystem and a job scheduler.

---

## The Makefile

A Makefile defines named shortcuts for shell commands. Running `make <target>` executes that target's commands. You don't need to remember long Docker or Hadoop commands — just use `make`.

Analogy: Like `package.json` scripts in Node.js — `npm run build` is to `package.json` as `make build` is to the Makefile.

### Available targets

| Target | What it does |
|---|---|
| `make up` | Starts all 6 Docker containers in detached (background) mode. |
| `make down` | Stops and removes all containers, discarding any HDFS data stored inside them. |
| `make build` | Compiles the Java source code using Maven and produces the application JAR file. |
| `make web-build` | Builds the Spring Boot web application artifact from the repository root. |
| `make web` | Starts the Spring Boot + Thymeleaf mini web app from the repository root on `http://localhost:9090`. |
| `make generate-logs` | Runs `scripts/generate-logs.sh` to create a synthetic Apache-format access log at `sample-data/access.log`. |
| `make upload` | Runs `scripts/upload-input.sh` to copy the local log file into the HDFS distributed filesystem on the cluster. |
| `make run` | Runs `scripts/run-analysis.sh` to submit four MapReduce jobs (one per analysis mode) to the cluster. |
| `make results` | Runs `scripts/show-results.sh` to print the top-15 results for each analysis mode from HDFS output. |
| `make clean-hdfs` | Runs `scripts/clean-hdfs.sh` to delete `/input` and `/output` from HDFS without stopping the containers. |
| `make clean` | Deletes the compiled Maven build artifacts and the generated `sample-data/access.log` file from your local machine. |

---

## What a JAR file is

A JAR (Java ARchive) is a packaged, compiled Java application. Running `make build` compiles all the Java source files in the `app/` directory and produces `app/target/hadoop-log-analyzer-1.0.0.jar`. This JAR is then submitted to Hadoop to run the MapReduce job.

Analogy: Like a compiled binary or a Python wheel — it is the distributable artifact you get after building source code. The JAR contains all compiled classes and is self-contained; you hand it to Hadoop and Hadoop runs it across the cluster.

---

## Full command walkthrough

This section covers the complete first-run sequence in the correct order. Run these commands from the project root directory.

### `make up`

```bash
make up
```

This runs `docker compose up -d`, which starts all 6 containers that make up the Hadoop cluster in detached mode (the `-d` flag means "background" — your terminal stays usable).

The containers include:
- **namenode** — the master node that manages the HDFS filesystem metadata
- **datanodes** — the worker nodes that store actual file blocks
- **resourcemanager** — the scheduler that assigns cluster resources to jobs
- **nodemanagers** — the per-worker agents that execute job tasks
- **historyserver** — keeps records of completed jobs

After launching the containers, the underlying script calls `scripts/wait-for-hadoop.sh`. This script runs in a polling loop: every 3 seconds it tries to run `hdfs dfs -ls /` inside the namenode container. If the command succeeds, HDFS is ready and the script exits. If 180 seconds pass without success, the script times out and exits with an error. This prevents the subsequent steps from running before the cluster has fully initialised — a classic race-condition guard.

### `make build`

```bash
make build
```

This runs Maven inside the `app/` directory:

```bash
mvn -f app/pom.xml clean package
```

Maven compiles all Java source files, runs any tests, and packages the output into a single JAR at `app/target/hadoop-log-analyzer-1.0.0.jar`. This is the file that gets submitted to Hadoop later.

### `make web-build`

```bash
make web-build
```

This runs `scripts/web-build.sh`, which builds the Spring Boot mini web app artifact from the repository root.

### `make web`

```bash
make web
```

This runs `scripts/web-run.sh`, which starts the Spring Boot + Thymeleaf web app from the repository root on `http://localhost:9090`.

### `make generate-logs`

```bash
make generate-logs
```

This runs `scripts/generate-logs.sh`, which generates a synthetic Apache Combined Log Format access log and writes it to `sample-data/access.log` on your local machine.

By default it generates **3,262,000 log lines** (configurable via the `LOG_LINES` environment variable or by passing a count as the first argument to the script directly).

Each line is constructed by randomly selecting:
- An HTTP method from `GET`, `POST`, `PUT`, `DELETE`
- A URL from a pool of 12 realistic paths (e.g., `/`, `/login`, `/api/orders`, `/static/app.js`)
- A status code weighted to match real-world traffic patterns — 70% of requests get `200`, with the rest spread across `301`, `302`, `400`, `401`, `403`, `404`, `500`, `502`, and `503`
- A random response body size between 120 and 6,619 bytes
- A random timestamp for the date `25/Apr/2026` with a random hour, minute, and second
- A fully random IPv4 address as the client IP

A sample line looks like:

```
134.22.91.7 - - [25/Apr/2026:14:37:05 +0000] "GET /dashboard HTTP/1.1" 200 3842
```

### `make upload`

```bash
make upload
```

This runs `scripts/upload-input.sh`, which performs these steps in order:

1. **Checks that `sample-data/access.log` exists locally.** If the file is missing it prints an error and exits — you must run `make generate-logs` first.
2. **Waits for HDFS to be ready** by calling `wait-for-hadoop.sh` (the same polling loop described under `make up`).
3. **Creates the `/input` directory on HDFS** using `hdfs dfs -mkdir -p /input`. Note that `/input` is an HDFS path — it exists inside the distributed filesystem that lives across the cluster containers, not on your laptop.
4. **Removes any existing `/input/access.log` on HDFS** (silently, so reruns don't fail on an already-existing file).
5. **Copies the local file into the namenode container** at `/tmp/access.log` using `docker compose cp`.
6. **Puts the file from the container into HDFS** using `hdfs dfs -put`, which places it at the HDFS path `/input/access.log`.
7. **Cleans up the temporary copy** from the container's local filesystem.
8. **Lists the HDFS `/input` directory** to confirm the upload succeeded.

After this step, `/input/access.log` lives inside HDFS — distributed across the DataNode containers. It is not a file path on your local machine.

### `make run`

```bash
make run
```

This runs `scripts/run-analysis.sh`, which performs these steps:

1. **Checks that the JAR exists** at `app/target/hadoop-log-analyzer-1.0.0.jar`. If it is missing it prints an error telling you to run `make build` first.
2. **Waits for HDFS readiness** via `wait-for-hadoop.sh`.
3. **Checks that `/input/access.log` exists on HDFS.** If missing it tells you to run `make upload` first.
4. **Copies the JAR into the namenode container** at `/tmp/hadoop-log-analyzer-1.0.0.jar` so Hadoop can access it.
5. **Clears any old output directories** from HDFS (`/output/url-counts`, `/output/ip-counts`, `/output/status-counts`, `/output/hour-counts`) so the jobs don't fail on pre-existing output.
6. **Submits four MapReduce jobs**, one per analysis mode:

| Job | Mode argument | Output HDFS path |
|---|---|---|
| Count requests per URL | `url` | `/output/url-counts` |
| Count requests per IP address | `ip` | `/output/ip-counts` |
| Count requests per HTTP status code | `status` | `/output/status-counts` |
| Count requests per hour of day | `hour` | `/output/hour-counts` |

Each job is submitted with:
```bash
hadoop jar /tmp/hadoop-log-analyzer-1.0.0.jar com.example.hadooploganalyzer.LogAnalyzerDriver <mode> /input/access.log /output/<mode>-counts
```

Hadoop reads the input from HDFS, splits the work across the available nodes, runs the map and reduce phases, and writes the results back to HDFS under the corresponding output path.

7. **Removes the JAR from the namenode container** after all jobs complete.

### `make results`

```bash
make results
```

This runs `scripts/show-results.sh`, which prints the top-15 results for each of the four analysis modes directly to your terminal.

For each mode it:
- Reads the reducer output file from HDFS using `hdfs dfs -cat /output/<mode>-counts/part-r-*`
- Pipes the output through `sort -k2,2nr` to sort by the count column (second column) in descending numeric order
- Takes the top 15 lines with `head -n 15`

A sample output block looks like:

```
=== URL Counts (Top 15) (/output/url-counts) ===
/products	8923
/dashboard	8801
/login	8734
...
```

Each line in the raw output is a tab-separated pair: the key (URL, IP, status code, or hour) and the count produced by the reducer.

### `make clean-hdfs`

```bash
make clean-hdfs
```

This runs `scripts/clean-hdfs.sh`, which:

1. Waits for HDFS readiness.
2. Deletes `/input` and its contents from HDFS.
3. Deletes `/output` and its contents from HDFS.

The containers remain running — only the HDFS data is removed. Use this when you want to upload a different dataset and rerun the analysis without restarting the entire cluster.

### `make down`

```bash
make down
```

Runs `docker compose down`, which stops and removes all containers. Because HDFS data lives inside the containers (not on a mounted local volume), **all HDFS data is lost** when you run this. Your local files (`sample-data/access.log`, the JAR) are unaffected.

---

## HDFS paths

Paths like `/input/access.log` and `/output/url-counts/part-r-00000` are HDFS paths — they exist inside the Hadoop Distributed File System, which is spread across the DataNode containers. They are not paths on your laptop's filesystem.

To interact with HDFS directly without going through the Makefile:

```bash
# List files in the /input directory on HDFS
docker compose exec namenode hdfs dfs -ls /input

# Read the raw URL counts output from HDFS
docker compose exec namenode hdfs dfs -cat /output/url-counts/part-r-00000

# List all output directories
docker compose exec namenode hdfs dfs -ls /output
```

---

## The three web UIs

After running `make up`, the following browser UIs are available while the cluster is running:

- **`http://localhost:9870`** — **NameNode UI**: browse the HDFS filesystem visually, inspect which file blocks are stored on which DataNodes, and check overall HDFS health.
- **`http://localhost:8088`** — **ResourceManager UI**: see running jobs, queued jobs, and how cluster CPU/memory resources are being consumed. This is the first place to check when a job is running slowly or fails.
- **`http://localhost:19888`** — **HistoryServer UI**: browse completed job logs, timing breakdowns for each map and reduce task, and per-task counters. Useful for post-run performance analysis.

---

## Common troubleshooting

**Upload hangs or times out**
The cluster is not ready yet. Check which containers are running with `docker compose ps`. Look at the namenode logs for startup errors with `docker compose logs namenode`. Wait a moment and retry.

**"Input file not found" error on `make run`**
The log file has not been uploaded to HDFS yet. Run `make upload` before `make run`.

**"Jar not found" error**
The project has not been compiled yet. Run `make build` before `make run`.

**Job fails immediately**
Open the ResourceManager UI at `http://localhost:8088` — it shows the error message from the failed job application. You can also check `docker compose logs resourcemanager` for lower-level errors.

**Want to rerun after changing Java source code**
You only need to rebuild and rerun — no need to restart the cluster or re-upload data:
```bash
make build
make run
```

**Want to rerun with a freshly generated dataset**
Clear HDFS, generate new logs, upload them, and run:
```bash
make generate-logs && make clean-hdfs && make upload && make run
```

---

## Glossary

- **JAR file** — Java ARchive. A packaged, compiled Java application — the output of `mvn package`. You run it locally with `java -jar` or submit it to Hadoop with `hadoop jar`.
- **`-d` flag in `docker compose up -d`** — "Detached" mode. Starts containers in the background so your terminal is not blocked and remains usable.
- **HDFS path** — A file path inside the Hadoop Distributed File System (e.g., `/input/access.log`). Not a path on your laptop — the file is split into blocks and stored distributed across DataNode containers.
- **`part-r-00000`** — The naming convention for reducer output files in Hadoop. "r" means the file was written by a reducer (as opposed to a mapper), and "00000" is the partition number. Most single-reducer jobs produce exactly one output file per job.
- **Job submission** — Sending a compiled MapReduce program (JAR) to YARN for execution. YARN (the cluster resource manager) schedules the job, allocates containers on NodeManagers, and runs the map and reduce tasks across the cluster.
- **`mvn package`** — A Maven lifecycle command that compiles Java source code, runs unit tests, and packages the compiled classes into a JAR file.
- **NameNode** — The master node in a Hadoop cluster. It does not store file data — it stores the filesystem metadata: which files exist, how they are split into blocks, and which DataNodes hold each block.
- **DataNode** — A worker node in HDFS that physically stores file blocks. The cluster in this project has multiple DataNodes running as separate containers.
- **YARN / ResourceManager** — YARN (Yet Another Resource Negotiator) is Hadoop's job scheduling layer. The ResourceManager is its master process; it receives submitted jobs and allocates cluster resources to run them.
- **MapReduce** — The distributed computation model used by this project. The "map" phase processes each input line independently in parallel; the "reduce" phase aggregates the intermediate results. Hadoop handles distributing both phases across the cluster automatically.
