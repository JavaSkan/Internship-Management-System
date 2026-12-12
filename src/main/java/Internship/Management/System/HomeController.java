package Internship.Management.System;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class HomeController {

    private static final String MESSAGE = "Spring Boot is fosuuuure working!";

    @GetMapping(value = "/message", produces = {"text/plain", "*/*"})
    public ResponseEntity<String> message() {
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(MESSAGE);
    }

    @GetMapping(value = "/message", produces = "application/json")
    public Map<String, String> messageJson() {
        return Map.of("message", MESSAGE);
    }
}
