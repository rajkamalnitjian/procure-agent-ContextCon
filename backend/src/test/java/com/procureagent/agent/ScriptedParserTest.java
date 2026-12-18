package com.procureagent.agent;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ScriptedParserTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Test
    void parsesTheDemoLaptopRequest() {
        Map<String, Object> spec = ScriptedParser.parse(
                "Need 20 laptops for the new Bangalore hires, 16GB RAM, under ₹15L total, by Jan 20", TODAY);
        assertThat(spec.get("category")).isEqualTo("LAPTOP");
        assertThat(spec.get("qty")).isEqualTo(20);
        assertThat(spec.get("budget_inr")).isEqualTo(1_500_000L);
        assertThat(spec.get("needed_by")).isEqualTo("2027-01-20");
        assertThat(spec.get("requirements")).isEqualTo(Map.of("ram_gb", 16));
    }

    @Test
    void parsesGpuServerRequest() {
        Map<String, Object> spec = ScriptedParser.parse("Buy an 8-GPU server, budget Rs 40 lakh", TODAY);
        assertThat(spec.get("category")).isEqualTo("SERVER");
        assertThat(spec.get("budget_inr")).isEqualTo(4_000_000L);
        assertThat(spec.get("requirements")).isEqualTo(Map.of("gpus", 8));
    }

    @Test
    void doesNotReadPluralWordsAsRupees() {
        Map<String, Object> spec = ScriptedParser.parse("Need 5 monitors, 27in, budget 1.5 lakh", TODAY);
        assertThat(spec.get("category")).isEqualTo("MONITOR");
        assertThat(spec.get("qty")).isEqualTo(5);
        assertThat(spec.get("budget_inr")).isEqualTo(150_000L);
    }

    @Test
    void flagsMissingCategory() {
        Map<String, Object> spec = ScriptedParser.parse("We need 5 of the usual things asap", TODAY);
        assertThat(spec.get("category")).isNull();
    }
}
