package ru.tehnosklad.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;

import org.junit.Test;

import ru.tehnosklad.ui.Ui;

/** Граничные сроки хранения (ТЗ 5.8.2) и формат денежных сумм (ТЗ 5.2.2). Правило сроков то же, что в отчёте сервера. */
public class AgeAndMoneyTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    private static int level(LocalDate arrival, LocalDate today, String locationType) {
        Model.Batch b = new Model.Batch();
        b.location = new Model.Location("Склад", locationType);
        b.arrivalDate = arrival;
        return b.ageLevel(today);
    }

    private static int level(LocalDate arrival) { return level(arrival, TODAY, Model.WAREHOUSE); }

    @Test public void exactlyOneYearIsNotYetMoreThanAYear() {
        assertEquals(0, level(TODAY.minusYears(1)));
        assertEquals(1, level(TODAY.minusYears(1).minusDays(1)));
    }

    @Test public void exactlyTwoYearsIsMoreThanOneButNotMoreThanTwo() {
        assertEquals(1, level(TODAY.minusYears(2)));
        assertEquals(2, level(TODAY.minusYears(2).minusDays(1)));
    }

    @Test public void freshBatchAndShopFloorAreNotAged() {
        assertEquals(0, level(TODAY));
        assertEquals(0, level(TODAY.minusYears(3), TODAY, Model.SHOP));
    }

    @Test public void leapDayArrivalFollowsCalendarYears() {
        LocalDate leap = LocalDate.of(2024, 2, 29);
        assertEquals(0, level(leap, LocalDate.of(2025, 2, 28), Model.WAREHOUSE)); // годовщина — 28 февраля
        assertEquals(1, level(leap, LocalDate.of(2025, 3, 1), Model.WAREHOUSE));
    }

    @Test public void moneyHasTwoDecimals() {
        String s = Ui.rub(26242.5);
        assertTrue(s, s.endsWith(",50 ₽"));
        assertEquals("2624250", s.replaceAll("[^0-9]", ""));
        assertTrue(Ui.rub(64990).endsWith(",00 ₽"));
        assertEquals("26242,50", Ui.money(26242.5));
        assertEquals("0,01", Ui.money(0.005));
    }

    @Test public void shortWordsStickToNextWord() {
        assertEquals("Морозильная камера М\u00A07184-100", Ui.typo("Морозильная камера М 7184-100"));
        assertEquals("хранение на\u00A0складе (более\u00A02\u00A0лет)", Ui.typo("хранение на складе (более 2 лет)"));
        assertEquals("склад\u00A055\u00A0· зал\u00A020", Ui.typo("склад 55 · зал 20"));
        assertEquals("поступил 14.01.2025", Ui.typo("поступил 14.01.2025")); // длинная дата переносится целиком
        assertEquals("182\u00A0единицы", Ui.typo("182 единицы"));
        assertEquals("Холодильник двухкамерный", Ui.typo("Холодильник двухкамерный"));
    }

    @Test public void csvRowIsSafeForExcel() {
        assertEquals("Холодильник;ХМ 4625-101;6;257940,00\r\n", Ui.csv("Холодильник", "ХМ 4625-101", 6, Ui.money(257940)));
        assertEquals("\"Брак; царапина\";\"Модель \"\"Люкс\"\"\";\r\n", Ui.csv("Брак; царапина", "Модель \"Люкс\"", null));
        assertEquals("'=HYPERLINK(1);-5;'-скидка\r\n", Ui.csv("=HYPERLINK(1)", -5, "-скидка"));
        assertEquals("-1 200,50\r\n", Ui.csv("-1 200,50"));
        assertEquals("'\t=cmd|' /C calc'!A0;' =SUM(A1);\"'\r+1\"\r\n", Ui.csv("\t=cmd|' /C calc'!A0", " =SUM(A1)", "\r+1"));
    }
}
