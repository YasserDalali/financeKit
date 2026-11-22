package com.finrisk.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

import java.io.FileInputStream;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/** Fails when a spec operation is not mapped, or a mapped endpoint is not in the spec. */
@SpringBootTest
@ActiveProfiles("test")
class OpenApiConformanceTest {
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    @Test
    @SuppressWarnings("unchecked")
    void everySpecOperationIsMappedAndNothingElse() throws Exception {
        Map<String, Object> spec;
        try (var in = new FileInputStream("../../docs/openapi/finrisk.yaml")) { spec = new Yaml().load(in); }
        Set<String> expected = new TreeSet<>();
        ((Map<String, Map<String, Object>>) spec.get("paths")).forEach((path, ops) -> ops.keySet().stream()
                .filter(m -> Set.of("get", "post", "put", "delete", "patch").contains(m))
                .forEach(m -> expected.add(m.toUpperCase() + " " + path.replaceAll("\\{[^}]+}", "{}"))));
        Set<String> actual = new TreeSet<>();
        mapping.getHandlerMethods().keySet().forEach(info -> info.getPatternValues().stream().filter(p -> p.startsWith("/api/v1"))
                .forEach(p -> info.getMethodsCondition().getMethods().forEach(m -> actual.add(m + " " + p.replaceAll("\\{[^}]+}", "{}")))));
        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
    }
}
