# Leader Election with MongoDB TTL Leases

Spring Boot reference implementation for
[Leader Election with MongoDB TTL Leases](https://sanjuthomas.com/posts/2026-02-01-leader-election-with-mongodb/)
by Sanju Thomas.

## Dependencies

- **Spring Boot Web** — embedded Tomcat for Actuator HTTP endpoints
- **Spring Boot Actuator** — health and operational endpoints
- **Micrometer + Prometheus** — metrics export (`/actuator/prometheus`)
- **Spring Data MongoDB** — lease document storage
- **Spring Scheduling** — periodic lease renewal and batch execution (`@EnableScheduling`)
- **Lombok** — reduces boilerplate in configuration and domain classes

## Prerequisites

- Java 21+
- Maven 3.9+
- MongoDB (local or Atlas)

## Configuration

Key settings in [`application.yml`](src/main/resources/application.yml):

| Property | Default | Purpose |
| -------- | ------- | ------- |
| `MONGODB_URI` | `mongodb://localhost:27017/leader_election` | MongoDB connection string |
| `leader.node-id` | *(auto-generated)* | Unique node identity for lease ownership |
| `leader.job-id` | `daily-settlement-job` | Lease document `_id` |
| `leader.lease-duration-seconds` | `30` | Lease TTL duration |
| `leader.renew-interval-ms` | `10000` | How often the leader renews its lease |
| `leader.acquisition-retry-ms` | `2000` | How often standbys attempt to acquire leadership |
| `leader.batch-interval-ms` | `60000` | How often the batch job runs (leader only) |

If `leader.node-id` is not set, the application generates one from the hostname and a random suffix.

## Run

### Single instance

```bash
export MONGODB_URI=mongodb://localhost:27017/leader_election
mvn spring-boot:run
```

### Multiple instances (same machine)

Each instance needs a distinct **node ID** and **HTTP port**. Pass the node ID as a JVM system property:

```bash
export MONGODB_URI=mongodb://localhost:27017/leader_election

# Terminal 1
mvn spring-boot:run \
  -Dspring-boot.run.jvmArguments="-Dleader.node-id=node-a -Dserver.port=8080"

# Terminal 2
mvn spring-boot:run \
  -Dspring-boot.run.jvmArguments="-Dleader.node-id=node-b -Dserver.port=8081"
```

You can also set the node ID in `application.yml` or via environment variable (Spring relaxed binding):

```bash
export LEADER_NODE_ID=node-a
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8080
```

### Run from Cursor / VS Code

Preconfigured launch profiles are in [`.vscode/launch.json`](.vscode/launch.json):

- **LeaderElectionApplication** — default single instance
- **LeaderElection (node-a)** — `-Dleader.node-id=node-a`, port 8080
- **LeaderElection (node-b)** — `-Dleader.node-id=node-b`, port 8081

Open **Run and Debug** (`Cmd+Shift+D`), select a configuration, and press **F5**.

## Actuator

| Endpoint | Purpose |
| -------- | ------- |
| `/actuator/health` | Application health |
| `/actuator/metrics` | Micrometer metrics |
| `/actuator/prometheus` | Prometheus scrape endpoint |

Useful leadership metrics include `leader.status`, `lease.acquisition.attempts`, `lease.renewals`, and `lease.renewal.failures`.

## Tests

```bash
mvn test
```

Unit tests cover `LeaderElectionService`, `LeaseRenewalService`, `NodeIdentity`, and `BatchScheduler` using Mockito.

## Further reading

- [Leader Election with MongoDB TTL Leases](https://sanjuthomas.com/posts/2026-02-01-leader-election-with-mongodb/) — design, failure scenarios, and production considerations
