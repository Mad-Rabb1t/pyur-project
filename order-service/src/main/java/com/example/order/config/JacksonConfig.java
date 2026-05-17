package com.example.order.config;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> builder
                .modulesToInstall(new Jdk8Module())
                .postConfigurer(mapper ->
                        mapper.configOverride(java.util.Optional.class)
                                .setSetterInfo(JsonSetter.Value.forValueNulls(Nulls.AS_EMPTY))
                );
    }
}
