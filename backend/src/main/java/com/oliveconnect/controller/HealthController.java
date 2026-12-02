package com.oliveconnect.controller;

import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class HealthController {

    private final ObjectProvider<MongoTemplate> mongoTemplateProvider;

    public HealthController(ObjectProvider<MongoTemplate> mongoTemplateProvider) {
        this.mongoTemplateProvider = mongoTemplateProvider;
    }

    @GetMapping({"/health", "/api/health"})
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        MongoTemplate mongoTemplate = mongoTemplateProvider.getIfAvailable();
        if (mongoTemplate == null) {
            body.put("status", "UP");
            return ResponseEntity.ok(body);
        }
        try {
            Document ping = mongoTemplate.getDb().runCommand(new Document("ping", 1));
            boolean ok = ping != null && Double.valueOf(1.0).equals(ping.get("ok"));
            if (!ok) {
                ok = ping != null && Integer.valueOf(1).equals(ping.get("ok"));
            }
            if (ok) {
                body.put("status", "UP");
                body.put("mongodb", "UP");
                return ResponseEntity.ok(body);
            }
            body.put("status", "DOWN");
            body.put("mongodb", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        } catch (Exception ex) {
            body.put("status", "DOWN");
            body.put("mongodb", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        }
    }
}
