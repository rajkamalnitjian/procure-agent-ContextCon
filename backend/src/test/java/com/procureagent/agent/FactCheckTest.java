package com.procureagent.agent;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FactCheckTest {

    private static FactCheck known() {
        FactCheck f = new FactCheck();
        f.learnText("Need 20 laptops, 16GB RAM, under ₹15L total");
        f.learn(Map.of("quotes", List.of(Map.of("supplier", "Mehta Infotech", "totalPaise", 647_700_00L, "qty", 20))));
        return f;
    }

    @Test
    void amountsFromToolsPass() {
        var r = known().check("Best offer is Mehta Infotech at ₹6,47,700 (about ₹6.48L), within the ₹15L budget; "
                + "that is Rs 32,385 per laptop.");
        assertTrue(r.clean(), () -> "unexpected: " + r.unsupported());
    }

    @Test
    void madeUpAmountIsWithheld() {
        var r = known().check("I secured a great deal at ₹5,00,000 total.");
        assertFalse(r.clean());
        assertEquals(List.of("₹5,00,000"), r.unsupported());
        assertTrue(r.text().contains("[amount withheld: not backed by data]"));
        assertFalse(r.text().contains("5,00,000"));
    }
}
