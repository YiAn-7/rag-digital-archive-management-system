package cn.edu.archive;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class ArchiveApplication {
    public static void main(String[] args) {
        SpringApplication.run(ArchiveApplication.class, args);
    }

    @RestController
    static class HealthController {
        @GetMapping("/api/v1/health")
        Map<String, String> health() {
            return Map.of("status", "UP");
        }
    }
}
