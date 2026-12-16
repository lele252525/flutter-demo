package it.appnegozi.shop.erp.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Scelta del tema: la può fare chiunque entri nel gestionale, anche il commesso. */
@Controller
public class ThemeWebController {

    @PostMapping("/gestionale/impostazioni/tema")
    public String choose(@RequestParam String tema, HttpServletRequest request, HttpServletResponse response,
                         RedirectAttributes flash) {
        if (!WebTheme.ALL.contains(tema)) {
            flash.addFlashAttribute("error", "Tema non valido");
        } else {
            WebTheme.remember(tema, request, response);
            flash.addFlashAttribute("ok", "Tema salvato");
        }
        return "redirect:/gestionale/impostazioni#aspetto";
    }
}
