/*
 * Ispirato a ERPNext (erpnext/manufacturing/doctype/workstation). Copyright (c) Frappe
 * Technologies Pvt. Ltd. and Contributors. Licenza GNU GPL v3, vedi backend/LICENSE.
 * Modificato: lavorazioni interne a costo orario ed esterne (terzisti) a costo al pezzo,
 * come i "processi" dell'MVP "SGA".
 */
package it.appnegozi.shop.erp.manufacturing;

import it.appnegozi.shop.erp.core.DocumentNotFound;
import it.appnegozi.shop.erp.core.ValidationError;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** Centri di lavoro: dove si fanno le fasi e quanto costano. */
@Service
public class WorkstationService {

    /** Centro di lavoro. Interno: minuti × costo orario / 60. Esterno: pezzi × costo al pezzo. */
    public record Workstation(String name, String workstationName, String department, boolean isExternal,
                              double hourRate, double pieceRate, boolean disabled, String description) {

        public double cost(double pieces, double minutes) {
            return isExternal
                    ? Calc.round(pieceRate * pieces, 6)
                    : Calc.round(minutes * hourRate / 60.0, 6);
        }
    }

    private static final String COLUMNS = """
            name, workstation_name, department, is_external, hour_rate::float8 as hour_rate,
            piece_rate::float8 as piece_rate, disabled, description""";

    private final JdbcClient jdbc;

    public WorkstationService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Workstation> list(boolean includeDisabled) {
        return jdbc.sql("select " + COLUMNS + " from workstation where (:all or not disabled) order by name")
                .param("all", includeDisabled).query(Workstation.class).list();
    }

    public Optional<Workstation> find(String name) {
        return jdbc.sql("select " + COLUMNS + " from workstation where name = :n").param("n", name)
                .query(Workstation.class).optional();
    }

    public Workstation get(String name) {
        return find(name).orElseThrow(() -> new DocumentNotFound("Workstation", name));
    }

    @Transactional
    public Workstation save(Workstation w, boolean isNew) {
        String name = w.name() == null ? "" : w.name().strip().toUpperCase();
        if (name.isEmpty()) {
            throw new ValidationError("Indica il codice del centro di lavoro");
        }
        if (w.workstationName() == null || w.workstationName().isBlank()) {
            throw new ValidationError("Indica la descrizione del centro di lavoro");
        }
        if (w.hourRate() < 0 || w.pieceRate() < 0) {
            throw new ValidationError("I costi non possono essere negativi");
        }
        if (isNew && find(name).isPresent()) {
            throw new ValidationError("Esiste già un centro di lavoro " + name);
        }
        if (!isNew) {
            get(name);
        }
        jdbc.sql("""
                        insert into workstation (name, workstation_name, department, is_external, hour_rate, piece_rate,
                                                 disabled, description)
                        values (:n, :wn, :dep, :ext, :hr, :pr, :dis, :d)
                        on conflict (name) do update set workstation_name = excluded.workstation_name,
                            department = excluded.department, is_external = excluded.is_external,
                            hour_rate = excluded.hour_rate, piece_rate = excluded.piece_rate,
                            disabled = excluded.disabled, description = excluded.description, modified = now()""")
                .param("n", name).param("wn", w.workstationName().strip())
                .param("dep", w.department() == null || w.department().isBlank() ? null : w.department().strip())
                .param("ext", w.isExternal()).param("hr", w.hourRate()).param("pr", w.pieceRate())
                .param("dis", w.disabled())
                .param("d", w.description() == null || w.description().isBlank() ? null : w.description().strip())
                .update();
        return get(name);
    }

    @Transactional
    public void delete(String name) {
        get(name);
        boolean used = jdbc.sql("select exists (select 1 from bom_operation where workstation = :n)")
                .param("n", name).query(Boolean.class).single();
        if (used) {
            throw new ValidationError("Il centro di lavoro " + name + " è usato in qualche distinta: disattivalo invece");
        }
        jdbc.sql("delete from workstation where name = :n").param("n", name).update();
    }
}
