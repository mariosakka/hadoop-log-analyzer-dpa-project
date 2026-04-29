SHELL := /bin/bash
JAR_FILE := app/target/hadoop-log-analyzer-1.0.0.jar
MAVEN_REPO ?= .m2

.PHONY: up down build generate-logs upload run results clean-hdfs clean web web-build web-with-hadoop

up:
	docker compose up -d

down:
	docker compose down

build:
	mvn -f app/pom.xml -Dmaven.repo.local=$(MAVEN_REPO) clean package

web-build:
	MAVEN_REPO=$(MAVEN_REPO) ./scripts/web-build.sh

web:
	MAVEN_REPO=$(MAVEN_REPO) ./scripts/web-run.sh

web-with-hadoop: up
	$(MAKE) web MAVEN_REPO=$(MAVEN_REPO)

generate-logs:
	./scripts/generate-logs.sh

upload:
	./scripts/upload-input.sh

run:
	./scripts/run-analysis.sh

results:
	./scripts/show-results.sh

clean-hdfs:
	./scripts/clean-hdfs.sh

clean:
	mvn -f app/pom.xml -Dmaven.repo.local=$(MAVEN_REPO) clean
	rm -f sample-data/access.log
