package com.example.poc.dynamodb.restassured;

import com.example.poc.dynamodb.repository.UserDynamoDbRepository;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class RestAssuredTest {

    @LocalServerPort
    int port;

    @Container
    static LocalStackContainer localstack = new LocalStackContainer(
            DockerImageName.parse("localstack/localstack:3"))
            .withServices(LocalStackContainer.Service.DYNAMODB);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("aws.endpoint-url", () -> localstack.getEndpointOverride(LocalStackContainer.Service.DYNAMODB).toString());
        registry.add("aws.region", localstack::getRegion);
        registry.add("aws.access-key-id", localstack::getAccessKey);
        registry.add("aws.secret-access-key", localstack::getSecretKey);
        registry.add("spring.autoconfigure.exclude",
                () -> "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
                      "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration");
    }

    @BeforeAll
    static void createTable() {
        DynamoDbClient client = DynamoDbClient.builder()
                .endpointOverride(localstack.getEndpointOverride(LocalStackContainer.Service.DYNAMODB))
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(localstack.getAccessKey(), localstack.getSecretKey())))
                .build();

        try {
            client.createTable(CreateTableRequest.builder()
                    .tableName(UserDynamoDbRepository.TABLE_NAME)
                    .attributeDefinitions(AttributeDefinition.builder()
                            .attributeName("id")
                            .attributeType(ScalarAttributeType.S)
                            .build())
                    .keySchema(KeySchemaElement.builder()
                            .attributeName("id")
                            .keyType(KeyType.HASH)
                            .build())
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .build());
        } catch (ResourceInUseException ignored) {
            // table already exists — idempotent
        }
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    void shouldCreateUserAndReturn201() {
        given()
            .contentType(ContentType.JSON)
            .body(Map.of("name", "Alice", "email", "alice@example.com"))
        .when()
            .post("/users")
        .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("name", equalTo("Alice"))
            .body("email", equalTo("alice@example.com"));
    }

    @Test
    void shouldGetUserByIdAndReturn200() {
        String id = given()
                .contentType(ContentType.JSON)
                .body(Map.of("name", "Bob", "email", "bob@example.com"))
            .when()
                .post("/users")
            .then()
                .statusCode(201)
                .extract().path("id");

        given()
        .when()
            .get("/users/{id}", id)
        .then()
            .statusCode(200)
            .body("id", equalTo(id))
            .body("name", equalTo("Bob"))
            .body("email", equalTo("bob@example.com"));
    }

    @Test
    void shouldUpdateUserAndReturn200() {
        String id = given()
                .contentType(ContentType.JSON)
                .body(Map.of("name", "Carol", "email", "carol@example.com"))
            .when()
                .post("/users")
            .then()
                .statusCode(201)
                .extract().path("id");

        given()
            .contentType(ContentType.JSON)
            .body(Map.of("name", "Carol Updated", "email", "carol.updated@example.com"))
        .when()
            .put("/users/{id}", id)
        .then()
            .statusCode(200)
            .body("id", equalTo(id))
            .body("name", equalTo("Carol Updated"))
            .body("email", equalTo("carol.updated@example.com"));
    }

    @Test
    void shouldDeleteUserAndReturn204() {
        String id = given()
                .contentType(ContentType.JSON)
                .body(Map.of("name", "Dave", "email", "dave@example.com"))
            .when()
                .post("/users")
            .then()
                .statusCode(201)
                .extract().path("id");

        given()
        .when()
            .delete("/users/{id}", id)
        .then()
            .statusCode(204);
    }

    @Test
    void shouldReturn404WhenUserDoesNotExist() {
        given()
        .when()
            .get("/users/{id}", "non-existent-id")
        .then()
            .statusCode(404);
    }

    @Test
    void shouldPersistUserSoThatGetByIdReturnsTheSameData() {
        String id = given()
                .contentType(ContentType.JSON)
                .body(Map.of("name", "Eve", "email", "eve@example.com"))
            .when()
                .post("/users")
            .then()
                .statusCode(201)
                .extract().path("id");

        given()
        .when()
            .get("/users/{id}", id)
        .then()
            .statusCode(200)
            .body("id", equalTo(id))
            .body("name", equalTo("Eve"))
            .body("email", equalTo("eve@example.com"));
    }
}
