package com.example.poc.dynamodb.controller;

import com.example.poc.dynamodb.requests.CreateUserRequest;
import com.example.poc.dynamodb.requests.UpdateUserRequest;
import com.example.poc.dynamodb.responses.UserResponse;
import com.example.poc.dynamodb.service.UserDynamoDbService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
public class UserDynamoDbController {

    private final UserDynamoDbService service;

    public UserDynamoDbController(UserDynamoDbService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@RequestBody CreateUserRequest request) {
        return UserResponse.from(service.create(request.name(), request.email()));
    }

    @GetMapping("/{id}")
    public UserResponse getById(@PathVariable String id) {
        return UserResponse.from(service.getById(id));
    }

    @PutMapping("/{id}")
    public UserResponse update(@PathVariable String id, @RequestBody UpdateUserRequest request) {
        return UserResponse.from(service.update(id, request.name(), request.email()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}
