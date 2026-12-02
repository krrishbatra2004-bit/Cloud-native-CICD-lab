# Cloud-Native CI/CD Pipeline Lab (`order-service`)

End-to-end Continuous Integration and Continuous Deployment (CI/CD) pipeline built from scratch for a stateless Java 17 Spring Boot microservice (`order-service`), using **GitHub Codespaces**, **Apache Maven**, **Multi-Stage Docker**, **GitHub Actions**, **GitHub Container Registry (GHCR)**, and **Kubernetes (`k3d` + `kubectl`)**.

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Lab Objectives](#lab-objectives)
3. [Technology Stack](#technology-stack)
4. [Architecture & CI/CD Pipeline Workflow](#architecture--cicd-pipeline-workflow)
5. [Repository Structure](#repository-structure)
6. [Spring Boot API Endpoints](#spring-boot-api-endpoints)
7. [Local & Codespaces Setup](#local--codespaces-setup)
8. [Maven Build & Testing](#maven-build--testing)
9. [Docker Build & Non-Root Execution](#docker-build--non-root-execution)
10. [Kubernetes Deployment (`k3d`)](#kubernetes-deployment-k3d)
11. [GitHub Actions & GHCR Strategy](#github-actions--ghcr-strategy)
12. [Fault-Injection Drill (Quality Gate)](#fault-injection-drill-quality-gate)
13. [Kubernetes Rollback Procedure](#kubernetes-rollback-procedure)
14. [Troubleshooting](#troubleshooting)
15. [Final Verification Checklist](#final-verification-checklist)

---

## Project Overview

This repository implements an automated, terminal-first CI/CD pipeline without manual web-console deployments ("ClickOps"):
- Every push or Pull Request targeting `main` triggers automated compilation and JUnit 5 MockMvc unit tests.
- Successful pushes to `main` build a hardened, non-root multi-stage Docker image tagged with the immutable short Git commit SHA and publish it to GHCR (`ghcr.io`).
- A downstream CD job provisions an ephemeral `k3d` Kubernetes cluster, configures a Kubernetes `docker-registry` pull secret (`ghcr-secret`) using `GITHUB_TOKEN`, performs a zero-downtime `RollingUpdate` deployment (`maxUnavailable: 0`, `maxSurge: 1`), and validates `/api/v1/status` via an HTTP smoke test.

---

## Lab Objectives

- Enforce an automated **CI Quality Gate** using Maven and JUnit 5 MockMvc tests so broken code cannot progress to container publishing or deployment.
- Package the microservice using a **Multi-Stage Dockerfile** with Maven dependency layer caching and an unprivileged non-root runtime user (`appuser`).
- Publish **immutable container artifacts** tagged with the short Git commit SHA (`git rev-parse --short HEAD`) to GHCR.
- Deploy with **zero-downtime Kubernetes rolling updates**, HTTP readiness/liveness probes (`/healthz`), and resource requests/limits.
- Verify resilience through a **Fault-Injection Pull Request drill** and a **Kubernetes Rollback drill** (`kubectl rollout undo`).

---

## Technology Stack

| Layer | Technology | Version / Configuration |
|---|---|---|
| Language & Runtime | Java (Eclipse Temurin) | Java 17 |
| Framework | Spring Boot | 3.2.5 (`spring-boot-starter-web`, `spring-boot-starter-test`) |
| Build Tool | Apache Maven | 3.9.6 |
| Testing | JUnit 5 & Spring MockMvc | Automated HTTP & JSON assertions |
| Containerization | Docker (Multi-Stage) | `maven:3.9.6-eclipse-temurin-17-alpine` -> `eclipse-temurin:17-jre-alpine` |
| CI/CD Automation | GitHub Actions | `unit-test` -> `build-and-push` -> `deploy-k3d` |
| Container Registry | GitHub Container Registry | `ghcr.io/krrishbatra2004-bit/cloud-native-cicd-lab:<short-sha>` |
| Orchestration | Kubernetes (`k3d` + `kubectl`) | 2 replicas, NodePort `30080` mapped to host `8081` |
| Dev Environment | GitHub Codespaces | `.devcontainer/devcontainer.json` (Java 17, DinD, kubectl, k3d) |

---

## Architecture & CI/CD Pipeline Workflow

```mermaid
flowchart LR
    A["1. Source & Commit\nGit Push / PR to main"] --> B["2. CI Quality Gate\nmvn -B clean test\n(JUnit 5 + MockMvc)"]
    B -->|Pass on PR| P["PR Gate Passed\n(No Image Push)"]
    B -->|Fail| X["Pipeline Blocked\n(Push & Deploy Skipped)"]
    B -->|Pass on main| C["3. Container Build\nMulti-Stage Dockerfile\nNon-Root appuser"]
    C --> D["4. Artifact Push\nghcr.io/...:<short-sha>"]
    D --> E["5. CD Rollout\nEphemeral k3d Cluster\nRollingUpdate + Smoke Test"]
```

### Local `k3d` vs. Ephemeral GitHub Actions Deployment

| Aspect | Local / Codespaces `k3d` (`local-cicd`) | GitHub Actions `deploy-k3d` (`cicd-lab`) |
|---|---|---|
| **Cluster Lifetime** | Persistent during your Codespace/local session | Ephemeral; created fresh per workflow run and destroyed afterward |
| **Image Source** | Locally built `order-service:1.0.0-local` loaded via `k3d image import` | Pulled from `ghcr.io/krrishbatra2004-bit/cloud-native-cicd-lab:<short-sha>` |
| **Registry Auth** | Placeholder `ghcr-secret` (image already present locally with `IfNotPresent`) | Real `ghcr-secret` created from `${{ secrets.GITHUB_TOKEN }}` (`packages: read`) |
| **Version Env (`APP_VERSION`)** | `1.0.0-local` | Short Git commit SHA (`<short-sha>`) |

---

## Repository Structure

```text
cloud-native-cicd-lab/
├── .devcontainer/
│   └── devcontainer.json          # Codespaces Dev Container (Java 17, DinD, kubectl, k3d)
├── .github/
│   └── workflows/
│       └── ci-cd.yml              # 3-stage GitHub Actions pipeline
├── k8s/
│   └── deployment.yaml            # Kubernetes Deployment (2 replicas) & NodePort Service
├── src/
│   ├── main/java/com/cloudlab/app/
│   │   └── OrderApplication.java  # Spring Boot REST controller (/api/v1/status, /healthz)
│   └── test/java/com/cloudlab/app/
│       └── OrderApplicationTest.java # JUnit 5 MockMvc tests
├── .dockerignore
├── .gitignore
├── Dockerfile                     # Multi-stage build + non-root runtime user
├── pom.xml                        # Maven build descriptor (Spring Boot 3.2.5, Java 17)
├── README.md
└── verification-log.txt           # Actual terminal & CI/CD execution evidence
```

---

## Spring Boot API Endpoints

### `GET /api/v1/status`
Returns service identity, operational state, and the version read from the `APP_VERSION` environment variable (defaulting to `1.0.0-local`).

```json
{
  "service": "order-service",
  "status": "OPERATIONAL",
  "version": "1.0.0-local"
}
```

### `GET /healthz`
Stateless health endpoint used by Kubernetes `readinessProbe` and `livenessProbe`.

```json
{
  "probe": "READY"
}
```

---

## Local & Codespaces Setup

The recommended execution environment is **GitHub Codespaces**, which automatically provisions Java 17, Maven, Docker-in-Docker, `kubectl`, and `k3d` via `.devcontainer/devcontainer.json`.

Verify toolchain versions in your Codespace terminal:

```bash
java -version
mvn -version
docker --version
kubectl version --client
k3d version
git --version
gh --version
```

---

## Maven Build & Testing

Compile and execute the JUnit 5 MockMvc test suite:

```bash
mvn -B clean test
```

---

## Docker Build & Non-Root Execution

The `Dockerfile` separates compilation (`maven:3.9.6-eclipse-temurin-17-alpine`) from runtime (`eclipse-temurin:17-jre-alpine`), caches Maven dependencies (`mvn -B dependency:go-offline`) before copying `src/`, and runs the JVM as unprivileged user `appuser` with container-aware memory flags (`-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0`).

```bash
# Build image
docker build -t order-service:1.0.0-local .

# Run container
docker run -d \
  --name test-order \
  -p 8080:8080 \
  -e APP_VERSION=1.0.0-local \
  order-service:1.0.0-local

# Verify API and non-root execution
curl -s http://localhost:8080/api/v1/status
docker exec test-order whoami   # Expected: appuser

# Clean up test container
docker rm -f test-order
```

---

## Kubernetes Deployment (`k3d`)

```bash
# 1. Create local k3d cluster mapping host port 8081 -> NodePort 30080
k3d cluster create local-cicd -p "8081:30080@server:0" --wait

# 2. Import locally built image into k3d
k3d image import order-service:1.0.0-local -c local-cicd

# 3. Create placeholder imagePullSecret referenced by k8s/deployment.yaml
kubectl create secret docker-registry ghcr-secret \
  --docker-server=ghcr.io \
  --docker-username=local \
  --docker-password=local \
  --dry-run=client -o yaml | kubectl apply -f -

# 4. Render placeholders and apply manifest
sed -e "s|IMAGE_PLACEHOLDER|order-service:1.0.0-local|g" \
    -e "s|VERSION_PLACEHOLDER|1.0.0-local|g" \
    k8s/deployment.yaml | kubectl apply -f -

# 5. Verify rollout, pods, service, and smoke endpoint
kubectl rollout status deployment/order-service
kubectl get pods -l app=order-service
kubectl get services
curl -s http://localhost:8081/api/v1/status
```

---

## GitHub Actions & GHCR Strategy

`.github/workflows/ci-cd.yml` defines three chained jobs:
1. **`unit-test`**: Runs on every push and PR to `main`. Executes `mvn -B clean test` with Temurin JDK 17 and Maven dependency caching.
2. **`build-and-push`**: `needs: unit-test`, runs only on pushes to `main` (`packages: write`). Computes `short_sha` via `git rev-parse --short HEAD`, logs into `ghcr.io` with `GITHUB_TOKEN`, and pushes `ghcr.io/<owner>/<repo>:<short_sha>` (lowercased as required by GHCR).
3. **`deploy-k3d`**: `needs: build-and-push` (`packages: read`). Installs `k3d`, creates `cicd-lab`, creates the `ghcr-secret` `docker-registry` secret from `GITHUB_TOKEN` (so private GHCR images can be pulled inside the cluster), injects the exact SHA image and version into `k8s/deployment.yaml`, verifies rollout, and runs an HTTP smoke test against `http://localhost:8081/api/v1/status`.

> **Manual Correction Note:** The lab manual's `k8s/deployment.yaml` and `deploy-k3d` job did not include `imagePullSecrets` for private GHCR packages. This implementation adds `imagePullSecrets: [{ name: ghcr-secret }]` to `k8s/deployment.yaml`, grants `packages: read` to `deploy-k3d`, and creates `ghcr-secret` dynamically from `GITHUB_TOKEN` without committing any credentials.

---

## Fault-Injection Drill (Quality Gate)

To prove invalid code is blocked before container publishing:

```bash
git checkout main
git pull origin main
git checkout -b test/broken-status
# Change "OPERATIONAL" -> "DEGRADED" in OrderApplication.java (leave tests unchanged)
git add src/main/java/com/cloudlab/app/OrderApplication.java
git commit -m "test: simulate failed quality gate"
git push origin test/broken-status
gh pr create --fill
```

Expected outcome: `unit-test` fails on `shouldReturnOperationalStatus()`, while `build-and-push` and `deploy-k3d` are skipped. Do not merge the broken PR.

---

## Kubernetes Rollback Procedure

Simulate a broken image rollout and recover with `kubectl rollout undo`:

```bash
# 1. Inject invalid image tag
kubectl set image deployment/order-service order-service=order-service:broken-tag

# 2. Observe rollout stall (readiness probe prevents traffic switchover)
kubectl rollout status deployment/order-service --timeout=60s
kubectl rollout history deployment/order-service

# 3. Roll back to previous working revision
kubectl rollout undo deployment/order-service

# 4. Verify healthy recovery
kubectl rollout status deployment/order-service
kubectl get pods -l app=order-service
curl -s http://localhost:8081/api/v1/status
```

---

## Troubleshooting

- **Maven Central HTTP 429 during `docker build`**: Transient rate limiting on `repo.maven.apache.org` inside `RUN mvn -B dependency:go-offline`. Re-running the failed GitHub Actions job resolves it.
- **`ErrImagePull` / `ImagePullBackOff` in `k3d`**: Ensure `ghcr-secret` exists in the target namespace (`kubectl get secret ghcr-secret`) and that `deploy-k3d` has `packages: read` permission. For local `k3d`, ensure `k3d image import` was run and `imagePullPolicy: IfNotPresent` is set.
- **GHCR uppercase repository name error**: GHCR rejects uppercase characters in image names; the workflow lowercases `IMAGE_URI` before `docker build`/`docker push` and `kubectl apply`.

---

## Final Verification Checklist

- [x] GitHub repository created and populated (`Cloud-native-CICD-lab`)
- [x] `.devcontainer/devcontainer.json` configured for Java 17, DinD, `kubectl`, `k3d`
- [x] Spring Boot 3.2.5 microservice (`/api/v1/status`, `/healthz`) and JUnit 5 MockMvc tests implemented
- [x] Multi-stage `Dockerfile` with dependency caching and non-root `appuser`
- [x] GitHub Actions 3-stage pipeline executed end-to-end (`unit-test` -> `build-and-push` -> `deploy-k3d`)
- [x] Immutable Git SHA image published to GHCR and deployed to ephemeral `k3d` with HTTP smoke test passing
- [x] Fault-injection Pull Request (`test/broken-status`, PR #1) blocked by `unit-test` quality gate
- [ ] Local/Codespaces interactive verification (`mvn -B clean test`, local `docker exec ... whoami`, local `k3d` + `kubectl rollout undo` drill) — see `verification-log.txt` for details
