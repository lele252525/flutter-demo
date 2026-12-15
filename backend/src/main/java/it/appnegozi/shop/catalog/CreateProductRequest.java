package it.appnegozi.shop.catalog;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** Nuovo prodotto creato dal titolare o da un commesso. */
public record CreateProductRequest(
        UUID categoryId,
        @Size(max = 60) String sku,
        @NotNull Map<String, String> name,
        Map<String, String> description,
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price,
        Boolean visible) {

    /** Il nome in italiano è obbligatorio (l'inglese è facoltativo, con fallback). */
    @AssertTrue(message = "il nome in italiano è obbligatorio")
    public boolean isNameInItalian() {
        return name == null || (name.get("it") != null && !name.get("it").isBlank());
    }
}
