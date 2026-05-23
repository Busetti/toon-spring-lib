package io.github.toon.spring;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.toon.Toon;
import io.github.toon.ToonService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(Toon.class)
@EnableConfigurationProperties(ToonProperties.class)
public class ToonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public Toon toon(ObjectProvider<ObjectMapper> objectMapper, ToonProperties properties) {
        return new Toon(objectMapper.getIfAvailable(ObjectMapper::new), properties.toOptions());
    }

    @Bean
    @ConditionalOnMissingBean
    public ToonService toonService(Toon toon) {
        return new ToonService(toon);
    }
}
