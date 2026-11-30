package com.gyote.silvercare.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.*;
import org.springframework.core.io.FileSystemResource;

import java.util.Map;

class MedicationConfigurationTest {
    PropertyResolver settings(Map<String, Object> environment) {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("src/main/resources/application.yml"));
        var sources = new MutablePropertySources();
        sources.addLast(new MapPropertySource("test-environment", environment));
        sources.addLast(new PropertiesPropertySource("production-yaml", yaml.getObject()));
        return new PropertySourcesPropertyResolver(sources);
    }

    @Test
    void documentedEnvironmentVariablesEnableMedicationAndPush() {
        var properties =
                settings(
                        Map.of(
                                "MEDICATION_NOTIFICATIONS_ENABLED",
                                "true",
                                "MEDICATION_INTERNAL_TOKEN",
                                "test-internal",
                                "WEB_PUSH_ENABLED",
                                "true",
                                "VAPID_PUBLIC_KEY",
                                "test-public",
                                "VAPID_PRIVATE_KEY",
                                "test-private",
                                "VAPID_SUBJECT",
                                "mailto:test@example.com"));
        assertThat(properties.getProperty("silvercare.medication.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("silvercare.medication.internal-token"))
                .isEqualTo("test-internal");
        assertThat(properties.getProperty("silvercare.push.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("silvercare.push.public-key")).isEqualTo("test-public");
        assertThat(properties.getProperty("silvercare.push.private-key")).isEqualTo("test-private");
        assertThat(properties.getProperty("silvercare.push.subject"))
                .isEqualTo("mailto:test@example.com");
    }

    @Test
    void missingEnvironmentKeepsBackgroundAndExternalDeliveryOff() {
        var properties = settings(Map.of());
        assertThat(properties.getProperty("silvercare.medication.enabled")).isEqualTo("false");
        assertThat(properties.getProperty("silvercare.push.enabled")).isEqualTo("false");
        assertThat(properties.getProperty("silvercare.medication.internal-token")).isEmpty();
        assertThat(properties.getProperty("silvercare.push.private-key")).isEmpty();
    }
}
