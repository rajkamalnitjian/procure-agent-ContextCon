package com.procureagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class EscalationTextTest {

    private static final String SWEETS = """
            **Escalation Required**

            **Reason Code:** UNCLEAR_REQUEST
            **What Blocked Me:** The request is for "sweet boxes", which is not a supported category.

            **Suggested Action:** A human reviewer should decide whether to buy it outside procurement.

            *Please provide further guidance.*""";

    @Test
    void handoffWrittenAsTextBecomesTicketInput() {
        assertThat(AgentOrchestrator.looksLikeEscalation(SWEETS)).isTrue();
        Map<String, Object> in = AgentOrchestrator.escalationFromText(SWEETS);
        assertThat(in.get("reason_code")).isEqualTo("UNCLEAR_REQUEST");
        assertThat((String) in.get("what_blocked")).contains("sweet boxes").doesNotContain("**");
        assertThat((String) in.get("suggested_action")).startsWith("A human reviewer should decide");
    }

    @Test
    void normalSummaryIsNotAnEscalation() {
        assertThat(AgentOrchestrator.looksLikeEscalation(
                "Paid Rs 6,08,838 to Mehta Infotech for 20 laptops; delivery in 6 days.")).isFalse();
        assertThat(AgentOrchestrator.escalationFromText("needs a human to look at it").get("reason_code"))
                .isEqualTo("OTHER");
    }
}
