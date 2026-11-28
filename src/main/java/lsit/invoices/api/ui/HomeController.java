package lsit.invoices.api.ui;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import io.swagger.v3.oas.annotations.Hidden;

@Controller
@Hidden
public class HomeController {

    @GetMapping("/")
    public String home(Authentication authentication, Model model) {
        boolean loggedIn = authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal());
        model.addAttribute("loggedIn", loggedIn);
        return "home";
    }
}
