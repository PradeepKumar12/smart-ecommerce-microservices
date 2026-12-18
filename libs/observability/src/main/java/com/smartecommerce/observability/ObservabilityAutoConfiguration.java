package com.smartecommerce.observability;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

@AutoConfiguration
@ConditionalOnWebApplication(type = Type.SERVLET)
public class ObservabilityAutoConfiguration {
    @Bean
    FilterRegistrationBean<CorrelationIdMdcFilter> correlationIdMdcFilter() {
        FilterRegistrationBean<CorrelationIdMdcFilter> registration =
                new FilterRegistrationBean<>(new CorrelationIdMdcFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
