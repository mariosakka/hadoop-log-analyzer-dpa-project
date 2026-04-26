# HDFS Distributed Storage

## What this guide covers

This guide explains what the Hadoop Distributed File System (HDFS) is and how it stores files across multiple machines. By the end you will understand every storage-related concept this project depends on.

---

## What a regular filesystem is

Before looking at HDFS it helps to start with something familiar. On your laptop, files live on a single disk. You navigate to them using paths like `/home/user/file.txt` or `C:\Users\user\file.txt`. The operating system handles all the reading and writing: you call `open()`, the OS talks to the disk driver, and bytes come back. The whole thing looks and feels like one flat namespace of folders and files, because it is — everything is physically on the same piece of hardware. This single-machine, single-disk setup is the baseline that HDFS improves upon.

---

## The problem with one disk

A single disk works fine for everyday use, but it breaks down in three ways as data grows.

**Size.** Every disk has a physical capacity limit. If your access logs total 500 GB and your disk holds 256 GB, you simply cannot store the file. Buying a bigger disk helps temporarily, but there is always a ceiling.

**Speed.** Reading a huge file from one disk is bounded by that disk's read speed — often a few hundred megabytes per second at best. Processing a terabyte of logs sequentially on one machine takes hours. The bottleneck is hardware, not your code.

**Reliability.** If the disk fails, every file on it is gone. A single disk is a single point of failure. For data that matters, one copy on one machine is not acceptable.

All three problems grow worse as data grows. HDFS was designed specifically to solve all three at once.

---

## What HDFS is

HDFS stands for Hadoop Distributed File System. From the outside it looks and feels exactly like a normal filesystem — you still use paths like `/input/access.log`, you still issue commands to read or write files, and you still see a familiar tree of directories. Under the hood, however, HDFS does something different: it splits every file into fixed-size chunks called **blocks** and stores those blocks across multiple machines in a cluster. No single machine holds the whole file; the cluster as a whole does.

Analogy: Think of Elasticsearch splitting an index into shards. Each shard lives on a different node, queries fan out to all shards in parallel, and to the application it looks like one unified index. HDFS works the same way — blocks are spread across nodes, reads happen in parallel, and to your MapReduce job it looks like one big file.

---

## Blocks

HDFS splits every file into blocks. The default block size is 128 MB. A 500 MB file becomes roughly four blocks; a 10 GB file becomes around eighty blocks. Each block is an independent unit that gets stored on its own machine (called a DataNode, explained next). Because blocks are independent, multiple blocks of the same file can be read at the same time by different machines in parallel, which is what gives HDFS its speed advantage over reading a single file from a single disk.

Analogy: Think of Elasticsearch shards again. Each shard is a self-contained piece of the index that lives on its own node, and you can query multiple shards simultaneously. HDFS blocks are the same idea applied to raw file storage — each block is a self-contained piece of the file, independent of the others.

---

## The NameNode

The NameNode is the brain of HDFS, but it does not store any file content. What it stores is **metadata**: the names and directory structure of all files, the list of blocks that make up each file, and the address of which DataNode currently holds each block. When you ask HDFS for a file, the NameNode is the first thing you contact. It looks up the file, finds its blocks, and tells you which DataNodes to go to. You then contact those DataNodes directly to get the actual bytes.

Because the NameNode holds only metadata, it stays lightweight even when the cluster stores petabytes of data. There is typically one NameNode per cluster (or a small standby pair for high availability).

Analogy: Think of a database catalog or index table. A catalog entry for a table tells you which tablespace, which datafile, and which page range the rows live in — but the catalog row itself contains none of the actual row data. The NameNode is that catalog. Alternatively, think of an Elasticsearch master node that tracks which shard lives on which data node: it knows the map, but the data is elsewhere.

---

## DataNodes

DataNodes are the storage workers of HDFS. Each DataNode is a machine (or container) that stores actual block data on its local disk and reports its status to the NameNode at regular intervals. Adding more DataNodes to a cluster increases total storage capacity and increases parallel read throughput, because more machines can serve blocks simultaneously. When you read a file, the NameNode gives you a list of DataNode addresses, and your client (or MapReduce task) contacts those DataNodes directly to stream the blocks. The NameNode is not involved in the actual data transfer at all.

Analogy: Think of the actual table rows in a relational database. The index or catalog entry tells you where the rows are, but the rows themselves — the real data — live in the heap pages on disk. DataNodes are those heap pages: the place where the real content lives, as opposed to the pointer structure that leads you there.

---

## Replication

HDFS does not store each block just once. It copies every block to multiple DataNodes. The number of copies is called the **replication factor**. With a replication factor of 2, every block exists on 2 different DataNodes simultaneously. If one DataNode goes offline or its disk fails, the NameNode detects the missing copy (via missed heartbeats from the DataNode) and instructs another DataNode that still has the block to make a fresh copy on a healthy machine, restoring the replication count. The user never notices the failure.

This project uses a replication factor of 2, which means every block of the uploaded access log is stored on both `datanode1` and `datanode2`.

Analogy: Think of database read replicas. A primary database has one or more replicas: exact copies of the data, kept on separate machines. If the primary dies, a replica takes over and no data is lost. HDFS replication is the same concept — extra copies on separate machines so that hardware failure does not mean data loss.

---

## How this maps to the project

This project runs its HDFS cluster as a set of Docker containers, each playing a specific role.

The `namenode` container runs the NameNode daemon — a long-running background process that manages all HDFS metadata. Its web UI is available at `http://localhost:9870`, where you can browse the HDFS directory tree, inspect individual files, and see exactly how many blocks each file has and which DataNodes hold them.

The `datanode1` and `datanode2` containers each run a DataNode daemon. These are the machines that actually store file content on their local (container) filesystems.

When you run `make upload`, the access log is transferred into HDFS. Here is what happens step by step: the HDFS client contacts the NameNode to create the file entry and learn where to send the blocks; the client then streams the blocks directly to `datanode1` and `datanode2`; because the replication factor is 2, every block ends up on both DataNodes; and the NameNode updates its metadata to record all of this. From that point on, any job that reads the file can get its blocks from either DataNode in parallel.

---

## Glossary

**HDFS** — Hadoop Distributed File System. A filesystem that stores files split into fixed-size blocks across multiple machines, making it appear to the user as one large, unified disk.

**Block** — A fixed-size chunk of a file (128 MB by default in HDFS). Large files are divided into many blocks; each block is stored independently on a DataNode, allowing parallel reads and easy replication.

**NameNode** — The metadata manager of HDFS. It knows the name of every file, the list of blocks each file consists of, and which DataNode holds each block. It does not store file content itself; it only stores the map that points you to the content.

**DataNode** — A storage worker in HDFS. It stores the actual file blocks on its local disk and periodically sends a heartbeat to the NameNode to confirm it is alive and to report which blocks it currently holds.

**Replication factor** — The number of copies HDFS keeps of each block across different DataNodes. A replication factor of 2 means every block is stored on 2 separate machines, so the data survives the failure of any single DataNode.

**Fault tolerance** — The ability of a system to continue operating correctly even when one or more of its components fail. HDFS achieves fault tolerance through replication: because each block has multiple copies on different machines, no single hardware failure causes data loss.

**Metadata** — Data about data. In HDFS, metadata is information such as file names, directory structure, file sizes, block IDs, and block locations. Metadata describes the file without being the file content itself. The NameNode stores only metadata.

**Daemon** — A long-running background process that sits quietly and handles requests as they arrive. The NameNode daemon and each DataNode daemon are always-running processes that respond to HDFS read, write, and management requests. They are equivalent to a Windows Service or a Linux `systemd` service — you start them once and they keep running until you explicitly stop them.
