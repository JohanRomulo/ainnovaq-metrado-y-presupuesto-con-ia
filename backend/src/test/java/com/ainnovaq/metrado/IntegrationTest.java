package com.ainnovaq.metrado;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.ainnovaq.metrado.shared.aiservice.AiServiceClient;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@SpringBootTest(properties = "ainnovaq.storage.root=${java.io.tmpdir}/ainnovaq-test-storage")
@Import(TestcontainersConfiguration.class)
@MockitoBean(types = AiServiceClient.class)
public @interface IntegrationTest {
}
