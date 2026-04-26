# What Is Hadoop?

This guide explains what Apache Hadoop is, why it exists, and how it is structured. By the end you will understand the core ideas well enough to make sense of everything else in this project.

---

## The Problem Hadoop Solves

A single computer has a hard ceiling: a fixed amount of disk space and a fixed number of CPU cores. Most of the time that ceiling is nowhere near your workload — but when you need to process 500 GB of web server logs and get the results in minutes rather than hours, one machine is simply not enough. Reading that much data sequentially from a single disk already takes longer than the time budget, and applying any meaningful computation on top makes the situation worse. You can buy a bigger machine, but at some point adding more RAM or more cores stops being cost-effective, and the problem keeps growing.

Analogy: imagine a library that holds one million books and you need to produce a summary of every book by end of day. One employee working alone would need years. Now split the library into sections and assign one employee to each section. Each person reads their portion, writes a short summary, and hands it in. A manager collects all the summaries and produces one final report. The total wall-clock time drops from years to hours. Hadoop applies exactly this idea to data.

---

## What "Distributed Computing" Means

Distributed computing means connecting multiple ordinary computers through a network and coordinating them so they work on the same problem at the same time. Each machine handles a piece of the data or a piece of the computation, and the results are combined into a single answer. To the outside world — and to you as a developer — the cluster looks and behaves like one system, even though it is physically many machines.

The key insight is that you do not need expensive specialist hardware. A cluster of ten cheap commodity servers can outperform one very expensive server for workloads that can be parallelised, and when you need more capacity you simply add more nodes to the cluster.

---

## What Hadoop Is

Apache Hadoop is an open-source software framework that gives you the infrastructure to run distributed computing workloads reliably on a cluster of machines. It does not do one thing — it is three separate systems that are designed to work together:

- **HDFS (Hadoop Distributed File System)** is the distributed hard drive of the cluster. Instead of storing a file on one machine's disk, HDFS splits the file into blocks and spreads those blocks across multiple machines, with copies kept for fault tolerance. HDFS is covered in detail in the storage guide.

- **YARN (Yet Another Resource Negotiator)** is the job scheduler and resource manager. When you submit a computation job, YARN decides which machines will run which parts of it and ensures the cluster's CPU and memory are allocated fairly. YARN is covered in detail in the automation guide.

- **MapReduce** is the programming model that lets you write distributed data-processing logic. You write two functions — a Map function that processes individual records and a Reduce function that combines the results — and Hadoop takes care of running those functions in parallel across the cluster. MapReduce is covered in detail in the MapReduce guide.

These three systems are independent. HDFS stores data. YARN schedules work. MapReduce is a way of expressing the work you want done. Together they form the platform this project runs on.

---

## This Project's Cluster

This project simulates a real Hadoop cluster using Docker. Each Docker container acts as a simulated computer: it has its own hostname, its own processes, and communicates with the other containers over a private network — exactly as real cluster nodes would communicate over a data-centre network. Running everything on your laptop through Docker means you get the experience of a multi-node cluster without needing multiple physical machines.

The cluster is made up of seven containers, each with a distinct role:

- **`namenode`** — manages the HDFS filesystem; it does not store file data itself but keeps a directory of where every block of every file is located across the cluster.
- **`datanode1`** — stores actual file data blocks on disk and serves them on request.
- **`datanode2`** — a second data-storage node; having two datanodes means blocks can be replicated so the cluster tolerates a single node failure.
- **`resourcemanager`** — the YARN component that schedules and assigns computation jobs across the cluster.
- **`nodemanager1`** — a YARN worker that executes the actual computation tasks assigned to it by the resource manager.
- **`nodemanager2`** — a second YARN worker, providing a second core of parallel execution capacity.
- **`historyserver`** — keeps a permanent log of completed jobs so you can inspect their status, timing, and output after they finish.

---

## Glossary

**Cluster** — A group of computers connected over a network and configured to work together as a single system. In this project the cluster is the set of Docker containers defined in `docker-compose.yml`.

**Node** — One individual machine (or simulated machine) inside a cluster. Each Docker container in this project is a node. Nodes communicate with each other over the cluster network.

**Distributed system** — Any system where multiple independent computers coordinate over a network to achieve a shared goal. Hadoop is one example. The defining characteristic is that no single machine holds all the data or does all the work.

**Docker container** — In this context, a Docker container is a simulated computer running on your laptop. It has its own operating system processes, its own hostname, and its own network identity, but it shares the underlying hardware with your host machine and with the other containers. For the purposes of learning Hadoop, treat each container as if it were a separate physical server.

**Daemon** — A long-running background process that starts when the system boots and keeps running silently, waiting to handle requests. If you are familiar with Windows Services or Linux systemd services, a daemon is the same idea. Every Hadoop role — the NameNode, the DataNodes, the ResourceManager — runs as a daemon inside its container.
