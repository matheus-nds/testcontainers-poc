package com.example.poc.dynamodb;

import com.example.poc.dynamodb.repository.UserDynamoDbRepository;
import com.example.poc.dynamodb.responses.UserResponse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class UserDynamoDbCrudIT {

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    DynamoDbClient dynamoDbClient;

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

    @Test
    void shouldCreateUserAndReturn201WhenRequestIsValid() {
        ResponseEntity<UserResponse> response = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Alice", "email", "alice@example.com"),
                UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isNotBlank();
        assertThat(response.getBody().name()).isEqualTo("Alice");
        assertThat(response.getBody().email()).isEqualTo("alice@example.com");
    }

    @Test
    void shouldRetrieveUserWhenUserExists() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Bob", "email", "bob@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();

        ResponseEntity<UserResponse> response = restTemplate.getForEntity(
                "/users/" + created.id(), UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(created.id());
        assertThat(response.getBody().name()).isEqualTo("Bob");
        assertThat(response.getBody().email()).isEqualTo("bob@example.com");
    }

    @Test
    void shouldUpdateUserAndReturn200WhenUserExists() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Carol", "email", "carol@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();

        ResponseEntity<UserResponse> response = restTemplate.exchange(
                "/users/" + created.id(),
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("name", "Carol Updated", "email", "carol.updated@example.com")),
                UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().name()).isEqualTo("Carol Updated");
        assertThat(response.getBody().email()).isEqualTo("carol.updated@example.com");
    }

    @Test
    void shouldDeleteUserAndReturn204WhenUserExists() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Dave", "email", "dave@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();

        ResponseEntity<Void> response = restTemplate.exchange(
                "/users/" + created.id(),
                HttpMethod.DELETE,
                null,
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void shouldPersistUserDataAcrossSeparateHttpCalls() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Eve", "email", "eve@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();
        String id = created.id();

        ResponseEntity<UserResponse> response = restTemplate.getForEntity("/users/" + id, UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isEqualTo(id);
        assertThat(response.getBody().name()).isEqualTo("Eve");
        assertThat(response.getBody().email()).isEqualTo("eve@example.com");
    }

    @Test
    void shouldReturn404WhenGettingNonExistentUser() {
        ResponseEntity<Void> response = restTemplate.getForEntity(
                "/users/non-existent-id", Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldReturn404WhenDeletingNonExistentUser() {
        ResponseEntity<Void> response = restTemplate.exchange(
                "/users/non-existent-id",
                HttpMethod.DELETE,
                null,
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldReturn404WhenUpdatingNonExistentUser() {
        ResponseEntity<Void> response = restTemplate.exchange(
                "/users/non-existent-id",
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("name", "Ghost", "email", "ghost@example.com")),
                Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // --- End-to-end tests: HTTP call → direct DynamoDB verification ---

    @Test
    void shouldPersistUserInDynamoDbWhenCreatedViaHttp() {
        ResponseEntity<UserResponse> response = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Frank", "email", "frank@example.com"),
                UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String id = response.getBody().id();

        GetItemResponse item = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(UserDynamoDbRepository.TABLE_NAME)
                .key(Map.of("id", AttributeValue.fromS(id)))
                .build());

        assertThat(item.hasItem()).isTrue();
        assertThat(item.item().get("id").s()).isEqualTo(id);
        assertThat(item.item().get("name").s()).isEqualTo("Frank");
        assertThat(item.item().get("email").s()).isEqualTo("frank@example.com");
    }

    @Test
    void shouldReflectUpdatedValuesInDynamoDbWhenUpdatedViaHttp() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Grace", "email", "grace@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();

        restTemplate.exchange(
                "/users/" + created.id(),
                HttpMethod.PUT,
                new HttpEntity<>(Map.of("name", "Grace Updated", "email", "grace.updated@example.com")),
                UserResponse.class);

        GetItemResponse item = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(UserDynamoDbRepository.TABLE_NAME)
                .key(Map.of("id", AttributeValue.fromS(created.id())))
                .build());

        assertThat(item.hasItem()).isTrue();
        assertThat(item.item().get("name").s()).isEqualTo("Grace Updated");
        assertThat(item.item().get("email").s()).isEqualTo("grace.updated@example.com");
    }

    @Test
    void shouldRemoveRecordFromDynamoDbWhenDeletedViaHttp() {
        UserResponse created = restTemplate.postForEntity(
                "/users",
                Map.of("name", "Heidi", "email", "heidi@example.com"),
                UserResponse.class).getBody();

        assertThat(created).isNotNull();

        restTemplate.exchange("/users/" + created.id(), HttpMethod.DELETE, null, Void.class);

        GetItemResponse item = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(UserDynamoDbRepository.TABLE_NAME)
                .key(Map.of("id", AttributeValue.fromS(created.id())))
                .build());

        assertThat(item.hasItem()).isFalse();
    }
}
