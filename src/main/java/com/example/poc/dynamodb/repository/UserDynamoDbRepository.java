package com.example.poc.dynamodb.repository;

import com.example.poc.dynamodb.models.DynamoUser;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.util.Map;
import java.util.Optional;

@Repository
public class UserDynamoDbRepository {

    public static final String TABLE_NAME = "users";

    private final DynamoDbClient dynamoDbClient;

    public UserDynamoDbRepository(DynamoDbClient dynamoDbClient) {
        this.dynamoDbClient = dynamoDbClient;
    }

    public DynamoUser save(DynamoUser user) {
        dynamoDbClient.putItem(PutItemRequest.builder()
                .tableName(TABLE_NAME)
                .item(Map.of(
                        "id", AttributeValue.fromS(user.id()),
                        "name", AttributeValue.fromS(user.name()),
                        "email", AttributeValue.fromS(user.email())))
                .build());
        return user;
    }

    public Optional<DynamoUser> findById(String id) {
        GetItemResponse response = dynamoDbClient.getItem(GetItemRequest.builder()
                .tableName(TABLE_NAME)
                .key(Map.of("id", AttributeValue.fromS(id)))
                .build());

        if (!response.hasItem() || response.item().isEmpty()) {
            return Optional.empty();
        }

        Map<String, AttributeValue> item = response.item();
        return Optional.of(new DynamoUser(
                item.get("id").s(),
                item.get("name").s(),
                item.get("email").s()));
    }

    public DynamoUser update(DynamoUser user) {
        dynamoDbClient.putItem(PutItemRequest.builder()
                .tableName(TABLE_NAME)
                .item(Map.of(
                        "id", AttributeValue.fromS(user.id()),
                        "name", AttributeValue.fromS(user.name()),
                        "email", AttributeValue.fromS(user.email())))
                .build());
        return user;
    }

    public void delete(String id) {
        dynamoDbClient.deleteItem(DeleteItemRequest.builder()
                .tableName(TABLE_NAME)
                .key(Map.of("id", AttributeValue.fromS(id)))
                .build());
    }
}
