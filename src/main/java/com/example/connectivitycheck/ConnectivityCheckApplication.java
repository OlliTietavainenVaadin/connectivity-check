package com.example.connectivitycheck;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;

@SpringBootApplication
public class ConnectivityCheckApplication implements CommandLineRunner {

    private final OpenAiChatModel chatModel;
    private final ApplicationContext ctx;

    @Value("${connectivity-check.docker-compose-dir:./docker}")
    private String dockerComposeDir;

    public ConnectivityCheckApplication(OpenAiChatModel chatModel, ApplicationContext ctx) {
        this.chatModel = chatModel;
        this.ctx = ctx;
    }

    public static void main(String[] args) {
        SpringApplication.run(ConnectivityCheckApplication.class, args);
    }

    @Override
    public void run(String... args) {
        System.out.println("\n=== Connectivity Check ===\n");

        // 1. Docker Compose — ensure containers are running
        System.out.print("[1/3] Docker Compose:       ");
        try {
            Process process = new ProcessBuilder("docker", "compose", "up", "-d")
                    .directory(Path.of(dockerComposeDir).toAbsolutePath().normalize().toFile())
                    .redirectErrorStream(true)
                    .start();
            // Drain stdout asynchronously to avoid deadlock if the pipe buffer fills
            CompletableFuture<byte[]> outputFuture = CompletableFuture
                    .supplyAsync(() -> {
                        try {
                            return process.getInputStream().readAllBytes();
                        } catch (Exception ex) {
                            return new byte[0];
                        }
                    });
            boolean finished = process.waitFor(30, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                System.out.println("FAILED (timeout)");
            } else if (process.exitValue() == 0) {
                System.out.println("OK");
            } else {
                String output = new String(outputFuture.join(), StandardCharsets.UTF_8);
                System.out.println("FAILED (exit code " + process.exitValue() + ")");
                System.out.println("      " + output.trim());
            }
        } catch (Exception e) {
            System.out.println("FAILED");
            System.out.println("      " + rootCause(e));
            System.out.println("      -> Is Docker installed and running?");
        }

        // 2. PostgreSQL / Docker
        System.out.print("[2/3] PostgreSQL (Docker):  ");
        try (var conn = DriverManager.getConnection(
                "jdbc:postgresql://localhost:5432/vectordb", "postgres", "postgres");
                var stmt = conn.createStatement()) {
            stmt.execute("SELECT 1");
            System.out.println("OK");
        } catch (Exception e) {
            System.out.println("FAILED");
            System.out.println("      " + rootCause(e));
            System.out.println("      -> Is the Docker container running?");
        }

        // 3. OpenAI endpoint
        System.out.print("[3/3] OpenAI API endpoint: ");
        try {
            var chatClient = ChatClient.builder(chatModel).build();
            String response = chatClient.prompt("Say hello in exactly one word.").call().content();
            System.out.println("OK (response: " + response + ")");
        } catch (Exception e) {
            String msg = rootCause(e);
            if (isAuthError(msg)) {
                System.out.println("OK (endpoint reachable)");
            } else {
                System.out.println("FAILED");
                System.out.println("      " + msg);
                System.out.println("      -> Is api.openai.com reachable from your network?");
            }
        }

        System.out.println("\n=== Check complete ===\n");
        SpringApplication.exit(ctx, () -> 0);
    }

    private static String rootCause(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage() != null ? t.getMessage() : t.getClass().getName();
    }

    private static boolean isAuthError(String msg) {
        return msg.contains("HTTP 401") || msg.contains("Unauthorized")
                || msg.contains("incorrect API key") || msg.contains("invalid_api_key")
                || msg.contains("No API key provided");
    }

}
