package com.paisasync.api.seed;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = DemoSeedController.class)
@Import(GlobalExceptionHandler.class)
@TestPropertySource(properties = "paisasync.demo-seed.enabled=false")
class DemoSeedDisabledWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DemoSeedService demoSeedService;

    @Test
    void seedEndpointIsNotRegisteredWhenDisabled() throws Exception {
        mockMvc.perform(post("/api/v1/dev/seed-demo"))
                .andExpect(status().isNotFound());
    }
}
