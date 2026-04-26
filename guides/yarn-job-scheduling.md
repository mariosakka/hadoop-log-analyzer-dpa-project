# YARN Job Scheduling

## What this guide covers

This guide explains how YARN — Hadoop's resource management and job scheduling layer — schedules and runs jobs across the cluster. You will learn what each YARN component does, how they interact, and how they map to the containers in this project.

---

## Why you need a scheduler

When multiple jobs are submitted to a cluster at the same time, each one wants to use as much CPU and RAM as it can. Without something in the middle to coordinate them, both jobs might try to claim every available CPU core simultaneously, starving each other into poor performance or outright failure. Worse, a job might blindly send work to a machine that is already overloaded, while another machine sits completely idle.

A scheduler solves this by acting as a central authority. It tracks how many CPUs and how much RAM are available on every machine in the cluster. When a job arrives, the scheduler consults its view of the cluster, finds machines with free capacity, reserves the needed resources, and tells those machines to start running the job's tasks. No job can claim resources without going through the scheduler first.

Analogy: An OS thread scheduler — without it, threads would all fight for the CPU simultaneously. The OS scheduler decides which thread runs on which core and for how long, preventing starvation and ensuring fair use. YARN does the same thing, but across machines in a cluster instead of cores in one computer.

---

## What YARN is

YARN stands for Yet Another Resource Negotiator. It is the resource management and job scheduling layer built into Hadoop. You do not manage machines directly — you submit a job to YARN, and YARN figures out which machines have free CPU and RAM, reserves those resources, and starts the job's tasks on the appropriate machines. YARN is what turns a collection of separate machines into a unified computing cluster that feels like a single system from the user's perspective.

Analogy: Java's `ExecutorService` — you submit a `Runnable` or `Callable` to the executor service, and it picks a free thread from its pool and runs your task. You never choose which thread runs your code or manage thread lifecycle yourself. YARN does exactly the same thing, but instead of a pool of threads on one JVM, it manages a pool of machines across a network.

---

## ResourceManager

The ResourceManager is the master YARN process. It runs on exactly one machine in the cluster — in this project, that is the `resourcemanager` container. The ResourceManager maintains a global view of the entire cluster: it knows how much CPU and RAM every worker machine currently has available, and it knows which resources are already reserved for running tasks.

When you submit a job, the ResourceManager is the first thing that receives it. The ResourceManager decides where the job's tasks will run by consulting its resource map, finding workers with enough free capacity, and granting those resources to the job. Nothing runs in the cluster without the ResourceManager's approval.

Analogy: The manager of a `ThreadPoolExecutor` — it owns the thread pool, knows which threads are busy and which are free, and assigns each incoming task to a free worker. The ResourceManager is that manager, but operating over a pool of machines instead of a pool of threads.

The ResourceManager exposes a web UI at `http://localhost:8088` where you can see all currently running and queued jobs, along with a live view of cluster resource usage.

---

## NodeManager

A NodeManager is a YARN process that runs on every worker machine in the cluster. Its job is straightforward: it continuously reports its available CPU and RAM to the ResourceManager, and it launches task processes when the ResourceManager instructs it to. When a task finishes — successfully or with an error — the NodeManager reports the outcome back to the ResourceManager and frees the resources that task was using.

The NodeManager does not make scheduling decisions. It is a local agent that carries out instructions from the central ResourceManager. Each worker machine in the cluster runs exactly one NodeManager daemon.

Analogy: An individual worker thread in a thread pool — it sits idle waiting for work, executes a task when the pool manager assigns one, and signals completion when done. The NodeManager is that worker, but it is a whole machine process rather than a single thread.

In this project, `nodemanager1` and `nodemanager2` are the containers that each run a NodeManager daemon. These are the machines that physically execute mapper and reducer tasks.

---

## YARN Container (NOT a Docker container)

When the ResourceManager assigns work to a NodeManager, it does so by allocating a YARN Container. A YARN Container is a reserved slice of CPU and RAM on a specific NodeManager, set aside for one task to run in. It is important to understand that a YARN Container is entirely different from a Docker container. A Docker container is a simulated computer with filesystem and OS-level isolation — it is a process boundary. A YARN Container is purely a scheduling abstraction: a named reservation that says "this task is allowed to use at most X cores and Y megabytes of RAM on this machine." There is no extra isolation layer; it is just a resource budget enforced by the NodeManager.

Each running task — whether a mapper task or a reducer task — runs inside its own YARN Container. When the task finishes, the container is released and those resources become available again.

Analogy: A thread slot in a fixed-size thread pool — a reserved execution unit with a fixed resource budget (stack size, priority) that bounds what the task can consume. It is not a separate OS process with isolation; it is simply a controlled allocation of existing capacity.

---

## ApplicationMaster

When you submit a job to YARN, the ResourceManager does not manage that job's tasks directly from that point forward. Instead, YARN creates an ApplicationMaster specifically for your job. The ApplicationMaster is a coordinator process that lives for the duration of one job. It is responsible for negotiating containers from the ResourceManager on the job's behalf, distributing the job's tasks into those containers, monitoring task progress, and retrying any tasks that fail.

There is exactly one ApplicationMaster per running job. If you submit three jobs simultaneously, three ApplicationMasters are created, each managing its own job independently. The ResourceManager handles high-level resource allocation; the ApplicationMaster handles the internal coordination of one specific job.

This design keeps the ResourceManager simple and scalable — it does not need to track the internal details of every job running across every machine. That complexity is delegated to each job's own ApplicationMaster.

Analogy: A `CompletableFuture` orchestrator or a job-specific supervisor object — it manages the full lifecycle of one asynchronous job from submission to completion, handling retries and dependencies, while the underlying thread pool (the ResourceManager) simply provides execution capacity.

---

## HistoryServer

The HistoryServer is a YARN component that records completed job logs and performance metrics so you can inspect them after a job finishes. While a job is running, you can monitor it through the ResourceManager web UI. Once it completes, the ResourceManager no longer tracks it — the HistoryServer takes over and stores the job's timeline, task durations, error messages, and logs permanently (or until the logs are cleaned up).

The HistoryServer is the place to go when debugging a failed job or investigating why a job ran slowly. You can see exactly which tasks failed, what error they threw, how long each individual mapper or reducer took, and the full standard output and standard error logs.

Web UI: `http://localhost:19888`

---

## How this maps to the project

This project's cluster is made up of Docker containers, each running one or more Hadoop daemons. The YARN layer maps to these containers:

- `resourcemanager` container — runs the ResourceManager daemon. This is the central scheduler for the entire cluster. Its web UI at `http://localhost:8088` shows all running and queued jobs, resource usage, and cluster health in real time.

- `nodemanager1` and `nodemanager2` containers — each runs a NodeManager daemon. These are the worker machines. When YARN allocates containers to run mapper or reducer tasks, those tasks execute inside these two containers. The ResourceManager distributes work across both of them based on available resources.

- `historyserver` container — runs the HistoryServer daemon. Its web UI at `http://localhost:19888` lets you browse completed jobs, view task-level timing, and read full job logs.

When you run `make run`, four MapReduce jobs are submitted to YARN one after another. For each job, YARN creates an ApplicationMaster that negotiates containers on `nodemanager1` and `nodemanager2` to run the mapper and reducer tasks. You can watch the jobs appear in the ResourceManager UI while they run, and inspect their results in the HistoryServer UI after they complete.

---

## Glossary

**YARN** — Yet Another Resource Negotiator. Hadoop's scheduling and resource management layer — it decides which machines in the cluster run which tasks, and it manages CPU and RAM allocation so that jobs do not starve or overload one another.

**ResourceManager** — The central YARN process, running on one machine. It tracks available resources across all worker machines and is the authority that assigns tasks to free workers. Nothing runs in the cluster without its approval.

**NodeManager** — A YARN process running on each worker machine. It executes tasks when instructed by the ResourceManager, enforces the resource limits of each YARN Container, and reports resource availability and task completion back to the ResourceManager.

**YARN Container** — A reserved chunk of CPU and RAM on a NodeManager, allocated for one task. It is not a Docker container — it is a scheduling abstraction, not a process boundary or isolation layer. It simply defines the maximum resources one task is allowed to consume on that machine.

**ApplicationMaster** — A per-job coordinator process created by YARN when a job is submitted. It manages that job's full task lifecycle: requesting containers from the ResourceManager, assigning tasks to those containers, monitoring progress, and retrying failed tasks. There is one ApplicationMaster per running job.

**Job submission** — The act of sending a job (for example, a MapReduce program) to YARN for execution. YARN accepts the submission, creates an ApplicationMaster for the job, and schedules its tasks across the available worker machines.

**HistoryServer** — A YARN component that records completed job logs and performance data for later inspection. Once a job finishes and the ResourceManager stops tracking it, the HistoryServer becomes the place to look for task timings, error logs, and job-level metrics.
