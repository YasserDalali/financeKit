package com.finrisk.app.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.converter.ConverterFactory;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.lang.reflect.Method;

/**
 * Path and query enums use the spec's wire values (T10Y), not Java constant names (T10_Y):
 * convert through the generated static fromValue(String).
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverterFactory(new SpecEnums());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class SpecEnums implements ConverterFactory<String, Enum> {
        @Override
        public <T extends Enum> Converter<String, T> getConverter(Class<T> type) {
            return source -> {
                try {
                    Method fromValue = type.getMethod("fromValue", String.class);
                    return (T) fromValue.invoke(null, source.trim());
                } catch (NoSuchMethodException e) {
                    return (T) Enum.valueOf(type, source.trim());
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("Unknown value " + source);
                }
            };
        }
    }
}
