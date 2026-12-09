package com.bookflow.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    @Test
    void unknown_route_is_404() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v3/api-docs");
        ErrorResponse response = new GlobalExceptionHandler()
            .handleNoResource(new NoResourceFoundException(HttpMethod.GET, "v3/api-docs"), request);
        assertEquals(404, response.status());
    }
}
