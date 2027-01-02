package com.umc.reply.domain.admin;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class AdminPageController {

    @GetMapping({"/admin", "/admin/"})
    String admin() {
        return "redirect:/admin/pages/feedbacks.html";
    }
}
