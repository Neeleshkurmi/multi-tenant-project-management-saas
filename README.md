# Multi-Tenant Project Management API

A REST API for managing tenants, projects, project members, tasks, comments, and activity history. The application uses Spring Boot, Spring Security with JWT bearer tokens, Spring Data JPA, and MySQL. Tenant context is used to scope tenant-owned data.

## Features

- Register and log in users, then select a tenant.
- Create, update, list, and archive projects.
- Create, update, search, filter, transition, and archive project tasks.
- Manage task comments and view activity history.
- Invite users to a tenant and accept or revoke invitations.
- Expose application health and Prometheus metrics through Spring Boot Actuator.

## Requirements

- Java 17
- MySQL 8 or a compatible MySQL server
- Docker Compose (optional, for Prometheus and Grafana)

The repository includes Maven Wrapper scripts, so a separate Maven installation is not required.

## Run locally

1. Create a MySQL database named `pms` (or configure another database URL).
2. Set the database and JWT signing-key environment variables described below.
3. Start the application from the repository root:

```bash
./mvnw spring-boot:run
```

On Windows PowerShell, use:

```powershell
.\mvnw.cmd spring-boot:run
```

The API runs at `http://localhost:8080` by default.

### Configuration

The application reads these settings from `src/main/resources/application.yaml`:

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:mysql://localhost:3306/pms` | JDBC URL for MySQL |
| `DATABASE_USER` | `root` | MySQL username |
| `DATABASE_PASSWORD` | `root` | MySQL password |

Configure the JWT signing secret in the `security.jwt.secret` application property. Use a private, sufficiently strong secret supplied through your deployment's secret-management mechanism; do not commit production secrets.

**Database note:** the current JPA configuration uses `ddl-auto: create`, which recreates the schema on application startup and can delete existing data. Change this setting to a migration-based strategy before using a database whose data must be kept.

## API overview

Protected endpoints require an `Authorization: Bearer <token>` header. Register and log in using the public authentication endpoints first. Tenant selection is available at `POST /api/auth/select-tenant`.

| Method | Path | Purpose | Authentication |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Register a user | Public |
| `POST` | `/api/auth/login` | Log in and obtain an access token | Public |
| `POST` | `/api/auth/select-tenant` | Select a tenant | Required |
| `GET`, `POST` | `/api/projects` | List or create projects | Required |
| `GET`, `PUT`, `DELETE` | `/api/projects/{projectId}` | Get, update, or archive a project | Required |
| `GET`, `POST` | `/api/projects/{projectId}/tasks` | List or create project tasks | Required |
| `GET` | `/api/projects/{projectId}/tasks/{taskId}` | Get a project task | Required |
| `PUT` | `/api/tasks/{taskId}` | Update a task | Required |
| `PATCH` | `/api/tasks/{taskId}/status` | Change task status | Required |
| `DELETE` | `/api/tasks/{taskId}` | Archive a task | Required |
| `POST` | `/api/tenant-invitations` | Invite a user to a tenant | Required |
| `GET` | `/api/tenant-invitations?tenantId={id}` | List tenant invitations | Required |
| `POST` | `/api/tenant-invitations/accept` | Accept an invitation | Required |
| `DELETE` | `/api/tenant-invitations/{invitationId}` | Revoke an invitation | Required |

Task listing supports optional `status`, `assigneeId`, and `search` filters, plus `page` (default `0`) and `size` (default `20`, maximum `100`) pagination parameters. See the controllers and DTOs under `src/main/java/com/example/pms` for request and response fields.

## Monitoring

The application exposes Actuator health, metrics, and Prometheus endpoints under `/actuator` (including `/actuator/health` and `/actuator/prometheus`). Start the included Prometheus and Grafana services from the monitoring directory:

```bash
cd monitoring
docker compose up -d
```

Prometheus is available at `http://localhost:9090` and Grafana at `http://localhost:3000`. The monitoring directory contains scrape configuration, recording rules, provisioned dashboards, and k6 load scripts. Run the application before starting a scrape or load test. Use local-only credentials and settings for development monitoring.

## Tests

Run the Maven test suite with:

```bash
./mvnw test
```

On Windows PowerShell:

```powershell
.\mvnw.cmd test
```

Some integration tests use Testcontainers and require Docker to be available.

## Project structure

- `src/main/java/com/example/pms/auth` — registration, login, and tenant selection
- `src/main/java/com/example/pms/tenant` — tenant context, authorization, and invitations
- `src/main/java/com/example/pms/project` — projects and project membership
- `src/main/java/com/example/pms/task` — tasks, workflow, and comments
- `src/main/java/com/example/pms/activity` — activity history
- `monitoring` — Prometheus, Grafana, and k6 configuration

## License

No license file is currently included. Add a `LICENSE` file and update this section before distributing the project under a specific license.
