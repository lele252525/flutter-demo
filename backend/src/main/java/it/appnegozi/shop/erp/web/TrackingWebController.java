package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.core.ValidationError;
import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.StockSettingsRepository;
import it.appnegozi.shop.erp.stock.batch.BatchService;
import it.appnegozi.shop.erp.stock.report.PlanningReports;
import it.appnegozi.shop.erp.stock.serial.SerialNoService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

/**
 * Pagine del magazzino avanzato: lotti e scadenze, numeri di serie, riordino,
 * disponibilità e anzianità della merce.
 */
@Controller
@RequestMapping("/gestionale")
public class TrackingWebController {

    private final BatchService batches;
    private final SerialNoService serials;
    private final PlanningReports planning;
    private final StockSettingsRepository settings;
    private final SetupService setup;
    private final Lookups lookups;

    public TrackingWebController(BatchService batches, SerialNoService serials, PlanningReports planning,
                                 StockSettingsRepository settings, SetupService setup, Lookups lookups) {
        this.batches = batches;
        this.serials = serials;
        this.planning = planning;
        this.settings = settings;
        this.setup = setup;
        this.lookups = lookups;
    }

    // ---------- Lotti e scadenze ----------

    /**
     * {@code vista}: "scadenza" = solo quelli che scadono entro i giorni di preavviso (scaduti
     * compresi), "scaduti" = solo scaduti, "tutti" = anche i lotti finiti.
     */
    @GetMapping("/lotti")
    public String batches(@RequestParam(required = false) String articolo, @RequestParam(required = false) String magazzino,
                          @RequestParam(defaultValue = "giacenza") String vista, Model model) {
        int warning = settings.get().expiryWarningDaysOrDefault();
        Integer days = switch (vista) {
            case "scadenza" -> warning;
            case "scaduti" -> -1;
            default -> null;
        };
        List<BatchService.BatchStock> rows = batches.stock(blank(articolo), blank(magazzino), days, "tutti".equals(vista));
        if ("scaduti".equals(vista)) {
            rows = rows.stream().filter(BatchService.BatchStock::expired).toList();
        }
        model.addAttribute("rows", rows);
        model.addAttribute("articolo", articolo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("vista", vista);
        model.addAttribute("warningDays", warning);
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/lotti/elenco";
    }

    @GetMapping("/lotti/{name}")
    public String batch(@PathVariable String name, Model model) {
        BatchService.Batch batch = batches.get(name);
        model.addAttribute("batch", batch);
        model.addAttribute("stock", batches.stock(batch.item(), null, null, false).stream()
                .filter(b -> b.batchNo().equals(name)).toList());
        model.addAttribute("movements", batches.movements(name));
        model.addAttribute("daysToExpiry", batches.daysToExpiry(batch.expiryDate()));
        model.addAttribute("warningDays", settings.get().expiryWarningDaysOrDefault());
        return "gestionale/lotti/vista";
    }

    @PostMapping("/lotti/{name}")
    public String updateBatch(@PathVariable String name,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate produzione,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate scadenza,
                              @RequestParam(required = false) String descrizione,
                              @RequestParam(defaultValue = "false") boolean disattivato, RedirectAttributes flash) {
        try {
            batches.update(name, produzione, scadenza, descrizione, disattivato);
            flash.addFlashAttribute("ok", "Lotto aggiornato");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/lotti/" + name;
    }

    // ---------- Numeri di serie ----------

    @GetMapping("/seriali")
    public String serialNos(@RequestParam(required = false) String q, @RequestParam(required = false) String articolo,
                            @RequestParam(required = false) String magazzino,
                            @RequestParam(defaultValue = "Active") String stato, Model model) {
        model.addAttribute("rows", serials.list(blank(articolo), blank(magazzino), "tutti".equals(stato) ? null : stato,
                blank(q), 500));
        model.addAttribute("q", q);
        model.addAttribute("articolo", articolo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("stato", stato);
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/seriali/elenco";
    }

    @GetMapping("/seriali/{name}")
    public String serialNo(@PathVariable String name, Model model) {
        model.addAttribute("serial", serials.get(name));
        model.addAttribute("history", serials.history(name));
        return "gestionale/seriali/vista";
    }

    @PostMapping("/seriali/{name}")
    public String updateSerialNo(@PathVariable String name,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate garanzia,
                                 @RequestParam(required = false) String descrizione, RedirectAttributes flash) {
        try {
            serials.update(name, garanzia, descrizione);
            flash.addFlashAttribute("ok", "Numero di serie aggiornato");
        } catch (ValidationError e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestionale/seriali/" + name;
    }

    // ---------- Riordino, disponibilità, anzianità ----------

    @GetMapping("/riordino")
    public String reorder(@RequestParam(required = false) String gruppo, @RequestParam(required = false) String magazzino,
                          Model model) {
        model.addAttribute("rows", planning.reorder(blank(gruppo), blank(magazzino)));
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("groups", setup.itemGroups());
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/riordino";
    }

    @GetMapping("/disponibilita")
    public String projected(@RequestParam(required = false) String articolo, @RequestParam(required = false) String gruppo,
                            @RequestParam(required = false) String magazzino,
                            @RequestParam(defaultValue = "false") boolean mancanti, Model model) {
        model.addAttribute("rows", planning.projected(blank(articolo), blank(gruppo), blank(magazzino), mancanti));
        model.addAttribute("articolo", articolo);
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("mancanti", mancanti);
        model.addAttribute("groups", setup.itemGroups());
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/disponibilita";
    }

    @GetMapping("/anzianita")
    public String ageing(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                         @RequestParam(required = false) String gruppo, @RequestParam(required = false) String magazzino,
                         Model model) {
        List<PlanningReports.AgeingRow> rows = planning.ageing(data, blank(gruppo), blank(magazzino), 30, 60, 90);
        model.addAttribute("rows", rows);
        model.addAttribute("totalValue", rows.stream().mapToDouble(PlanningReports.AgeingRow::value).sum());
        model.addAttribute("staleValue", rows.stream()
                .mapToDouble(r -> r.qty() == 0 ? 0 : r.value() * r.range4() / r.qty()).sum());
        model.addAttribute("data", data);
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("groups", setup.itemGroups());
        model.addAttribute("warehouses", lookups.leafWarehouses());
        return "gestionale/anzianita";
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
