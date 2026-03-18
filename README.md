# Connectivity Check

Verifies that the prerequisites for the training modules are reachable:

1. **Docker Compose** — starts the PGVector container
2. **PostgreSQL** — connects to the vector database
3. **OpenAI API** — tests the chat endpoint

## Running

From the `connectivity-check/` directory:

```bash
mvn spring-boot:run
```

Or run the main method in ConnectivityCheckApplication.java in an IDE
