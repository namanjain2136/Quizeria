package com.quizeria.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping({"/", "/home"})
    public String home(Model model, Authentication auth) {
        model.addAttribute("title", "Welcome to Quizeria!");
        String redirect = resolveDashboardRedirect(auth);
        if (redirect != null) {
            return redirect;
        }
        return "home";
    }

    @GetMapping("/login")
    public String login(Authentication auth) {
        String redirect = resolveDashboardRedirect(auth);
        if (redirect != null) {
            return redirect;
        }
        return "login";
    }

    private String resolveDashboardRedirect(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))) {
            return "redirect:/super-admin";
        }
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_FACULTY"))) {
            return "redirect:/admin";
        }
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_STUDENT"))) {
            return "redirect:/student";
        }
        return null;
    }
}
