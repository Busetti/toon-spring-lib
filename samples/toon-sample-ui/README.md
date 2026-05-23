# TOON Sample UI

Small Spring Boot app for testing TOON strategies in a browser.

From the repository root:

```bash
mvn install
cd samples/toon-sample-ui
mvn spring-boot:run
```

Open:

```text
http://localhost:8080
```

The UI lets you:

- paste JSON
- switch `OPTIMIZED`, `PLAIN`, and `STREAMING` modes
- toggle row encoding, typed row encoding, and dictionary encoding
- compare JSON and TOON size estimates
- decode TOON back to JSON and verify reversibility
