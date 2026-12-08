package dev.pomobros.room.infrastructure.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the SPA for its client-side routes (SPEC §2, ADR 0015): a shared link {@code /r/{code}} opened directly must
 * load {@code index.html}, and the web router then shows the room. The root is Spring's welcome page.
 */
@Controller
public class SpaController {

    @GetMapping("/r/{code}")
    public String room() {
        return "forward:/index.html";
    }
}
