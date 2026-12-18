package com.paisasync.api.seed;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Explicit opt-in demo seed controller.
 * Not registered unless {@code paisasync.demo-seed.enabled=true}.
 */
@RestController
@RequestMapping("/api/v1/dev")
@ConditionalOnProperty(name = "paisasync.demo-seed.enabled", havingValue = "true")
public class DemoSeedController {

    private final DemoSeedService demoSeedService;

    public DemoSeedController(DemoSeedService demoSeedService) {
        this.demoSeedService = demoSeedService;
    }

    @PostMapping("/seed-demo")
    public DemoSeedResult seedDemo() {
        return demoSeedService.seedDemoData();
    }
}
