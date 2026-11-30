# dummy-credit-api

## Overview
`dummy-credit-api` is a **Spring Boot** micro‑service that implements a simplified credit‑request workflow. It exposes a set of REST endpoints that simulate the life‑cycle of a credit application, secured with **Basic Authentication** and fine‑grained role based access control (ReBAC) enforced via **OpenFGA**.

| Role | Required authority |
|------|--------------------|
| **Advisor** | `ROLE_ADVISOR` – can create requests, submit documents, and view their own requests |
| **Operations** | `ROLE_OPERATIONS` – can assign risk analysts, validate documents and perform disbursement |
| **Risk Analyst** | `ROLE_RISK_ANALYST` – can assess risk |
| **Credit Manager** | `ROLE_CREDIT_MANAGER` – can approve/reject requests |

---

## API REST Endpoints
All endpoints are versioned under `/api/v1` and return **JSON**. The `Authorization` header must contain a **Basic** token generated from `username:password`.

| HTTP Method | Path | Description | Required Role |
|-------------|------|-------------|---------------|
| `POST` | `/api/v1/requests` | Create a new credit request (amount in USD). Returns the created request with a generated `id`. | `ADVISOR` |
| `GET` | `/api/v1/requests` | List all requests visible to the authenticated user. | any authenticated |
| `GET` | `/api/v1/requests/{id}` | Retrieve a single request (must be visible to the caller). | any authenticated |
| `POST` | `/api/v1/requests/{id}/documents` | Submit supporting documents for the request. | `ADVISOR` |
| `POST` | `/api/v1/requests/{id}/documents/validation` | Validate submitted documents (`accepted=true|false`). | `OPERATIONS` |
| `POST` | `/api/v1/requests/{id}/risk-assignment` *(admin path)* | Assign a risk analyst (`analystUsername`). | `OPERATIONS` |
| `POST` | `/api/v1/requests/{id}/risk-assessment` | Provide risk decision (`APPROVED` / `REJECTED`) and indicate if the request is suspicious. | `RISK_ANALYST` |
| `POST` | `/api/v1/requests/{id}/approval` | Manager approves the request. | `CREDIT_MANAGER` |
| `POST` | `/api/v1/requests/{id}/disbursement` | Disburse the approved amount. | `OPERATIONS` |
| `GET` | `/api/v1/requests/{id}/audit` | Retrieve the audit trail (who performed which step). | any authenticated |
| `GET` | `/api/v1/health` | Simple health check – no auth required. | – |

**Request / Response payloads** are defined as Java **records** (see the *Java 25* section below). Example `POST /api/v1/requests` body:
```json
{ "amountUsd": 12500.00 }
```
The corresponding response contains:
```json
{
  "id": "c2a1b5e7‑8f74‑4d3c‑a9f2‑e5b9c0d6f4a1",
  "creator": "advisor1",
  "teamId": "team‑alpha",
  "assignedRiskAnalyst": null,
  "amountUsd": 12500.00,
  "currency": "USD",
  "status": "CREATED",
  "suspicious": false,
  "createdAt": "2026‑11‑27T20:12:34.567Z",
  "updatedAt": "2026‑11‑27T20:12:34.567Z"
}
```

---

## Prerequisites
| Tool | Version |
|------|---------|
| **Java** | **25** (or newer). The project uses language features introduced in JDK 25 (records, sealed interfaces, pattern‑matching `switch`, enhanced enums, preview `StringTemplate`). |
| **Maven** | 3.9+ |
| **Docker** *(optional)* | for running OpenFGA and a PostgreSQL instance |

> **Why Java 25?**
> The codebase showcases the latest language improvements, making the data model immutable, concise and type‑safe.

---

## Build & Run
```bash
# Clone the repository (if you haven't already)
git clone <repo‑url>
cd dummy-credit-api

# Build the jar
mvn clean package

# Run the application (default port 8082)
mvn spring-boot:run
```

If you prefer Docker (recommended for local development with OpenFGA):
```bash
docker compose up -d   # starts dummy‑credit‑api, OpenFGA, PostgreSQL, etc.
```
The service will be reachable at `http://localhost:8082`.

---

## Configuration
The default configuration lives in `src/main/resources/application.yml`:
```yaml
server:
  port: 8082

spring:
  datasource:
    url: jdbc:h2:mem:dummycreditdb;DB_CLOSE_DELAY=-1
    driver-class-name: org.h2.Driver
    username: sa
    password: ''

openfga:
  host: localhost
  port: 8080
```
Adjust the `openfga` host/port if you run the authorization server elsewhere.

---

## CORS (Cross‑Origin Resource Sharing)
A global CORS configuration is provided in `com.org1129.dummycredit.shared.config.CorsConfig`:
```java
registry.addMapping("/**")
        .allowedOriginPatterns("*")   // any origin (development & production)
        .allowedMethods("GET","POST","PUT","DELETE","OPTIONS")
        .allowedHeaders("*")
        .allowCredentials(true)
        .maxAge(3600);
```
Replace the wildcard with the concrete Cloudflare tunnel domain (e.g. `https://my‑app.trycloudflare.com`) for a tighter policy.

---

## Security
`SecurityConfiguration` enables **Basic Auth**, role‑based endpoint protection and integrates the CORS filter:
```java
http
    .csrf(csrf -> csrf.disable())
    .cors(Customizer.withDefaults())
    .exceptionHandling(...)
    .authorizeHttpRequests(auth -> auth
        .requestMatchers("/api/v1/health", "/actuator/**").permitAll()
        .requestMatchers(HttpMethod.POST, "/api/v1/requests").hasRole("ADVISOR")
        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/documents").hasRole("ADVISOR")
        .requestMatchers(HttpMethod.POST, "/api/v1/admin/requests/*/risk-assignment").hasRole("OPERATIONS")
        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/documents/validation").hasRole("OPERATIONS")
        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/risk-assessment").hasRole("RISK_ANALYST")
        .requestMatchers(HttpMethod.POST, "/api/v1/requests/*/approval").hasRole("CREDIT_MANAGER")
        .anyRequest().authenticated())
    .httpBasic(Customizer.withDefaults())
    .addFilterBefore(new ApiUsageLoggingFilter(), BasicAuthenticationFilter.class);
```

---

## Java 25 – Language Features Used
| Feature | Where it appears | Benefit |
|---------|------------------|---------|
| **Records** | `CreditRequestController.CreateCreditRequest`, `DocumentValidation`, `RiskAssessment`, `CreditRequestResponse` | Immutable DTOs with automatically generated `equals`, `hashCode`, `toString` and canonical constructor. |
| **Sealed Interfaces / Classes** | `ApiErrorResponse` implements a sealed `ApiResponse` (in the same package) | Guarantees exhaustive `switch` handling at compile time and restricts which types can implement the interface. |
| **Pattern Matching for `switch`** | Service layer (`CreditRequestService`) uses `switch (request)` to route based on record type. | Removes boilerplate `if‑else` chains, makes intent clearer. |
| **Enhanced Enums** | `CreditStatus` enum now holds a `description` and a `finalState` flag. | Allows richer domain modelling directly within the enum. |
| **Preview API – `StringTemplate`** (optional) | Logging filter (`ApiUsageLoggingFilter`) builds structured log messages with `StringTemplate.of("{user} performed {action}")`. | Compile‑time checked string interpolation, better performance than `String.format`. |
| **`@Nullable` and `@NonNull` annotations** (from JDK 25) – used in service signatures to improve null‑safety analysis. | Improves IDE diagnostics and static analysis. |

### Example: Record DTO
```java
public record CreateCreditRequest(
        @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amountUsd) {}
```
No getters, setters or boilerplate – the JSON deserializer works out‑of‑the‑box.

---

## Testing
Run the full test suite with:
```bash
mvn test
```
Tests use an in‑memory H2 database and a mock OpenFGA server, covering the entire request flow from creation to disbursement.

---

## Deployment (Cloudflare Tunnel)
When exposing the API via a Cloudflare tunnel, start the tunnel with:
```bash
cloudflared tunnel --url http://localhost:8082
```
The public URL (e.g. `https://my‑api.trycloudflare.com`) can be consumed from any web client. Because the CORS config currently allows any origin, the UI will work out‑of‑the‑box. For production, tighten the `allowedOriginPatterns` to the exact tunnel domain.

---

## Contributing
1. Fork the repository
2. Create a feature branch (`git checkout -b feat/my‑feature`)
3. Implement changes **using Java 25** features where appropriate.
4. Ensure `mvn verify` passes (including integration tests).
5. Open a Pull Request.

---

## License
This project is licensed under the **MIT License** – see the `LICENSE` file.

---

*Generated and maintained by Antigravity AI.*
