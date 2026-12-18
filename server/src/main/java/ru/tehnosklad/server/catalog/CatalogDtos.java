package ru.tehnosklad.server.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Данные, которыми обмениваются клиент и сервер. Входные записи проверяются аннотациями Bean Validation. */
public final class CatalogDtos {
    private CatalogDtos() {}

    public record Param(String name, String value) {}

    public record Position(int id, String location, String locationType, LocalDate arrivalDate, int quantity, long daysInStock) {}

    public record Product(int id, String article, String name, String category, String manufacturer, String country,
                          LocalDate manufactureDate, int warrantyMonths, BigDecimal priceRub, String currency,
                          BigDecimal priceCurrency, BigDecimal discountPct, String discountReason, BigDecimal finalPrice,
                          int qtyWarehouse, int qtyShop, List<Param> params, List<Position> positions,
                          String photo,                 // версия фотографии или null, если её нет
                          LocalDate discountFrom, LocalDate discountTo, // период действующей скидки (по — пусто, если бессрочно)
                          Discount nextDiscount) {}     // ближайшая запланированная скидка или null
    public record Discount(BigDecimal percent, String reason, LocalDate from, LocalDate to) {}

    public record Dictionaries(List<String> categories, List<Maker> manufacturers, List<Location> locations,
                               List<Currency> currencies, List<String> discountReasons) {}
    public record Maker(String name, String country) {}
    public record Location(int id, String name, String type) {}
    public record Currency(String code, String name, BigDecimal rateRub, LocalDate updatedOn) {}
    public record RateInput(@NotNull(message = "Укажите курс")
                            @DecimalMin(value = "0.0001", message = "Курс больше нуля")
                            @DecimalMax(value = "999999.9999", message = "Слишком большой курс")
                            @Digits(integer = 6, fraction = 4, message = "Не больше 4 знаков после запятой") BigDecimal rateRub) {}

    public record ParamInput(@NotBlank @Size(max = 50) String name, @NotBlank @Size(max = 50) String value) {}

    public record ProductInput(
            @NotBlank(message = "Обязательное поле") @Size(max = 100) String name,
            @NotBlank(message = "Обязательное поле") @Size(max = 50) @Pattern(regexp = "^[\\p{L}\\p{N} ./_\\-]+$", message = "Недопустимые символы") String article,
            @NotBlank @Size(max = 50) String category,
            @NotBlank @Size(max = 50) String manufacturer,
            @NotNull(message = "Укажите дату") @PastOrPresent(message = "Не позже сегодняшнего дня") LocalDate manufactureDate,
            @Min(value = 0, message = "От 0 до 120") @Max(value = 120, message = "От 0 до 120") int warrantyMonths,
            @NotNull @DecimalMin(value = "0.01", message = "Больше нуля") @Digits(integer = 10, fraction = 2) BigDecimal priceRub,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
            @DecimalMin(value = "0") @DecimalMax(value = "99.99", message = "От 0 до 99") BigDecimal discountPct,
            @Size(max = 50) String discountReason,
            Integer locationId,
            @Min(value = 1, message = "Целое больше нуля") @Max(99999) Integer quantity,
            @Size(max = 30) List<@Valid ParamInput> params) {}

    public record DiscountInput(@NotNull @DecimalMin(value = "1", message = "От 1 до 99") @DecimalMax(value = "99", message = "От 1 до 99") BigDecimal percent,
                                @NotBlank @Size(max = 50) String reason,
                                LocalDate dateFrom,   // пусто — с сегодняшнего дня
                                LocalDate dateTo) {}  // пусто — бессрочно

    public record MoveInput(@Positive int positionId, @Positive int toLocationId,
                            @Min(value = 1, message = "Больше нуля") @Max(99999) int quantity) {}

    public record AgedRow(int positionId, String article, String product, String category, String location,
                          LocalDate arrivalDate, long daysInStock, int quantity, BigDecimal total) {}

    public record CategoryRow(String category, int models, int qtyWarehouse, int qtyShop, BigDecimal total) {}
}
