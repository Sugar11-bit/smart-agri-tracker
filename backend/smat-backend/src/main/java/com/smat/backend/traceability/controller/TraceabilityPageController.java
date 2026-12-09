package com.smat.backend.traceability.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@Controller
public class TraceabilityPageController {

    @GetMapping("/trace/{token}")
    public String tracePage(@PathVariable("token") UUID token) {
        return "forward:/trace.html";
    }
}
