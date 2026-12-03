package com.emanuelepaiano.amelielib.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.springdoc.api.AbstractOpenApiResource;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * AG1 (TAG1.2): builds the full OpenAPI spec (paths included) that springdoc
 * serves at {@code /v3/api-docs}, without an HTTP request.
 *
 * <p>The complete document is produced by the protected
 * {@code AbstractOpenApiResource#getOpenApi(Locale)} method of the
 * {@link OpenApiWebMvcResource} bean: {@code OpenAPIService.build(Locale)}
 * alone returns the base document without paths, so the protected method is
 * invoked reflectively on the existing bean (the result is cached by
 * springdoc per locale).
 */
public final class OpenApiSpecProvider {

    private final OpenApiWebMvcResource openApiResource;

    public OpenApiSpecProvider(OpenApiWebMvcResource openApiResource) {
        this.openApiResource = openApiResource;
    }

    /** Builds the OpenAPI spec for the given locale. */
    public OpenAPI build(Locale locale) {
        try {
            Method method = AbstractOpenApiResource.class.getDeclaredMethod("getOpenApi", Locale.class);
            method.setAccessible(true);
            return (OpenAPI) method.invoke(openApiResource, locale);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to build the OpenAPI spec: " + e.getMessage(), e);
        }
    }
}
