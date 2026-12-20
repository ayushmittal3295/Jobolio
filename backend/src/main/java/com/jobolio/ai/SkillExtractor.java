package com.jobolio.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class SkillExtractor {
    private static final List<String> KNOWN_SKILLS = List.of(
        "Java", "Spring Boot", "Spring Security", "Hibernate", "JPA", "Maven", "Gradle",
        "Python", "FastAPI", "Django", "Flask", "Go", "Rust", "C++", "C#", ".NET",
        "TypeScript", "JavaScript", "React", "Next.js", "Vue", "Angular", "Node.js", "Express",
        "Tailwind CSS", "HTML", "CSS", "GraphQL", "REST API", "gRPC", "Microservices",
        "MySQL", "PostgreSQL", "MongoDB", "Redis", "Elasticsearch", "Kafka", "RabbitMQ",
        "Docker", "Kubernetes", "Terraform", "AWS", "GCP", "Azure", "CI/CD", "GitHub Actions",
        "Linux", "Git", "Flyway", "Liquibase", "JUnit", "Playwright", "Jest", "Vitest",
        "System Design", "Distributed Systems", "SQL", "NoSQL", "OAuth 2.0", "JWT",
        "Machine Learning", "PyTorch", "TensorFlow", "LLM", "RAG", "LangChain", "Data Structures",
        "Algorithms", "Agile", "Scrum", "Product Management", "Figma", "Data Analytics", "Tableau"
    );

    public List<String> extractSkills(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        Set<String> found = new LinkedHashSet<>();
        for (String skill : KNOWN_SKILLS) {
            String escaped = Pattern.quote(skill.toLowerCase(Locale.ROOT));
            Pattern pattern = Pattern.compile("(?<![a-z0-9])" + escaped + "(?![a-z0-9])");
            if (pattern.matcher(lower).find()) {
                found.add(skill);
            }
        }
        return new ArrayList<>(found);
    }
}
