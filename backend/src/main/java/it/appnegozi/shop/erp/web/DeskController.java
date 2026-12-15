package it.appnegozi.shop.erp.web;

import it.appnegozi.shop.erp.setup.SetupService;
import it.appnegozi.shop.erp.stock.entry.StockEntryService;
import it.appnegozi.shop.erp.stock.report.StockReports;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/** Scrivania e report del gestionale web. */
@Controller
public class DeskController {

    private final DeskQueries desk;
    private final StockEntryService entries;
    private final StockReports reports;
    private final SetupService setup;
    private final Lookups lookups;
    private final Fmt fmt;

    public DeskController(DeskQueries desk, StockEntryService entries, StockReports reports, SetupService setup,
                          Lookups lookups, Fmt fmt) {
        this.desk = desk;
        this.entries = entries;
        this.reports = reports;
        this.setup = setup;
        this.lookups = lookups;
        this.fmt = fmt;
    }

    @GetMapping({"/gestionale", "/gestionale/"})
    public String desk(Model model) {
        model.addAttribute("numbers", desk.numbers());
        model.addAttribute("recent", entries.list(null, null, null, 8));
        return "gestionale/scrivania";
    }

    @GetMapping("/gestionale/giacenze")
    public String balance(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                          @RequestParam(required = false) String magazzino,
                          @RequestParam(required = false) String gruppo,
                          @RequestParam(name = "zero", defaultValue = "false") boolean zero, Model model) {
        List<StockReports.BalanceRow> rows = reports.stockBalance(data, magazzino, gruppo, null, zero);
        model.addAttribute("rows", rows);
        model.addAttribute("totalValue", rows.stream().mapToDouble(StockReports.BalanceRow::balVal).sum());
        model.addAttribute("data", data);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("gruppo", gruppo);
        model.addAttribute("zero", zero);
        model.addAttribute("warehouseTree", lookups.leafWarehouses());
        model.addAttribute("groups", setup.itemGroups());
        return "gestionale/giacenze";
    }

    /** Le giacenze in un file CSV (si apre con Excel: separatore punto e virgola). */
    @GetMapping("/gestionale/giacenze.csv")
    public void balanceCsv(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                           @RequestParam(required = false) String magazzino,
                           @RequestParam(required = false) String gruppo,
                           HttpServletResponse response) throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"giacenze.csv\"");
        PrintWriter out = new PrintWriter(new java.io.OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8));
        out.write('\uFEFF'); // Excel riconosce l'UTF-8
        out.println("Codice;Articolo;Gruppo;Magazzino;Quantità;Unità;Costo unitario;Valore");
        for (StockReports.BalanceRow r : reports.stockBalance(data, magazzino, gruppo, null, false)) {
            out.println(String.join(";", csv(r.itemCode()), csv(r.itemName()), csv(r.itemGroup()), csv(r.warehouse()),
                    fmt.qty(r.balQty()), csv(r.stockUom()), String.format(java.util.Locale.ITALY, "%.4f", r.valRate()),
                    String.format(java.util.Locale.ITALY, "%.2f", r.balVal())));
        }
        out.flush();
    }

    @GetMapping("/gestionale/registro")
    public String ledger(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dal,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate al,
                         @RequestParam(required = false) String articolo,
                         @RequestParam(required = false) String magazzino, Model model) {
        model.addAttribute("rows", reports.stockLedger(dal, al, articolo, magazzino, 500));
        model.addAttribute("dal", dal);
        model.addAttribute("al", al);
        model.addAttribute("articolo", articolo);
        model.addAttribute("magazzino", magazzino);
        model.addAttribute("warehouseTree", lookups.leafWarehouses());
        model.addAttribute("itemOptions", lookups.activeItems());
        return "gestionale/registro";
    }

    /** Un campo CSV: fra virgolette se contiene separatori; niente formule (=, +, -, @) per sicurezza. */
    private static String csv(String value) {
        if (value == null) return "";
        String v = value;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        return v.contains(";") || v.contains("\"") || v.contains("\n") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }
}
