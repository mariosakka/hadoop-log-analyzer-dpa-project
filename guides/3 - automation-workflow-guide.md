Automation Workflow Guide
=========================

This guide explains how the shell scripts and Makefile targets orchestrate build, data generation, upload, execution, and result inspection.

Core automation concepts
------------------------

Makefile  
A Makefile defines named commands (targets) for repeatable workflows.

Shell script  
A shell script is an executable command sequence used to automate operational steps.

Exit-on-error mode  
```bash
set -euo pipefail
```
Alternative:

```bash
set -e
```

This stricter mode fails fast on command errors, unset variables, and pipeline failures.

Container command execution  
```bash
docker compose exec -T namenode ...
```
Alternative:

```bash
docker exec -i namenode ...
```

`docker compose exec` keeps commands anchored to the Compose project context.

Workflow targets
----------------

Cluster lifecycle  
```make
up:
	docker compose up -d
down:
	docker compose down
```
Starts or stops all cluster services.

Build lifecycle  
```make
build:
	mvn -f app/pom.xml -Dmaven.repo.local=$(MAVEN_REPO) clean package
```
Compiles Java code and produces the Java Archive package.

Data + processing lifecycle  
```make
generate-logs
upload
run
results
```
These targets represent the full demo pipeline from synthetic data to aggregated output.

Script behavior walkthrough
---------------------------

`wait-for-hadoop.sh`  
Polls Hadoop Distributed File System readiness by running `hdfs dfs -ls /` until success or timeout.

`generate-logs.sh`  
Generates synthetic access logs with:
1. random Internet Protocol addresses
2. random HyperText Transfer Protocol methods
3. predefined request paths
4. weighted status code distribution
5. random response sizes
6. randomized timestamps

`upload-input.sh`  
1. validates local input file presence
2. waits for cluster readiness
3. recreates `/input/access.log` in Hadoop Distributed File System
4. copies local file through the NameNode container

`run-analysis.sh`  
1. validates local Java Archive package
2. validates distributed input file
3. copies package into NameNode runtime path
4. removes previous output directories
5. runs four modes sequentially: `url`, `ip`, `status`, `hour`

`show-results.sh`  
Reads `part-r-*` outputs from Hadoop Distributed File System and prints top entries sorted by count.

`clean-hdfs.sh`  
Removes `/input` and `/output` directories in Hadoop Distributed File System for a fresh rerun.

Operational flow
----------------

Recommended full run:

1. `make up`
2. `make build`
3. `make generate-logs`
4. `make upload`
5. `make run`
6. `make results`

Reset flow:

1. `make clean-hdfs`
2. `make clean`
3. `make down`

Summary
-------

The automation layer turns a multi-step distributed pipeline into predictable commands. Each script has a narrow responsibility, and the Makefile composes them into a reproducible workflow suitable for demonstrations and repeated testing.
