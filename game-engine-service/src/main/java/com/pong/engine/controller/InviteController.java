package com.pong.engine.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Serves the zero-login smart invite & instant mobile gyro PWA page.
 * Supports /j/{matchId} and /play/{matchId}.
 */
@Controller
public class InviteController {

    @GetMapping({"/j/{matchId}", "/play/{matchId}"})
    public String joinMatchPage(@PathVariable String matchId) {
        return "forward:/play.html";
    }

    @GetMapping({"/j", "/play"})
    public String quickPlayPage() {
        return "forward:/play.html";
    }
}
