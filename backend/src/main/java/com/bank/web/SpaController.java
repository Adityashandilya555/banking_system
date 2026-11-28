package com.bank.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** When the Angular build is bundled into the jar (see the Dockerfile), its routes load index.html on refresh or deep link. */
@Controller
class SpaController {
    @GetMapping({"/login", "/register", "/dashboard", "/transact", "/statement/{id}", "/assistant", "/admin"})
    String app() { return "forward:/index.html"; }
}
