package ru.tehnosklad.server.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.tehnosklad.server.security.CurrentUser;

import java.util.List;
import java.util.Map;

import static ru.tehnosklad.server.catalog.CatalogDtos.*;

/**
 * Права — см. security/Roles: смотреть товары может любой сотрудник; карточки и цены меняют менеджер и администратор,
 * удаляет товар только администратор; скидки — менеджер, руководитель, администратор; перемещения — кладовщик,
 * менеджер, администратор; отчёты по складу — все, кроме продавца.
 */
@RestController
@RequestMapping("/api")
@Validated
public class CatalogController {
    private final CatalogService s;

    public CatalogController(CatalogService s) { this.s = s; }

    @GetMapping("/dictionaries") public Dictionaries dictionaries() { return s.dictionaries(); }

    /** Курс валюты меняет только администратор (справочник валют). */
    @PutMapping("/currencies/{code}") @PreAuthorize("hasRole('ADMIN')")
    public Currency setRate(@PathVariable @jakarta.validation.constraints.Pattern(regexp = "^[A-Z]{3}$") String code,
                            @Valid @RequestBody RateInput in, @AuthenticationPrincipal CurrentUser me) {
        return s.setRate(code, in, me);
    }
    @GetMapping("/products") public List<Product> products() { return s.products(); }
    @GetMapping("/products/{id}") public Product product(@PathVariable @Positive int id) { return s.product(id); }

    @PostMapping("/products") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Product create(@Valid @RequestBody ProductInput in, @AuthenticationPrincipal CurrentUser me) { return s.create(in, me); }

    @PutMapping("/products/{id}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Product update(@PathVariable @Positive int id, @Valid @RequestBody ProductInput in, @AuthenticationPrincipal CurrentUser me) {
        return s.update(id, in, me);
    }

    @DeleteMapping("/products/{id}") @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> delete(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) {
        s.delete(id, me);
        return Map.of("status", "ok");
    }

    @PutMapping("/products/{id}/discount") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD')")
    public Product discount(@PathVariable @Positive int id, @Valid @RequestBody DiscountInput in, @AuthenticationPrincipal CurrentUser me) {
        return s.setDiscount(id, in, me);
    }

    @DeleteMapping("/products/{id}/discount") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD')")
    public Product removeDiscount(@PathVariable @Positive int id, @AuthenticationPrincipal CurrentUser me) { return s.removeDiscount(id, me); }

    @PostMapping("/stock/move") @PreAuthorize("hasAnyRole('ADMIN','KEEPER','MANAGER')")
    public Product move(@Valid @RequestBody MoveInput in, @AuthenticationPrincipal CurrentUser me) { return s.move(in, me); }

    @GetMapping("/reports/aged") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD','KEEPER')")
    public List<AgedRow> aged(@RequestParam @Min(1) @Max(2) int years) { return s.aged(years); }

    @GetMapping("/reports/categories") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HEAD','KEEPER')") public List<CategoryRow> categories() { return s.byCategory(); }
}
