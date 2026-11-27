# Smart Database MCP (`smart-database-mcp`)

> **Note:** This is an initial README covering the current state of the project. It will be updated with full documentation once the project is complete.

## About This Project

`smart-database-mcp` is a **Model Context Protocol (MCP)** server built with **Spring Boot** and **Spring AI** that connects to a **MySQL** database and exposes schema discovery and database health tools over **STDIO** (JSON-RPC) for AI assistants and MCP-compatible clients.

### Tech Stack
- **Java 21**
- **Spring Boot 4.2.0**
- **Spring AI 2.1.0** (`spring-ai-starter-mcp-server`)
- **MySQL Connector/J** & **Spring JDBC**
- **Maven** (with Maven Wrapper)

## Available MCP Tools

| Tool | Description | Parameters |
| :--- | :--- | :--- |
| `hello_database` | Checks whether the Smart Database Assistant MCP server is running and operational. | None |
| `test_database_connection` | Tests connectivity to the configured MySQL database and returns connection details. | None |
| `list_tables` | Lists all tables and views (`TABLE` / `VIEW`) in the connected database, excluding system schemas. | None |
| `describe_table` | Returns column metadata (names, data types, sizes, nullability, defaults, primary keys, auto-increment). | `tableName` (required) |
| `get_table_stats` | Returns approximate storage statistics (engine, row count, data size, index size) from `information_schema.TABLES`. | `tableName` (required) |
| `list_relationships` | Returns foreign-key relationships for a given table (or all FK relationships in the database when blank). | `tableName` (required) |

## Setup

### Prerequisites
- **JDK 21** or higher
- **MySQL** instance (e.g., MySQL 8.x)

### Configuration

Database connectivity is configured via environment variables in `smart-database-mcp/src/main/resources/application.properties`:

| Variable | Description | Default |
| :--- | :--- | :--- |
| `DB_URL` | JDBC connection URL for your MySQL database | `jdbc:mysql://localhost:3306/` |
| `DB_USERNAME` | MySQL username | *(empty)* |
| `DB_PASSWORD` | MySQL password | *(empty)* |

Example:
```bash
export DB_URL="jdbc:mysql://localhost:3306/your_database"
export DB_USERNAME="your_user"
export DB_PASSWORD="your_password"
```

### Build & Test

Run the Maven Wrapper from the `smart-database-mcp` directory:

**Windows (PowerShell / CMD):**
```cmd
cd smart-database-mcp
.\mvnw.cmd clean package
```

**macOS / Linux:**
```bash
cd smart-database-mcp
./mvnw clean package
```

To run tests only:
```bash
./mvnw test
```

## Usage

Because this server communicates over **STDIO** (`spring.ai.mcp.server.stdio=true`, with logs routed to `stderr` via `logback-spring.xml`), configure your MCP client to launch the built JAR:

```json
{
  "mcpServers": {
    "smart-database-mcp": {
      "command": "java",
      "args": [
        "-jar",
        "/path/to/smart-database-mcp/target/smart-database-mcp-0.0.1-SNAPSHOT.jar"
      ],
      "env": {
        "DB_URL": "jdbc:mysql://localhost:3306/your_database",
        "DB_USERNAME": "your_user",
        "DB_PASSWORD": "your_password"
      }
    }
  }
}
```
