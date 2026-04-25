Cluster and Storage Guide
=========================

This guide explains how the container cluster is assembled and how distributed storage and resource scheduling work in this project.

Core distributed concepts
-------------------------

Hadoop Distributed File System (HDFS)  
Hadoop Distributed File System is the distributed storage layer. It splits files into blocks and stores replicated copies across worker nodes.

Yet Another Resource Negotiator (YARN)  
Yet Another Resource Negotiator is the cluster resource scheduler and job execution coordinator for distributed processing.

NameNode  
The NameNode stores file system metadata such as file names, block locations, and permissions.

DataNode  
A DataNode stores actual file blocks and serves them to processing tasks.

ResourceManager  
The ResourceManager accepts job submissions and allocates compute containers for processing.

NodeManager  
A NodeManager runs on worker machines and starts processing containers assigned by the ResourceManager.

HistoryServer  
The HistoryServer exposes information about completed processing jobs.

Container orchestration
-----------------------

Service definition  
```yaml
services:
  namenode:
    image: bde2020/hadoop-namenode:2.0.0-hadoop3.2.1-java8
```
Alternative:

```yaml
services:
  namenode:
    build: ./images/namenode
```

In this project, services use stable prebuilt images so setup is fast and reproducible.

Service startup preconditions  
```yaml
environment:
  - SERVICE_PRECONDITION=namenode:8020 namenode:9870 datanode1:9864 datanode2:9864
```
Alternative:

```yaml
depends_on:
  - namenode
  - datanode1
  - datanode2
```

Preconditions wait for actual network endpoints, which is stronger than container start order alone.

Automatic recovery  
```yaml
restart: on-failure
```
Alternative:

```yaml
restart: always
```

`on-failure` retries failed critical services without forcing restart loops when containers are intentionally stopped.

Storage and scheduling configuration
------------------------------------

Default distributed file system endpoint  
```env
CORE_CONF_fs_defaultFS=hdfs://namenode:8020
```
This tells every container to use the NameNode as the file system entry point.

Replication factor  
```env
HDFS_CONF_dfs_replication=2
```
Each block is stored twice, matching the two DataNodes in this cluster.

NameNode startup stabilization  
```env
HDFS_CONF_dfs_namenode_safemode_extension=0
```
This reduces extra safe mode delay after block thresholds are reached, so dependent services can start sooner.

YARN ResourceManager endpoints  
```env
YARN_CONF_yarn_resourcemanager_hostname=resourcemanager
YARN_CONF_yarn_resourcemanager_address=resourcemanager:8032
```
These values ensure clients and workers can find the scheduler reliably inside the container network.

Map and Reduce shuffle service  
```env
YARN_CONF_yarn_nodemanager_aux___services=mapreduce_shuffle
YARN_CONF_yarn_nodemanager_aux___services_mapreduce_shuffle_class=org.apache.hadoop.mapred.ShuffleHandler
```
Shuffle is the phase that transfers mapper output to reducers. Without this auxiliary service, reducers cannot receive mapper partitions.

Cluster behavior walkthrough
----------------------------

1. `docker compose up -d` starts containers on one bridge network.
2. NameNode and DataNodes initialize distributed storage.
3. ResourceManager starts after NameNode and DataNode endpoints are reachable.
4. NodeManagers register to ResourceManager and expose worker capacity.
5. Job submissions use YARN for execution and HDFS for input/output paths.
6. Results are written to `/output/*` in Hadoop Distributed File System.

Summary
-------

The cluster uses a clear separation of roles: Hadoop Distributed File System for storage and Yet Another Resource Negotiator for compute scheduling. The project configuration is tuned for reliability in a small multi-container environment, with explicit endpoint configuration, block replication, and automatic recovery on startup failures.
