package com.example.poc.dynamodb.responses;

import com.example.poc.dynamodb.models.DynamoUser;

public record UserResponse(String id, String name, String email) {

    public static UserResponse from(DynamoUser user) {
        return new UserResponse(user.id(), user.name(), user.email());
    }
}
