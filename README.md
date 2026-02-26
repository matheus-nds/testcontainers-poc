# Testcontainers POC

A proof of concept demonstrating integration testing with [Testcontainers](https://testcontainers.com/) in a Java + Spring Boot application. Covers two real infrastructure dependencies — **PostgreSQL** and **DynamoDB (via LocalStack)** — with containers spun up automatically during test execution, no manual setup required.

---

## Tech stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.4.x |
| Build tool | Gradle (with Java toolchain) |
| Persistence (relational) | Spring Data JPA + PostgreSQL |
| Persistence (NoSQL) | AWS SDK v2 + DynamoDB |
| LocalStack | Testcontainers LocalStack module |
| Testing | JUnit 5 + Testcontainers + AssertJ |

---

## Prerequisites

- **Java 21** (or a JDK manager like SDKMAN)
- **Docker** running locally (Docker Desktop, Rancher Desktop, Colima, etc.)

No database or AWS account is needed — all infrastructure is provided by containers at test time.

---

## Setup

```bash
# Clone the repo
git clone <repo-url>
cd test-containers-poc

# Build without running tests
./gradlew build -x test

# Run all tests (Docker must be running)
./gradlew test
```

### Rancher Desktop

If you use Rancher Desktop, the Gradle `test` task auto-detects `~/.rd/docker.sock` and configures the required environment variables automatically:

```
DOCKER_HOST=unix://~/.rd/docker.sock
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

No manual environment setup is needed from the terminal or IntelliJ's Gradle runner.

> **IntelliJ:** go to _Settings → Build, Execution, Deployment → Build Tools → Gradle → Run tests using_ and select **Gradle (Default)** to ensure the task's environment variables are applied.

---

## Project structure

```
src/
  main/java/com/example/poc/
    config/
      DynamoDbConfig.java          # @Bean DynamoDbClient from aws.* properties
    dynamodb/
      controller/
        UserDynamoDbController.java  # REST endpoints: POST, GET, PUT, DELETE /users
      models/
        DynamoUser.java              # Internal domain model (String id, UUID-based)
      repository/
        UserDynamoDbRepository.java  # DynamoDbClient wrapper: save, findById, update, delete
      requests/
        CreateUserRequest.java
        UpdateUserRequest.java
      responses/
        UserResponse.java            # HTTP response DTO
      service/
        UserDynamoDbService.java     # UUID generation, 404 guards
    user/
      models/
        User.java                    # JPA entity (Long id, name, email)
      UserRepository.java            # Spring Data JPA repository

  test/java/com/example/poc/
    dynamodb/
      UserDynamoDbIT.java            # Raw SDK tests: store and retrieve via DynamoDbClient
      UserDynamoDbCrudIT.java        # HTTP tests + end-to-end DynamoDB verification
    postgres/
      UserPostgresIT.java            # JPA tests: persist, unique constraint violation
```

---

## Running individual test classes

```bash
# PostgreSQL integration tests
./gradlew test --tests "com.example.poc.postgres.UserPostgresIT"

# DynamoDB raw SDK tests
./gradlew test --tests "com.example.poc.dynamodb.UserDynamoDbIT"

# DynamoDB HTTP + end-to-end tests
./gradlew test --tests "com.example.poc.dynamodb.UserDynamoDbCrudIT"
```

---

## Test suites

### PostgreSQL — `UserPostgresIT`

Uses a `PostgreSQLContainer` started automatically by Testcontainers. Spring's datasource is configured at runtime via `@DynamicPropertySource`.

| Test | Scenario |
|---|---|
| `shouldPersistUserWhenEmailIsUnique` | Saves a user and asserts the generated ID and fields |
| `shouldThrowExceptionWhenEmailAlreadyExists` | Expects `DataIntegrityViolationException` on duplicate email |

### DynamoDB raw SDK — `UserDynamoDbIT`

Uses a `LocalStackContainer` with the DynamoDB service. Talks directly to DynamoDB via `DynamoDbClient` (no Spring context).

| Test | Scenario |
|---|---|
| `shouldStoreAndRetrieveUserFromDynamoDb` | PutItem then GetItem, asserts fields |
| `shouldReturnEmptyWhenUserDoesNotExistInDynamoDb` | GetItem on missing key, asserts empty response |

### DynamoDB HTTP + end-to-end — `UserDynamoDbCrudIT`

Full `@SpringBootTest(webEnvironment = RANDOM_PORT)` with `LocalStackContainer`. Uses `TestRestTemplate` for HTTP calls. The test suite is split into two groups:

**CRUD via HTTP:**

| Test | HTTP | Expected |
|---|---|---|
| `shouldCreateUserAndReturn201WhenRequestIsValid` | `POST /users` | 201 + user in body |
| `shouldRetrieveUserWhenUserExists` | `POST` then `GET /users/{id}` | 200 + matching fields |
| `shouldUpdateUserAndReturn200WhenUserExists` | `POST` then `PUT /users/{id}` | 200 + updated fields |
| `shouldDeleteUserAndReturn204WhenUserExists` | `POST` then `DELETE /users/{id}` | 204 |
| `shouldPersistUserDataAcrossSeparateHttpCalls` | `POST` then separate `GET` | 200 + original fields |
| `shouldReturn404WhenGettingNonExistentUser` | `GET /users/unknown` | 404 |
| `shouldReturn404WhenUpdatingNonExistentUser` | `PUT /users/unknown` | 404 |
| `shouldReturn404WhenDeletingNonExistentUser` | `DELETE /users/unknown` | 404 |

**End-to-end (HTTP → direct DynamoDB verification):**

These tests make an HTTP call through the full stack, then use the raw `DynamoDbClient` to query DynamoDB directly — bypassing the application layer entirely to confirm what was actually persisted.

| Test | HTTP action | DynamoDB verification |
|---|---|---|
| `shouldPersistUserInDynamoDbWhenCreatedViaHttp` | `POST /users` | `GetItem` asserts record exists with correct fields |
| `shouldReflectUpdatedValuesInDynamoDbWhenUpdatedViaHttp` | `POST` + `PUT /users/{id}` | `GetItem` asserts updated values are stored |
| `shouldRemoveRecordFromDynamoDbWhenDeletedViaHttp` | `POST` + `DELETE /users/{id}` | `GetItem` asserts `hasItem()` is `false` |

---

## API endpoints

The DynamoDB-backed REST API is available when the application is running:

| Method | Path | Status | Description |
|---|---|---|---|
| `POST` | `/users` | 201 | Create a user |
| `GET` | `/users/{id}` | 200 / 404 | Get a user by ID |
| `PUT` | `/users/{id}` | 200 / 404 | Update a user |
| `DELETE` | `/users/{id}` | 204 / 404 | Delete a user |

**Request body (POST / PUT):**
```json
{
  "name": "Alice",
  "email": "alice@example.com"
}
```

**Response body:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "name": "Alice",
  "email": "alice@example.com"
}
```

---

## Key Testcontainers patterns

**Container declaration** — always `static`, lifecycle managed by `@Testcontainers`:
```java
@Testcontainers
class MyIT {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
}
```

**Runtime property injection** — never hardcode ports, always use `@DynamicPropertySource`:
```java
@DynamicPropertySource
static void configureProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
}
```

**LocalStack** — enable only the services you need:
```java
@Container
static LocalStackContainer localstack = new LocalStackContainer(
    DockerImageName.parse("localstack/localstack:3"))
    .withServices(LocalStackContainer.Service.DYNAMODB);
```

**Excluding JPA auto-configuration** in DynamoDB-only tests (prevents HikariCP failure when no datasource is configured):
```java
registry.add("spring.autoconfigure.exclude",
    () -> "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
          "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration");
```
