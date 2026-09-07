package com.uab.backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI (/swagger-ui.html) için API bilgisi + JWT ("Authorize" butonu) tanımı.
 * Swagger UI'de "Authorize" butonuna tıklayıp sadece token'ı (Bearer öneki olmadan)
 * yapıştırmak yeterli -- her endpoint denemesinde otomatik eklenir.
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("UAB - Sınav Sonuç Görüntüleme Platformu API")
                        .version("1.0")
                        .description("Adayların sınav sonuçlarını görüntülediği, adminlerin sınav ve "
                                + "sonuç kayıtlarını yönettiği platformun REST API'si."))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
