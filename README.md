# Distributed Web Log Analysis Using Hadoop MapReduce

## 1. Project Overview
This project builds a Docker Compose Hadoop mini-cluster and a Java MapReduce application that analyzes Apache/Nginx-style access logs from HDFS.

It supports four analyses:
- URL path counts (`url`)
- Client IP counts (`ip`)
- HTTP status code counts (`status`)
- Requests per hour (`hour`)

## 2. Why This Project Is Related to Distributed Systems
The workload is split across multiple Hadoop components and worker nodes:
- HDFS distributes file blocks across DataNodes.
- YARN schedules distributed map/reduce tasks across NodeManagers.
- MapReduce parallelizes processing by splitting input into partitions.

This is a direct example of distributed storage + distributed computation.

## 3. Hadoop vs Normal Databases
Hadoop is not a normal OLTP database like MySQL:
- MySQL is built for structured transactional application data and low-latency SQL reads/writes.
- Elasticsearch is optimized for indexed search and near-real-time analytics.
- Hadoop focuses on distributed storage of large files and batch processing.

Use Hadoop when batch processing very large datasets; use MySQL/Elasticsearch for their specific online workloads.

## 4. Architecture
```text
sample-data/access.log -> HDFS (/input/access.log)
                               |
                               v
                    MapReduce job (url/ip/status/hour)
                               |
                               v
                     HDFS (/output/<analysis>/part-r-*)
```

## 5. Docker Compose Services
- `namenode` (HDFS metadata + NameNode UI on `9870`)
- `datanode1`, `datanode2` (HDFS block storage)
- `resourcemanager` (YARN scheduler UI on `8088`)
- `nodemanager1`, `nodemanager2` (YARN task executors)
- `historyserver` (job history UI on `19888`, timeline on `8188`)

HDFS replication is configured to `2`.

## 6. How HDFS Stores the Input File
When `/input/access.log` is uploaded:
1. HDFS splits the file into blocks.
2. Blocks are distributed across DataNodes.
3. With replication factor 2, each block is stored on two nodes.
4. NameNode tracks metadata and block locations.

## 7. How MapReduce Processes the Logs
1. Input log file is stored in HDFS.
2. HDFS splits the file into blocks.
3. Hadoop assigns map tasks to process blocks.
4. Mappers emit intermediate key-value pairs such as `<URL, 1>`.
5. Hadoop shuffles and sorts intermediate data by key.
6. Reducers receive each key and all its values.
7. Reducers sum the values.
8. Final output is written back to HDFS.

## 8. Java Application Structure
`app/src/main/java/com/example/hadooploganalyzer/`
- `LogAnalyzerDriver.java`
- `parser/LogEntry.java`
- `parser/LogParser.java`
- `mapper/UrlCountMapper.java`
- `mapper/IpCountMapper.java`
- `mapper/StatusCodeCountMapper.java`
- `mapper/HourCountMapper.java`
- `reducer/SumReducer.java`

## 9. How to Run the Project
Prerequisites:
- Docker + Docker Compose plugin
- Java + Maven installed on host

Run:
```bash
make up
make build
make generate-logs
make upload
make run
make results
```

### Mini Web App (Spring Boot + Thymeleaf)
The `app` module now also includes a mini web interface for local log analysis.

Run it:
```bash
make web
```

Run web app + Hadoop containers together:
```bash
make web-with-hadoop
```

Open:
```text
http://localhost:9090
```

In the page, upload a `.log` file, pick mode (`url`, `ip`, `status`, `hour`), and click **Analyze**.
Default upload limit is `512MB` (configured in `app/src/main/resources/application.properties`).
The UI displays the top `20` rows per analysis to keep rendering responsive on large datasets.

Build web artifact only from root:
```bash
make web-build
```

Script equivalents:
```bash
./scripts/web-run.sh
./scripts/web-build.sh
```

## 10. Example Input
```text
127.0.0.1 - - [25/Apr/2026:14:12:01 +0300] "GET /login HTTP/1.1" 200 1234
```

## 11. Example Output
```text
/login	8321
/dashboard	7904
/api/orders	7450
```

```text
200	70124
404	2998
500	1011
```

## 12. Troubleshooting
Useful commands:
```bash
docker compose ps
docker compose logs namenode
docker compose logs resourcemanager
docker compose exec namenode hdfs dfs -ls /
docker compose exec namenode hdfs dfs -ls /input
docker compose exec namenode hdfs dfs -ls /output
docker compose exec namenode hdfs dfsadmin -report
docker compose exec namenode yarn application -list
docker compose down -v
```

If jobs fail, verify:
- `make build` produced `app/target/hadoop-log-analyzer-1.0.0.jar`
- `/input/access.log` exists in HDFS
- output directories were removed before reruns

## 13. How to Reset HDFS Volumes
To remove all persisted NameNode/DataNode data and start fresh:
```bash
docker compose down -v
docker compose up -d
```

To clear only HDFS paths without deleting Docker volumes:
```bash
make clean-hdfs
```

## 14. Optional Failure Demo
```bash
docker compose stop datanode2
make run
docker compose start datanode2
```

With replication factor `2` and only two DataNodes, availability depends on current block placement and timing. A three-DataNode setup provides a more reliable failure demonstration but is intentionally omitted to keep this project simple.
