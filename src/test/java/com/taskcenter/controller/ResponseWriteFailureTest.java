package com.taskcenter.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ResponseWriteFailureTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new WriteController())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void abortedStaticResponseIsNotConvertedToApiError() throws Exception {
        mvc.perform(get("/app/test.js"))
                .andExpect(content().string(""))
                .andExpect(result -> assertThat(result.getResolvedException()).isInstanceOf(ClientAbortException.class));
    }

    @Test
    void committedFailureKeepsOriginalStatusAndBody() throws Exception {
        mvc.perform(get("/committed"))
                .andExpect(status().isBadGateway())
                .andExpect(content().string("partial"));
    }

    @Test
    void unrelatedIoFailureStillReturnsStandard500() throws Exception {
        mvc.perform(get("/io"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.path").value("/io"));
    }

    @TestComponent
    @RestController
    static class WriteController {
        @GetMapping("/app/test.js")
        void abort(HttpServletResponse response) throws IOException {
            response.setContentType("text/javascript");
            throw new ClientAbortException(new IOException("Broken pipe"));
        }

        @GetMapping("/committed")
        void committed(HttpServletResponse response) throws IOException {
            response.setStatus(502);
            response.getWriter().write("partial");
            response.flushBuffer();
            throw new IOException("stream failed");
        }

        @GetMapping("/io")
        void fail() throws IOException {
            throw new IOException("Broken pipe"); // An upstream failure is not necessarily a client abort.
        }
    }
}
