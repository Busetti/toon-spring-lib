package io.github.toon.spring;

import io.github.toon.Toon;
import io.github.toon.ToonService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToonAutoConfigurationTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ToonAutoConfiguration.class));

    @Test
    void registersToonAndToonServiceBeans() {
        contextRunner.run(context -> {
            assertTrue(context.containsBean("toon"));
            assertTrue(context.containsBean("toonService"));
            assertNotNull(context.getBean(Toon.class));
            assertNotNull(context.getBean(ToonService.class));
        });
    }

    @Test
    void bindsStrategyProperties() {
        String json = """
                [
                  {"customerIdentifier":"c-1","subscriptionStatus":"active"},
                  {"customerIdentifier":"c-2","subscriptionStatus":"paused"}
                ]
                """;

        contextRunner
                .withPropertyValues(
                        "toon.strategy.mode=plain")
                .run(context -> {
                    ToonService service = context.getBean(ToonService.class);
                    String encoded = service.encode(json);

                    assertFalse(encoded.startsWith("@rows["), encoded);
                    assertFalse(encoded.startsWith("@{"), encoded);
                    assertEquals("[{customerIdentifier:\"c-1\",subscriptionStatus:\"active\"},{customerIdentifier:\"c-2\",subscriptionStatus:\"paused\"}]", encoded);
                });
    }
}
