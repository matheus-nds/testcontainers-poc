package com.example.poc.dynamodb.service;

import com.example.poc.dynamodb.models.DynamoUser;
import com.example.poc.dynamodb.repository.UserDynamoDbRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class UserDynamoDbService {

    private final UserDynamoDbRepository repository;

    public UserDynamoDbService(UserDynamoDbRepository repository) {
        this.repository = repository;
    }

    public DynamoUser create(String name, String email) {
        String id = UUID.randomUUID().toString();
        return repository.save(new DynamoUser(id, name, email));
    }

    public DynamoUser getById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id));
    }

    public DynamoUser update(String id, String name, String email) {
        repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id));
        return repository.update(new DynamoUser(id, name, email));
    }

    public void delete(String id) {
        repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id));
        repository.delete(id);
    }
}
